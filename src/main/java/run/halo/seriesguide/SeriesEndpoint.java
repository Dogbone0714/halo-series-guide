package run.halo.seriesguide;

import static org.springframework.web.reactive.function.server.RequestPredicates.GET;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

/**
 * 公開 API，讓主題或其他頁面用 JavaScript 取得系列資料。
 *
 * <ul>
 *   <li>GET /apis/api.series-guide.halo.run/v1alpha1/series</li>
 *   <li>GET /apis/api.series-guide.halo.run/v1alpha1/series/{name}</li>
 * </ul>
 */
@Configuration
public class SeriesEndpoint {

    static final String BASE = "/apis/api.series-guide.halo.run/v1alpha1/series";

    @Bean
    RouterFunction<ServerResponse> seriesGuideRouter(SeriesService seriesService) {
        return RouterFunctions.route()
            .route(GET(BASE), request -> seriesService.listAll()
                .flatMap(map -> ServerResponse.ok()
                    .bodyValue(List.copyOf(map.values()))))
            .route(GET(BASE + "/{name}"), request -> seriesService
                .find(request.pathVariable("name"))
                .flatMap(series -> ServerResponse.ok().bodyValue(series))
                .switchIfEmpty(ServerResponse.status(HttpStatus.NOT_FOUND).build()))
            .build();
    }
}
