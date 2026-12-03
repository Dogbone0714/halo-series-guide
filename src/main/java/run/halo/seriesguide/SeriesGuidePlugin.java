package run.halo.seriesguide;

import org.springframework.stereotype.Component;
import run.halo.app.plugin.BasePlugin;
import run.halo.app.plugin.PluginContext;

/**
 * 系列文導覽外掛入口。
 */
@Component
public class SeriesGuidePlugin extends BasePlugin {

    public SeriesGuidePlugin(PluginContext pluginContext) {
        super(pluginContext);
    }
}
