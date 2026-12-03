package run.halo.seriesguide;

import org.springframework.stereotype.Component;
import org.thymeleaf.context.ITemplateContext;
import org.thymeleaf.model.IModel;
import org.thymeleaf.processor.element.IElementModelStructureHandler;
import reactor.core.publisher.Mono;
import run.halo.app.plugin.PluginContext;
import run.halo.app.theme.dialect.TemplateHeadProcessor;

/**
 * 在前台頁面的 head 注入樣式與「閱讀進度」腳本。
 */
@Component
public class SeriesHeadProcessor implements TemplateHeadProcessor {

    private final PluginContext pluginContext;

    public SeriesHeadProcessor(PluginContext pluginContext) {
        this.pluginContext = pluginContext;
    }

    @Override
    public Mono<Void> process(ITemplateContext context, IModel model,
                              IElementModelStructureHandler structureHandler) {
        var base = "/plugins/" + pluginContext.getName() + "/assets/static/";
        var version = SeriesRenderer.escape(pluginContext.getVersion());
        var html = """
            <!-- series-guide start -->
            <link rel="stylesheet" href="%sseries-guide.css?v=%s" />
            <script defer src="%sseries-guide.js?v=%s"></script>
            <!-- series-guide end -->
            """.formatted(base, version, base, version);
        model.add(context.getModelFactory().createText(html));
        return Mono.empty();
    }
}
