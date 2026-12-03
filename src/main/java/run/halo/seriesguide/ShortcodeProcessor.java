package run.halo.seriesguide;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 處理內容中的 {@code [series-guide]} 短代碼。
 *
 * <ul>
 *   <li>{@code [series-guide]}：列出所有系列</li>
 *   <li>{@code [series-guide name="系列名稱"]}：列出指定系列</li>
 * </ul>
 */
public final class ShortcodeProcessor {

    private static final String ATTR_VALUE =
        "(?:\"[^\"]*\"|&quot;.*?&quot;|&#34;.*?&#34;|“[^”]*”|'[^']*'|[^\\s\\]\"]+)";

    static final Pattern SHORTCODE = Pattern.compile(
        "(?:<p[^>]*>\\s*)?\\[series-guide((?:\\s+[a-zA-Z-]+\\s*=\\s*" + ATTR_VALUE
            + ")*)\\s*/?\\](?:\\s*</p>)?");

    private static final Pattern ATTR = Pattern.compile(
        "([a-zA-Z-]+)\\s*=\\s*(?:\"([^\"]*)\"|&quot;(.*?)&quot;|&#34;(.*?)&#34;|“([^”]*)”"
            + "|'([^']*)'|([^\\s\\]\"]+))");

    private ShortcodeProcessor() {
    }

    public static boolean containsShortcode(String content) {
        return content != null && content.contains("[series-guide");
    }

    public static Mono<String> process(String content, SeriesService service,
                                       SeriesGuideConfig config) {
        if (!containsShortcode(content)) {
            return Mono.justOrEmpty(content);
        }
        Matcher matcher = SHORTCODE.matcher(content);
        List<int[]> ranges = new ArrayList<>();
        List<String> names = new ArrayList<>();
        while (matcher.find()) {
            ranges.add(new int[] {matcher.start(), matcher.end()});
            var name = parseName(matcher.group(1));
            names.add(name == null ? "" : name);
        }
        if (ranges.isEmpty()) {
            return Mono.just(content);
        }
        return Flux.fromIterable(names)
            .concatMap(name -> render(name, service, config))
            .collectList()
            .map(htmls -> {
                var sb = new StringBuilder(content.length() + 1024);
                int last = 0;
                for (int i = 0; i < ranges.size(); i++) {
                    sb.append(content, last, ranges.get(i)[0]);
                    sb.append(htmls.get(i));
                    last = ranges.get(i)[1];
                }
                sb.append(content.substring(last));
                return sb.toString();
            });
    }

    private static Mono<String> render(String name, SeriesService service,
                                       SeriesGuideConfig config) {
        if (name == null || name.isBlank()) {
            return service.listAll()
                .map(all -> SeriesRenderer.renderOverviewAll(all.values(), config));
        }
        return service.find(name)
            .map(series -> SeriesRenderer.renderOverview(series, config))
            .defaultIfEmpty(SeriesRenderer.renderEmpty("找不到系列「" + name + "」的文章。"));
    }

    static String parseName(String attrs) {
        if (attrs == null || attrs.isBlank()) {
            return null;
        }
        Matcher m = ATTR.matcher(attrs);
        while (m.find()) {
            var key = m.group(1).toLowerCase();
            if (!key.equals("name") && !key.equals("series")) {
                continue;
            }
            for (int g = 2; g <= m.groupCount(); g++) {
                if (m.group(g) != null) {
                    return unescape(m.group(g)).trim();
                }
            }
        }
        return null;
    }

    static String unescape(String s) {
        return s.replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#34;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&");
    }
}
