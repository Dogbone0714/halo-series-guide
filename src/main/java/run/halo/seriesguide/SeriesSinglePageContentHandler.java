package run.halo.seriesguide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import run.halo.app.plugin.ReactiveSettingFetcher;
import run.halo.app.theme.ReactiveSinglePageContentHandler;

/**
 * 讓獨立頁面（例如 /sta 特選專區）可以用 {@code [series-guide]} 短代碼列出系列。
 */
@Component
public class SeriesSinglePageContentHandler implements ReactiveSinglePageContentHandler {

    private static final Logger log =
        LoggerFactory.getLogger(SeriesSinglePageContentHandler.class);

    private final SeriesService seriesService;
    private final ReactiveSettingFetcher settingFetcher;

    public SeriesSinglePageContentHandler(SeriesService seriesService,
                                          ReactiveSettingFetcher settingFetcher) {
        this.seriesService = seriesService;
        this.settingFetcher = settingFetcher;
    }

    @Override
    public Mono<SinglePageContentContext> handle(SinglePageContentContext context) {
        if (!ShortcodeProcessor.containsShortcode(context.getContent())) {
            return Mono.just(context);
        }
        return SettingsSupport.fetch(settingFetcher)
            .flatMap(config -> ShortcodeProcessor.process(context.getContent(), seriesService,
                config))
            .map(content -> {
                context.setContent(content);
                return context;
            })
            .defaultIfEmpty(context)
            .onErrorResume(e -> {
                log.warn("Failed to render series guide shortcode for single page", e);
                return Mono.just(context);
            });
    }
}
