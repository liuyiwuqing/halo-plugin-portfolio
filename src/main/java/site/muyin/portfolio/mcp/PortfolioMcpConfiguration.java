package site.muyin.portfolio.mcp;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import site.muyin.portfolio.service.PortfolioSettingService;
import site.muyin.portfolio.service.ProjectService;
import site.muyin.portfolio.service.RepositoryService;

/** API 只在 mcp-server 可用时由插件依赖类加载器提供。Provider 本身不能使用组件扫描。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = "run.halo.mcpserver.api.McpToolProvider")
public class PortfolioMcpConfiguration {
    @Bean
    McpToolSupport portfolioMcpToolSupport() {
        return new McpToolSupport();
    }

    @Bean
    PortfolioMcpToolProvider portfolioMcpToolProvider(McpToolSupport support, ProjectService projects,
                                                      RepositoryService repositories,
                                                      PortfolioSettingService settings) {
        return new PortfolioMcpToolProvider(support, projects, repositories, settings);
    }
}
