package run.halo.seriesguide;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Post;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 依照文章 metadata（annotations）整理出所有系列。
 */
@Component
public class SeriesService {

    /** 系列名稱。 */
    public static final String SERIES_ANNO = "series-guide.halo.run/series";
    /** 集數（可為小數，例如 1.5 代表番外）。 */
    public static final String ORDER_ANNO = "series-guide.halo.run/order";

    private static final Duration CACHE_TTL = Duration.ofSeconds(30);

    private final ReactiveExtensionClient client;

    private volatile Snapshot snapshot;

    public SeriesService(ReactiveExtensionClient client) {
        this.client = client;
    }

    private record Snapshot(Instant createdAt, Map<String, SeriesInfo> series) {
    }

    /**
     * 取得所有系列，依最新發佈時間由新到舊排序。
     */
    public Mono<Map<String, SeriesInfo>> listAll() {
        var current = snapshot;
        if (current != null && current.createdAt().plus(CACHE_TTL).isAfter(Instant.now())) {
            return Mono.just(current.series());
        }
        return client.list(Post.class, SeriesService::isVisibleSeriesPost, null)
            .collectList()
            .map(SeriesService::group)
            .doOnNext(map -> snapshot = new Snapshot(Instant.now(), map));
    }

    /**
     * 清除快取（文章的系列設定被修改後呼叫）。
     */
    public void invalidate() {
        snapshot = null;
    }

    /**
     * 列出所有設定了系列的文章，包含草稿、私密與未公開文章（不含回收桶）。
     * 僅供後台管理（例如 MCP 工具）使用，不做快取。
     */
    public Flux<Post> listAllSeriesPosts() {
        return client.list(Post.class, post -> post.getSpec() != null
            && post.getMetadata() != null
            && seriesNameOf(post) != null
            && !post.isDeleted()
            && post.getMetadata().getDeletionTimestamp() == null, null);
    }

    public Mono<SeriesInfo> find(String seriesName) {
        if (seriesName == null || seriesName.isBlank()) {
            return Mono.empty();
        }
        var key = normalize(seriesName);
        return listAll().mapNotNull(map -> map.get(key));
    }

    /**
     * 讀取文章所屬的系列名稱（未設定時為 null）。
     */
    public static String seriesNameOf(Post post) {
        var annotations = post.getMetadata().getAnnotations();
        if (annotations == null) {
            return null;
        }
        var value = annotations.get(SERIES_ANNO);
        if (value == null || value.isBlank()) {
            return null;
        }
        return normalize(value);
    }

    static String normalize(String name) {
        return name.trim().replaceAll("\\s+", " ");
    }

    static boolean isVisibleSeriesPost(Post post) {
        if (post.getSpec() == null || post.getMetadata() == null) {
            return false;
        }
        if (seriesNameOf(post) == null) {
            return false;
        }
        if (!post.isPublished() || post.isDeleted()
            || post.getMetadata().getDeletionTimestamp() != null) {
            return false;
        }
        var visible = post.getSpec().getVisible();
        return visible == null || visible == Post.VisibleEnum.PUBLIC;
    }

    static Double parseOrder(Post post) {
        var annotations = post.getMetadata().getAnnotations();
        if (annotations == null) {
            return null;
        }
        var raw = annotations.get(ORDER_ANNO);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Map<String, SeriesInfo> group(List<Post> posts) {
        Map<String, List<SeriesItem>> grouped = new LinkedHashMap<>();
        for (var post : posts) {
            var seriesName = seriesNameOf(post);
            if (seriesName == null) {
                continue;
            }
            var status = post.getStatus();
            var permalink = status == null ? null : status.getPermalink();
            var item = new SeriesItem(post.getMetadata().getName(), post.getSpec().getTitle(),
                permalink, parseOrder(post), 0, post.getSpec().getPublishTime());
            grouped.computeIfAbsent(seriesName, k -> new ArrayList<>()).add(item);
        }

        Comparator<SeriesItem> comparator = Comparator
            .comparing(SeriesItem::order, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(SeriesItem::publishTime, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(SeriesItem::name);

        List<SeriesInfo> result = new ArrayList<>();
        grouped.forEach((name, items) -> {
            items.sort(comparator);
            List<SeriesItem> numbered = new ArrayList<>(items.size());
            for (int i = 0; i < items.size(); i++) {
                numbered.add(items.get(i).withEpisode(i + 1));
            }
            var latest = numbered.stream()
                .map(SeriesItem::publishTime)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
            result.add(new SeriesInfo(name, numbered.size(), latest, List.copyOf(numbered)));
        });

        result.sort(Comparator.comparing(SeriesInfo::latestTime,
                Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(SeriesInfo::name));

        Map<String, SeriesInfo> map = new LinkedHashMap<>();
        result.forEach(info -> map.put(info.name(), info));
        return map;
    }
}
