package run.halo.seriesguide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import run.halo.app.plugin.ReactiveSettingFetcher;
import run.halo.app.theme.ReactivePostContentHandler;

/**
 * 在系列文章的開頭插入系列目錄、結尾插入上一集／下一集。
 */
@Component
public class SeriesPostContentHandler implements ReactivePostContentHandler {

    private static final Logger log = LoggerFactory.getLogger(SeriesPostContentHandler.class);

    private final SeriesService seriesService;
    private final ReactiveSettingFetcher settingFetcher;

    public SeriesPostContentHandler(SeriesService seriesService,
                                    ReactiveSettingFetcher settingFetcher) {
        this.seriesService = seriesService;
        this.settingFetcher = settingFetcher;
    }

    @Override
    public Mono<PostContentContext> handle(PostContentContext context) {
        var post = context.getPost();
        var seriesName = post == null ? null : SeriesService.seriesNameOf(post);
        var hasShortcode = ShortcodeProcessor.containsShortcode(context.getContent());
        if (seriesName == null && !hasShortcode) {
            return Mono.just(context);
        }
        return SettingsSupport.fetch(settingFetcher)
            .flatMap(config -> ShortcodeProcessor
                .process(context.getContent(), seriesService, config)
                .defaultIfEmpty("")
                .flatMap(content -> {
                    if (seriesName == null) {
                        context.setContent(content);
                        return Mono.just(context);
                    }
                    var postName = post.getMetadata().getName();
                    return seriesService.find(seriesName)
                        .filter(series -> series.indexOf(postName) >= 0)
                        .map(series -> {
                            var sb = new StringBuilder();
                            if (config.isShowTopToc()) {
                                sb.append(SeriesRenderer.renderTopToc(series, postName, config));
                            }
                            sb.append(content);
                            if (config.isShowBottomNav()) {
                                sb.append(SeriesRenderer.renderBottomNav(series, postName, config));
                            }
                            return sb.toString();
                        })
                        .defaultIfEmpty(content)
                        .map(finalContent -> {
                            context.setContent(finalContent);
                            return context;
                        });
                }))
            .onErrorResume(e -> {
                log.warn("Failed to render series guide for post", e);
                return Mono.just(context);
            });
    }
}
