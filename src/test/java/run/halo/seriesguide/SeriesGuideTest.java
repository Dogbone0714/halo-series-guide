package run.halo.seriesguide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import run.halo.app.core.extension.content.Post;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

public class SeriesGuideTest {

    public static Post post(String name, String title, String series, String order, long publishSec) {
        var post = new Post();
        var metadata = new Metadata();
        metadata.setName(name);
        Map<String, String> annotations = new HashMap<>();
        if (series != null) {
            annotations.put(SeriesService.SERIES_ANNO, series);
        }
        if (order != null) {
            annotations.put(SeriesService.ORDER_ANNO, order);
        }
        metadata.setAnnotations(annotations);
        metadata.setLabels(new HashMap<>(Map.of(Post.PUBLISHED_LABEL, "true")));
        post.setMetadata(metadata);
        var spec = new Post.PostSpec();
        spec.setTitle(title);
        spec.setPublish(true);
        spec.setDeleted(false);
        spec.setVisible(Post.VisibleEnum.PUBLIC);
        spec.setPublishTime(Instant.ofEpochSecond(publishSec));
        post.setSpec(spec);
        var status = new Post.PostStatus();
        status.setPermalink("/archives/" + name);
        post.setStatus(status);
        return post;
    }

    @Test
    void groupsAndSortsByOrderThenPublishTime() {
        var posts = List.of(
            post("p3", "Part 3", "樹莓派", "3", 30),
            post("p1", "Part 1", "樹莓派", "1", 10),
            post("p2", "Part 2", " 樹莓派 ", "2", 20),
            post("x", "番外", "樹莓派", "1.5", 5),
            post("noorder", "沒有集數", "樹莓派", null, 1),
            post("s1", "特選 #1", "特殊選才經驗傳承談", "1", 100),
            post("other", "一般文章", null, null, 50)
        );
        var map = SeriesService.group(posts);
        assertEquals(List.of("特殊選才經驗傳承談", "樹莓派"), List.copyOf(map.keySet()));
        var pi = map.get("樹莓派");
        assertEquals(5, pi.total());
        assertEquals(List.of("p1", "x", "p2", "p3", "noorder"),
            pi.items().stream().map(SeriesItem::name).toList());
        assertEquals(3, pi.items().get(2).episode());
        assertEquals(2, pi.indexOf("p2"));
    }

    @Test
    void filtersUnpublishedAndPrivate() {
        var draft = post("d", "草稿", "S", "1", 1);
        draft.getMetadata().getLabels().put(Post.PUBLISHED_LABEL, "false");
        var priv = post("p", "私密", "S", "2", 2);
        priv.getSpec().setVisible(Post.VisibleEnum.PRIVATE);
        var ok = post("o", "公開", "S", "3", 3);
        assertFalse(SeriesService.isVisibleSeriesPost(draft));
        assertFalse(SeriesService.isVisibleSeriesPost(priv));
        assertTrue(SeriesService.isVisibleSeriesPost(ok));
    }

    @Test
    void rendersTopTocAndBottomNav() {
        var map = SeriesService.group(List.of(
            post("a", "第一集", "S", "1", 1),
            post("b", "第二集 <b>", "S", "2", 2),
            post("c", "第三集", "S", "3", 3)));
        var series = map.get("S");
        var config = new SeriesGuideConfig();
        var top = SeriesRenderer.renderTopToc(series, "b", config);
        assertTrue(top.contains("第 2 / 3 集"));
        assertTrue(top.contains("第二集 &lt;b&gt;"));
        assertTrue(top.contains("href=\"/archives/a\""));
        var bottom = SeriesRenderer.renderBottomNav(series, "b", config);
        assertTrue(bottom.contains("sg-prev\" href=\"/archives/a\""));
        assertTrue(bottom.contains("sg-next\" href=\"/archives/c\""));
        var first = SeriesRenderer.renderBottomNav(series, "a", config);
        assertTrue(first.contains("這是第一集"));
    }

    @Test
    void parsesShortcodeVariants() {
        assertNull(ShortcodeProcessor.parseName(""));
        assertEquals("樹莓派", ShortcodeProcessor.parseName(" name=\"樹莓派\""));
        assertEquals("A & B", ShortcodeProcessor.parseName(" name=&quot;A &amp; B&quot;"));
        assertEquals("特選", ShortcodeProcessor.parseName(" series=“特選”"));
        assertEquals("abc", ShortcodeProcessor.parseName(" name=abc"));
    }

    @Test
    void replacesShortcodesInContent() {
        var client = mock(ReactiveExtensionClient.class);
        when(client.list(any(), any(), isNull())).thenReturn(Flux.just(
            post("a", "第一集", "樹莓派", "1", 1),
            post("b", "第二集", "樹莓派", "2", 2)));
        var service = new SeriesService(client);
        var content = "<h2>特選專區</h2><p>[series-guide name=&quot;樹莓派&quot;]</p>"
            + "<p>[series-guide name=\"不存在\"]</p><p>[series-guide]</p>";
        StepVerifier.create(ShortcodeProcessor.process(content, service, new SeriesGuideConfig()))
            .assertNext(html -> {
                assertFalse(html.contains("[series-guide"));
                assertTrue(html.startsWith("<h2>特選專區</h2><section class=\"sg-box sg-overview\""));
                assertTrue(html.contains("找不到系列「不存在」"));
                assertTrue(html.contains("sg-overview-all"));
                assertTrue(html.contains("共 2 集"));
            })
            .verifyComplete();
    }
}
