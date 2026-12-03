package run.halo.seriesguide;

import reactor.core.publisher.Mono;
import run.halo.app.plugin.ReactiveSettingFetcher;

final class SettingsSupport {

    private SettingsSupport() {
    }

    static Mono<SeriesGuideConfig> fetch(ReactiveSettingFetcher fetcher) {
        return fetcher.fetch(SeriesGuideConfig.GROUP, SeriesGuideConfig.class)
            .onErrorResume(e -> Mono.empty())
            .defaultIfEmpty(new SeriesGuideConfig());
    }
}
