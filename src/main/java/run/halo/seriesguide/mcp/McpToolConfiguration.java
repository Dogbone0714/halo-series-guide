package run.halo.seriesguide.mcp;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.seriesguide.SeriesService;

/**
 * 只有在安裝並啟用 Halo MCP Server 外掛時才註冊系列文 MCP 工具。
 *
 * <p>條件必須寫成字串類別名稱：沒有 MCP Server 時，執行環境中不存在該 API 類別。
 */
@Configuration
@ConditionalOnClass(name = "run.halo.mcpserver.api.McpToolProvider")
public class McpToolConfiguration {

    @Bean
    SeriesMcpToolProvider seriesMcpToolProvider(SeriesService seriesService,
                                                ReactiveExtensionClient client) {
        return new SeriesMcpToolProvider(seriesService, client);
    }
}
