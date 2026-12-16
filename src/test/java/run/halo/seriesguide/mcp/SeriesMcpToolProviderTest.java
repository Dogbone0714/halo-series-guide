package run.halo.seriesguide.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.core.extension.content.Post;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolException;
import run.halo.mcpserver.api.McpToolInvocation;
import run.halo.seriesguide.SeriesGuideTest;
import run.halo.seriesguide.SeriesService;

class SeriesMcpToolProviderTest {

    private static McpToolDefinition tool(SeriesMcpToolProvider provider, String name) {
        return provider.tools().filter(t -> t.name().equals(name)).blockFirst();
    }

    @SuppressWarnings("unchecked")
    private static ReactiveExtensionClient clientWith(Post... posts) {
        var client = mock(ReactiveExtensionClient.class);
        when(client.list(any(), any(), isNull())).thenAnswer(inv -> {
            Predicate<Post> filter = inv.getArgument(1);
            return Flux.just(posts).filter(filter);
        });
        return client;
    }

    @Test
    void declaresFourTools() {
        var provider = new SeriesMcpToolProvider(mock(SeriesService.class),
            mock(ReactiveExtensionClient.class));
        assertEquals(List.of("list_series", "get_series", "get_post_series", "set_post_series"),
            provider.tools().map(McpToolDefinition::name).collectList().block());
    }

    @Test
    void listAndGetSeries() {
        var draft = SeriesGuideTest.post("d", "草稿", "樹莓派", "3", 3);
        draft.getMetadata().getLabels().put(Post.PUBLISHED_LABEL, "false");
        var client = clientWith(
            SeriesGuideTest.post("a", "第一集", "樹莓派", "1", 1),
            SeriesGuideTest.post("b", "第二集", "樹莓派", "2", 2),
            draft);
        var provider = new SeriesMcpToolProvider(new SeriesService(client), client);

        StepVerifier.create(tool(provider, "list_series").handler()
                .execute(new McpToolInvocation("list_series", Map.of())))
            .assertNext(result -> {
                assertFalse(result.error());
                assertEquals(1, result.structuredContent().get("total"));
            })
            .verifyComplete();

        StepVerifier.create(tool(provider, "get_series").handler()
                .execute(new McpToolInvocation("get_series", Map.of("name", " 樹莓派 "))))
            .assertNext(result -> {
                var items = (List<?>) result.structuredContent().get("items");
                assertEquals(2, items.size());
                assertEquals("b", ((Map<?, ?>) items.get(1)).get("postName"));
            })
            .verifyComplete();

        StepVerifier.create(tool(provider, "get_series").handler()
                .execute(new McpToolInvocation("get_series",
                    Map.of("name", "樹莓派", "includeUnpublished", true))))
            .assertNext(result -> {
                var items = (List<?>) result.structuredContent().get("items");
                assertEquals(3, items.size());
                assertEquals(false, ((Map<?, ?>) items.get(2)).get("published"));
            })
            .verifyComplete();

        StepVerifier.create(tool(provider, "get_series").handler()
                .execute(new McpToolInvocation("get_series", Map.of("name", "不存在"))))
            .expectError(McpToolException.class)
            .verify();
    }

    @Test
    void setPostSeriesAppendsToEnd() {
        var a = SeriesGuideTest.post("a", "第一集", "S", "1", 1);
        var b = SeriesGuideTest.post("b", "第二集", "S", "2.5", 2);
        var c = SeriesGuideTest.post("c", "新文章", null, null, 3);
        var client = clientWith(a, b, c);
        when(client.fetch(eq(Post.class), eq("c"))).thenReturn(Mono.just(c));
        when(client.update(any(Post.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        var provider = new SeriesMcpToolProvider(new SeriesService(client), client);

        StepVerifier.create(tool(provider, "set_post_series").handler()
                .execute(new McpToolInvocation("set_post_series",
                    Map.of("postName", "c", "series", "S"))))
            .assertNext(result -> {
                assertFalse(result.error());
                assertEquals("3", c.getMetadata().getAnnotations().get(SeriesService.ORDER_ANNO));
                assertEquals(3, result.structuredContent().get("episode"));
                assertEquals("b", ((Map<?, ?>) result.structuredContent().get("previous"))
                    .get("postName"));
            })
            .verifyComplete();
    }

    @Test
    void invalidArgumentsBecomeErrors() {
        var client = clientWith();
        var provider = new SeriesMcpToolProvider(new SeriesService(client), client);
        StepVerifier.create(tool(provider, "set_post_series").handler()
                .execute(new McpToolInvocation("set_post_series",
                    Map.of("postName", "c", "series", "S", "order", -1))))
            .expectError(McpToolException.class)
            .verify();
    }

    @Test
    void applySeriesAndOrderHelpers() {
        var post = SeriesGuideTest.post("x", "X", "舊系列", "4", 1);
        SeriesMcpToolProvider.applySeries(post, "新系列", 1.5);
        assertEquals("新系列", post.getMetadata().getAnnotations().get(SeriesService.SERIES_ANNO));
        assertEquals("1.5", post.getMetadata().getAnnotations().get(SeriesService.ORDER_ANNO));
        SeriesMcpToolProvider.applySeries(post, null, null);
        assertNull(post.getMetadata().getAnnotations().get(SeriesService.SERIES_ANNO));
        assertNull(post.getMetadata().getAnnotations().get(SeriesService.ORDER_ANNO));

        assertEquals("2", SeriesMcpToolProvider.formatOrder(2.0));
        assertEquals(2.0, SeriesMcpToolProvider.parseOrder(2));
        assertEquals(1.5, SeriesMcpToolProvider.parseOrder("1.5"));
        assertNull(SeriesMcpToolProvider.parseOrder(null));
        assertThrows(McpToolException.class, () -> SeriesMcpToolProvider.parseOrder(-1));
        assertThrows(McpToolException.class, () -> SeriesMcpToolProvider.parseOrder("abc"));
    }
}
