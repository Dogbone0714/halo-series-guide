package run.halo.seriesguide;

import java.util.Collection;

/**
 * 產生系列目錄、上一集／下一集與系列總覽的 HTML。
 */
public final class SeriesRenderer {

    private SeriesRenderer() {
    }

    /**
     * 文章開頭的系列目錄。
     */
    public static String renderTopToc(SeriesInfo series, String currentPost,
                                      SeriesGuideConfig config) {
        int index = series.indexOf(currentPost);
        var sb = new StringBuilder(512);
        sb.append("<nav class=\"sg-box sg-toc\" id=\"sg-toc\"")
            .append(dataAttrs(series, currentPost, config))
            .append('>');
        sb.append("<details class=\"sg-details\"")
            .append(config.isCollapseToc() ? "" : " open")
            .append('>');
        sb.append("<summary class=\"sg-summary\">")
            .append("<span class=\"sg-badge\">系列文</span> ")
            .append("<strong class=\"sg-title\">").append(escape(series.name())).append("</strong> ");
        if (index >= 0) {
            sb.append("<span class=\"sg-pos\">第 ").append(index + 1)
                .append(" / ").append(series.total()).append(" 集</span>");
        }
        sb.append("<span class=\"sg-progress-text\"></span>");
        sb.append("</summary>");
        appendProgressBar(sb);
        appendList(sb, series, currentPost);
        if (config.getOverviewUrl() != null && !config.getOverviewUrl().isBlank()) {
            sb.append("<div class=\"sg-footer\"><a class=\"sg-overview-link\" href=\"")
                .append(escape(config.getOverviewUrl().trim()))
                .append("\">查看所有系列 →</a></div>");
        }
        sb.append("</details></nav>");
        return sb.toString();
    }

    /**
     * 文章結尾的上一集／下一集。
     */
    public static String renderBottomNav(SeriesInfo series, String currentPost,
                                         SeriesGuideConfig config) {
        int index = series.indexOf(currentPost);
        if (index < 0) {
            return "";
        }
        var prev = index > 0 ? series.items().get(index - 1) : null;
        var next = index < series.total() - 1 ? series.items().get(index + 1) : null;

        var sb = new StringBuilder(512);
        sb.append("<nav class=\"sg-box sg-nav\"")
            .append(dataAttrs(series, currentPost, config))
            .append(" data-sg-end=\"true\">");
        sb.append("<div class=\"sg-nav-head\"><span class=\"sg-badge\">系列文</span> ")
            .append("<strong class=\"sg-title\">").append(escape(series.name())).append("</strong> ")
            .append("<span class=\"sg-pos\">第 ").append(index + 1).append(" / ")
            .append(series.total()).append(" 集</span>")
            .append("<span class=\"sg-progress-text\"></span></div>");
        appendProgressBar(sb);
        sb.append("<div class=\"sg-nav-links\">");
        if (prev != null) {
            sb.append("<div class=\"sg-nav-cell\"><a class=\"sg-nav-link sg-prev\" href=\"")
                .append(escape(href(prev)))
                .append("\"><span class=\"sg-nav-dir\">← 上一集</span><br class=\"sg-br\">")
                .append("<span class=\"sg-nav-title\">")
                .append(escape(prev.title())).append("</span></a></div>");
        } else {
            sb.append("<div class=\"sg-nav-cell\"><span class=\"sg-nav-link sg-prev sg-disabled\">")
                .append("<span class=\"sg-nav-dir\">← 上一集</span><br class=\"sg-br\">")
                .append("<span class=\"sg-nav-title\">這是第一集</span></span></div>");
        }
        if (next != null) {
            sb.append("<div class=\"sg-nav-cell\"><a class=\"sg-nav-link sg-next\" href=\"")
                .append(escape(href(next)))
                .append("\"><span class=\"sg-nav-dir\">下一集 →</span><br class=\"sg-br\">")
                .append("<span class=\"sg-nav-title\">")
                .append(escape(next.title())).append("</span></a></div>");
        } else {
            sb.append("<div class=\"sg-nav-cell\"><span class=\"sg-nav-link sg-next sg-disabled\">")
                .append("<span class=\"sg-nav-dir\">下一集 →</span><br class=\"sg-br\">")
                .append("<span class=\"sg-nav-title\">已經是最新一集</span></span></div>");
        }
        sb.append("</div>");
        sb.append("<div class=\"sg-footer\" style=\"margin-top:.6em\">");
        if (config.isShowTopToc()) {
            sb.append("<a class=\"sg-toc-link\" href=\"#sg-toc\">↑ 回到系列目錄</a>");
        }
        if (config.getOverviewUrl() != null && !config.getOverviewUrl().isBlank()) {
            sb.append("<a class=\"sg-overview-link\" href=\"")
                .append(escape(config.getOverviewUrl().trim()))
                .append("\">查看所有系列 →</a>");
        }
        sb.append("</div></nav>");
        return sb.toString();
    }

    /**
     * 用在特選專區等頁面：列出整個系列。
     */
    public static String renderOverview(SeriesInfo series, SeriesGuideConfig config) {
        var sb = new StringBuilder(512);
        sb.append("<section class=\"sg-box sg-overview\"")
            .append(dataAttrs(series, null, config))
            .append('>');
        sb.append("<div class=\"sg-nav-head\"><span class=\"sg-badge\">系列文</span> ")
            .append("<strong class=\"sg-title\">").append(escape(series.name())).append("</strong> ")
            .append("<span class=\"sg-pos\">共 ").append(series.total()).append(" 集</span>")
            .append("<span class=\"sg-progress-text\"></span></div>");
        appendProgressBar(sb);
        appendList(sb, series, null);
        sb.append("<div class=\"sg-footer sg-resume\" hidden></div>");
        sb.append("</section>");
        return sb.toString();
    }

    public static String renderOverviewAll(Collection<SeriesInfo> all, SeriesGuideConfig config) {
        if (all.isEmpty()) {
            return renderEmpty("目前還沒有任何系列文。");
        }
        var sb = new StringBuilder();
        sb.append("<div class=\"sg-overview-all\">");
        for (var series : all) {
            sb.append(renderOverview(series, config));
        }
        sb.append("</div>");
        return sb.toString();
    }

    public static String renderEmpty(String message) {
        return "<div class=\"sg-box sg-empty\">" + escape(message) + "</div>";
    }

    private static void appendProgressBar(StringBuilder sb) {
        sb.append("<div class=\"sg-progress\" hidden><div class=\"sg-progress-bar\"></div></div>");
    }

    private static void appendList(StringBuilder sb, SeriesInfo series, String currentPost) {
        sb.append("<ul class=\"sg-list\">");
        for (var item : series.items()) {
            boolean current = item.name().equals(currentPost);
            sb.append("<li class=\"sg-item").append(current ? " sg-current" : "")
                .append("\" data-sg-post=\"").append(escape(item.name())).append("\">")
                .append("<span class=\"sg-ep\">").append(item.episode()).append(".</span> ");
            if (current) {
                sb.append("<span class=\"sg-link\" aria-current=\"page\">")
                    .append(escape(item.title())).append("</span>");
            } else {
                sb.append("<a class=\"sg-link\" href=\"").append(escape(href(item))).append("\">")
                    .append(escape(item.title())).append("</a>");
            }
            sb.append("<span class=\"sg-read-mark\" title=\"已讀\"></span>");
            sb.append("</li>");
        }
        sb.append("</ul>");
    }

    private static String dataAttrs(SeriesInfo series, String currentPost,
                                    SeriesGuideConfig config) {
        var sb = new StringBuilder();
        sb.append(" data-sg-series=\"").append(escape(series.name())).append('"')
            .append(" data-sg-total=\"").append(series.total()).append('"')
            .append(" data-sg-progress=\"").append(config.isEnableProgress()).append('"');
        if (currentPost != null) {
            sb.append(" data-sg-current=\"").append(escape(currentPost)).append('"');
        }
        return sb.toString();
    }

    private static String href(SeriesItem item) {
        return item.permalink() == null ? "#" : item.permalink();
    }

    static String escape(String text) {
        if (text == null) {
            return "";
        }
        var sb = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
