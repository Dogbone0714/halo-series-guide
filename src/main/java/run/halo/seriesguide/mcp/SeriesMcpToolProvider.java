package run.halo.seriesguide.mcp;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;
import run.halo.app.core.extension.content.Post;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.mcpserver.api.McpToolAnnotations;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolException;
import run.halo.mcpserver.api.McpToolInvocation;
import run.halo.mcpserver.api.McpToolProvider;
import run.halo.mcpserver.api.McpToolResult;
import run.halo.seriesguide.SeriesInfo;
import run.halo.seriesguide.SeriesItem;
import run.halo.seriesguide.SeriesService;

/**
 * 提供給 Halo MCP Server 外掛的系列文工具。
 *
 * <p>MCP Server 會把工具名稱加上外掛前綴，例如 {@code list_series} 會以
 * {@code series-guide__list_series} 對外提供。
 *
 * <p>注意：這個類別不可加上 {@code @Component}，必須由 {@link McpToolConfiguration}
 * 在 MCP Server 存在時才註冊，否則未安裝 MCP Server 時會因找不到 API 類別而無法啟動。
 */
public class SeriesMcpToolProvider implements McpToolProvider {

    static final String CATEGORY = "系列文";

    private final SeriesService seriesService;
    private final ReactiveExtensionClient client;
    private final AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();

    public SeriesMcpToolProvider(SeriesService seriesService, ReactiveExtensionClient client) {
        this.seriesService = seriesService;
        this.client = client;
    }

    @Override
    public Flux<McpToolDefinition> tools() {
        return Flux.just(listSeries(), getSeries(), getPostSeries(), setPostSeries());
    }

    // ---------------------------------------------------------------- 工具定義

    private McpToolDefinition listSeries() {
        return McpToolDefinition.builder()
            .name("list_series")
            .title("List post series")
            .description("List all post series defined by the Series Guide plugin, newest first. "
                + "A series groups posts that share the same series name; each post's position "
                + "is decided by its episode order. Set includeItems=true to also return every "
                + "post of each series. By default only published PUBLIC posts are counted, "
                + "which is what readers see; set includeUnpublished=true to also include drafts, "
                + "private and unpublished posts.")
            .displayTitle("列出所有系列")
            .displayDescription("列出所有系列文（依最新更新時間排序），可選擇一併列出每集文章與未發佈文章。")
            .category(CATEGORY)
            .inputSchema(objectSchema(props(
                "includeItems", Map.of("type", "boolean", "default", false,
                    "description", "Also return the posts of every series."),
                "includeUnpublished", Map.of("type", "boolean", "default", false,
                    "description", "Include drafts, private and unpublished posts.")
            ), List.of()))
            .annotations(McpToolAnnotations.readOnly("List post series"))
            .permission(this::authenticated)
            .handler(safe(this::handleListSeries))
            .build();
    }

    private McpToolDefinition getSeries() {
        return McpToolDefinition.builder()
            .name("get_series")
            .title("Get one post series")
            .description("Get one series by its exact name, with all posts ordered by episode "
                + "(title, metadata.name, permalink, episode order, publish time). Whitespace in "
                + "the name is normalized. Use list_series first if the exact name is unknown. "
                + "Set includeUnpublished=true to also see drafts and private posts of the series.")
            .displayTitle("取得單一系列")
            .displayDescription("依系列名稱取得整個系列的文章清單（依集數排序）。")
            .category(CATEGORY)
            .inputSchema(objectSchema(props(
                "name", Map.of("type", "string", "minLength", 1,
                    "description", "Series name, e.g. 特殊選才經驗傳承談"),
                "includeUnpublished", Map.of("type", "boolean", "default", false,
                    "description", "Include drafts, private and unpublished posts.")
            ), List.of("name")))
            .annotations(McpToolAnnotations.readOnly("Get one post series"))
            .permission(this::authenticated)
            .handler(safe(this::handleGetSeries))
            .build();
    }

    private McpToolDefinition getPostSeries() {
        return McpToolDefinition.builder()
            .name("get_post_series")
            .title("Get the series of a post")
            .description("Given a post metadata.name, return which series it belongs to, its "
                + "episode order, its position (episode n of N) and the previous / next posts "
                + "as readers see them. Post names can be found with the Halo post tools "
                + "(e.g. halo_list_posts or halo_search_content).")
            .displayTitle("查詢文章所屬系列")
            .displayDescription("查詢某篇文章屬於哪個系列、第幾集，以及上一集／下一集。")
            .category(CATEGORY)
            .inputSchema(objectSchema(props(
                "postName", Map.of("type", "string", "minLength", 1,
                    "description", "Post metadata.name")
            ), List.of("postName")))
            .annotations(McpToolAnnotations.readOnly("Get the series of a post"))
            .permission(this::authenticated)
            .handler(safe(this::handleGetPostSeries))
            .build();
    }

    private McpToolDefinition setPostSeries() {
        return McpToolDefinition.builder()
            .name("set_post_series")
            .title("Add a post to a series or change its episode")
            .description("Put a post into a series, move it to another series, change its episode "
                + "order, or remove it from its series. This only edits the post's series "
                + "metadata; title, content and publish state are untouched. "
                + "series: the series name (posts with exactly the same name form one series); "
                + "pass an empty string to remove the post from its series. "
                + "order: episode number used for sorting (e.g. 1, 2, 3; 1.5 for an extra between "
                + "episode 1 and 2); pass null to clear it so the post is sorted by publish time; "
                + "omit it to keep the current order, or, when the post is new to the series, "
                + "to append it after the current last episode. Only published PUBLIC posts "
                + "appear in the series navigation readers see.")
            .displayTitle("設定文章系列")
            .displayDescription("把文章加入系列、調整集數、換系列或移出系列（只修改系列 metadata）。")
            .category(CATEGORY)
            .inputSchema(objectSchema(props(
                "postName", Map.of("type", "string", "minLength", 1,
                    "description", "Post metadata.name"),
                "series", Map.of("type", "string",
                    "description", "Series name; empty string removes the post from its series."),
                "order", Map.of("type", List.of("number", "null"), "minimum", 0,
                    "description", "Episode order; null clears it; omit to keep or append.")
            ), List.of("postName", "series")))
            .annotations(new McpToolAnnotations(false, false, true, false,
                "Add a post to a series or change its episode"))
            .permission(this::authenticated)
            .handler(safe(this::handleSetPostSeries))
            .build();
    }

    // ---------------------------------------------------------------- Handler

    private Mono<McpToolResult> handleListSeries(McpToolInvocation invocation) {
        var args = invocation.arguments();
        boolean includeItems = bool(args, "includeItems");
        boolean includeUnpublished = bool(args, "includeUnpublished");
        return loadSeries(includeUnpublished).map(view -> {
            List<Map<String, Object>> list = new ArrayList<>();
            view.series().values().forEach(info -> list.add(seriesMap(info, view.posts(), includeItems)));
            var data = new LinkedHashMap<String, Object>();
            data.put("total", list.size());
            data.put("includeUnpublished", includeUnpublished);
            data.put("series", list);
            return McpToolResult.success(data, "Found " + list.size() + " series.");
        });
    }

    private Mono<McpToolResult> handleGetSeries(McpToolInvocation invocation) {
        var args = invocation.arguments();
        var name = requiredString(args, "name");
        boolean includeUnpublished = bool(args, "includeUnpublished");
        var key = normalize(name);
        return loadSeries(includeUnpublished).map(view -> {
            var info = view.series().get(key);
            if (info == null) {
                throw new McpToolException("NOT_FOUND", "Series not found: " + key
                    + ". Available series: " + String.join(", ", view.series().keySet()));
            }
            var data = seriesMap(info, view.posts(), true);
            data.put("includeUnpublished", includeUnpublished);
            return McpToolResult.success(data,
                "Series " + info.name() + " has " + info.total() + " posts.");
        });
    }

    private Mono<McpToolResult> handleGetPostSeries(McpToolInvocation invocation) {
        var postName = requiredString(invocation.arguments(), "postName");
        return client.fetch(Post.class, postName)
            .switchIfEmpty(Mono.error(
                new McpToolException("NOT_FOUND", "Post not found: " + postName)))
            .flatMap(this::postSeriesResult);
    }

    private Mono<McpToolResult> handleSetPostSeries(McpToolInvocation invocation) {
        var args = invocation.arguments();
        var postName = requiredString(args, "postName");
        if (!args.containsKey("series") || !(args.get("series") instanceof String rawSeries)) {
            throw new McpToolException("INVALID_ARGUMENT", "series must be a string");
        }
        var series = rawSeries.isBlank() ? null : normalize(rawSeries);
        boolean orderGiven = args.containsKey("order");
        Double order = orderGiven ? parseOrder(args.get("order")) : null;

        return Mono.defer(() -> client.fetch(Post.class, postName)
                .switchIfEmpty(Mono.error(
                    new McpToolException("NOT_FOUND", "Post not found: " + postName)))
                .flatMap(post -> resolveOrder(post, series, orderGiven, order)
                    .map(java.util.Optional::of)
                    .defaultIfEmpty(java.util.Optional.empty())
                    .flatMap(resolved -> {
                        applySeries(post, series, resolved.orElse(null));
                        return client.update(post);
                    })))
            .retryWhen(Retry.backoff(3, Duration.ofMillis(100))
                .filter(OptimisticLockingFailureException.class::isInstance))
            .doOnNext(updated -> seriesService.invalidate())
            .flatMap(this::postSeriesResult);
    }

    // ---------------------------------------------------------------- 寫入邏輯

    /**
     * 決定要寫入的集數；回傳 empty 代表清除集數。
     */
    private Mono<Double> resolveOrder(Post post, String series, boolean orderGiven, Double order) {
        if (series == null) {
            return Mono.empty();
        }
        if (orderGiven) {
            return Mono.justOrEmpty(order);
        }
        var current = SeriesService.seriesNameOf(post);
        var currentOrder = orderOf(post);
        if (series.equals(current)) {
            // 同一個系列：保留原本的集數
            return Mono.justOrEmpty(currentOrder);
        }
        // 新加入系列：排在目前最後一集之後
        var self = post.getMetadata().getName();
        return seriesService.listAllSeriesPosts()
            .filter(p -> series.equals(SeriesService.seriesNameOf(p)))
            .filter(p -> !self.equals(p.getMetadata().getName()))
            .collectList()
            .flatMap(others -> {
                if (others.isEmpty()) {
                    return Mono.just(1.0);
                }
                var max = others.stream()
                    .map(SeriesMcpToolProvider::orderOf)
                    .filter(Objects::nonNull)
                    .max(Double::compareTo);
                // 其他集都沒有填集數（依發佈時間排序）時，維持不填，避免打亂原本順序
                return max.map(m -> Math.floor(m) + 1).map(Mono::just).orElseGet(Mono::empty);
            });
    }

    static void applySeries(Post post, String series, Double order) {
        var metadata = post.getMetadata();
        var annotations = metadata.getAnnotations() == null
            ? new HashMap<String, String>() : new HashMap<>(metadata.getAnnotations());
        if (series == null) {
            annotations.remove(SeriesService.SERIES_ANNO);
            annotations.remove(SeriesService.ORDER_ANNO);
        } else {
            annotations.put(SeriesService.SERIES_ANNO, series);
            if (order == null) {
                annotations.remove(SeriesService.ORDER_ANNO);
            } else {
                annotations.put(SeriesService.ORDER_ANNO, formatOrder(order));
            }
        }
        metadata.setAnnotations(annotations);
    }

    static String formatOrder(double order) {
        if (order == Math.rint(order) && Math.abs(order) < 1e15) {
            return Long.toString((long) order);
        }
        return Double.toString(order);
    }

    static Double parseOrder(Object raw) {
        if (raw == null) {
            return null;
        }
        double value;
        if (raw instanceof Number number) {
            value = number.doubleValue();
        } else if (raw instanceof String text && !text.isBlank()) {
            try {
                value = Double.parseDouble(text.trim());
            } catch (NumberFormatException e) {
                throw new McpToolException("INVALID_ARGUMENT", "order must be a number");
            }
        } else if (raw instanceof String) {
            return null;
        } else {
            throw new McpToolException("INVALID_ARGUMENT", "order must be a number or null");
        }
        if (!Double.isFinite(value) || value < 0) {
            throw new McpToolException("INVALID_ARGUMENT", "order must be a non-negative number");
        }
        return value;
    }

    // ---------------------------------------------------------------- 讀取邏輯

    private record SeriesView(Map<String, SeriesInfo> series, Map<String, Post> posts) {
    }

    private Mono<SeriesView> loadSeries(boolean includeUnpublished) {
        if (!includeUnpublished) {
            return seriesService.listAll().map(map -> new SeriesView(map, Map.of()));
        }
        return seriesService.listAllSeriesPosts()
            .collectList()
            .map(posts -> new SeriesView(SeriesService.group(posts), posts.stream()
                .collect(Collectors.toMap(p -> p.getMetadata().getName(), Function.identity(),
                    (a, b) -> a))));
    }

    private Mono<McpToolResult> postSeriesResult(Post post) {
        var seriesName = SeriesService.seriesNameOf(post);
        var data = new LinkedHashMap<String, Object>();
        data.put("postName", post.getMetadata().getName());
        data.put("title", post.getSpec() == null ? null : post.getSpec().getTitle());
        data.put("series", seriesName);
        data.put("order", orderOf(post));
        boolean visible = isVisible(post);
        data.put("publiclyVisible", visible);
        if (seriesName == null) {
            data.put("message", "This post does not belong to any series.");
            return Mono.just(McpToolResult.success(data, "The post is not in any series."));
        }
        if (!visible) {
            data.put("message", "The post is in the series but is not published or not PUBLIC, "
                + "so readers will not see it in the series navigation until it is published.");
        }
        return seriesService.find(seriesName)
            .map(info -> {
                int index = info.indexOf(post.getMetadata().getName());
                data.put("total", info.total());
                if (index >= 0) {
                    data.put("episode", index + 1);
                    data.put("previous", index > 0 ? itemMap(info.items().get(index - 1), null) : null);
                    data.put("next", index < info.items().size() - 1
                        ? itemMap(info.items().get(index + 1), null) : null);
                }
                data.put("items", info.items().stream().map(i -> itemMap(i, null)).toList());
                return data;
            })
            .defaultIfEmpty(data)
            .map(d -> McpToolResult.success(d, d.containsKey("episode")
                ? "Episode " + d.get("episode") + " of " + d.get("total") + " in " + seriesName + "."
                : "The post is in series " + seriesName + "."));
    }

    private static Map<String, Object> seriesMap(SeriesInfo info, Map<String, Post> posts,
                                                 boolean includeItems) {
        var map = new LinkedHashMap<String, Object>();
        map.put("name", info.name());
        map.put("total", info.total());
        map.put("latestTime", info.latestTime() == null ? null : info.latestTime().toString());
        if (includeItems) {
            map.put("items", info.items().stream()
                .map(item -> itemMap(item, posts.get(item.name())))
                .toList());
        } else if (!info.items().isEmpty()) {
            map.put("first", itemMap(info.items().get(0), posts.get(info.items().get(0).name())));
            var last = info.items().get(info.items().size() - 1);
            map.put("latest", itemMap(last, posts.get(last.name())));
        }
        return map;
    }

    private static Map<String, Object> itemMap(SeriesItem item, Post post) {
        var map = new LinkedHashMap<String, Object>();
        map.put("episode", item.episode());
        map.put("order", item.order());
        map.put("postName", item.name());
        map.put("title", item.title());
        map.put("permalink", item.permalink());
        map.put("publishTime", item.publishTime() == null ? null : item.publishTime().toString());
        if (post != null) {
            map.put("publiclyVisible", isVisible(post));
            map.put("visible", post.getSpec().getVisible() == null
                ? null : post.getSpec().getVisible().name());
            map.put("published", post.isPublished());
        }
        return map;
    }

    // ---------------------------------------------------------------- 工具函式

    private static boolean isVisible(Post post) {
        if (post.getSpec() == null || !post.isPublished() || post.isDeleted()) {
            return false;
        }
        var visible = post.getSpec().getVisible();
        return visible == null || visible == Post.VisibleEnum.PUBLIC;
    }

    static Double orderOf(Post post) {
        var annotations = post.getMetadata().getAnnotations();
        if (annotations == null) {
            return null;
        }
        var raw = annotations.get(SeriesService.ORDER_ANNO);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String normalize(String name) {
        return name.trim().replaceAll("\\s+", " ");
    }

    private static boolean bool(Map<String, Object> args, String key) {
        return Boolean.TRUE.equals(args.get(key));
    }

    private static String requiredString(Map<String, Object> args, String key) {
        if (args.get(key) instanceof String value && !value.isBlank()) {
            return value.trim();
        }
        throw new McpToolException("INVALID_ARGUMENT", key + " must be a non-empty string");
    }

    /** 讓 handler 中同步拋出的例外也以 Mono error 回傳。 */
    private static run.halo.mcpserver.api.McpToolHandler safe(
        Function<McpToolInvocation, Mono<McpToolResult>> handler) {
        return invocation -> Mono.defer(() -> handler.apply(invocation));
    }

    private Mono<Boolean> authenticated(McpToolInvocation invocation) {
        return ReactiveSecurityContextHolder.getContext()
            .map(SecurityContext::getAuthentication)
            .map(trustResolver::isAuthenticated)
            .defaultIfEmpty(false);
    }

    private static Map<String, Object> props(Object... keyValues) {
        var map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private static Map<String, Object> objectSchema(Map<String, Object> properties,
                                                    List<String> required) {
        var schema = new LinkedHashMap<String, Object>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        schema.put("additionalProperties", false);
        return schema;
    }
}
