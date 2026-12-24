package site.muyin.portfolio.mcp;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListResult;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolInvocation;
import run.halo.mcpserver.api.McpToolResult;
import site.muyin.portfolio.enums.ProjectStatus;
import site.muyin.portfolio.model.ProjectOptions;
import site.muyin.portfolio.model.RepositorySnapshot;
import site.muyin.portfolio.query.ProjectQuery;
import site.muyin.portfolio.service.PortfolioSettingService;
import site.muyin.portfolio.service.ProjectService;
import site.muyin.portfolio.service.RepositoryService;
import site.muyin.portfolio.setting.PortfolioSetting;
import site.muyin.portfolio.scheme.Project;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PortfolioMcpToolProviderTest {
    private ProjectService projects;
    private RepositoryService repositories;
    private PortfolioSettingService settings;
    private List<McpToolDefinition> tools;

    @BeforeEach
    void setup() {
        projects = mock(ProjectService.class);
        repositories = mock(RepositoryService.class);
        settings = mock(PortfolioSettingService.class);
        tools = new PortfolioMcpToolProvider(new McpToolSupport(), projects, repositories, settings)
                .tools().collectList().block();
    }

    private McpToolDefinition tool(String name) {
        return tools.stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    private McpToolResult invoke(String name, Map<String, Object> args) {
        return tool(name).handler().execute(new McpToolInvocation(name, args)).block();
    }

    private static void assertError(McpToolResult result, String code) {
        assertTrue(result.error());
        assertEquals(code, ((Map<?, ?>) result.structuredContent().get("error")).get("code"));
    }

    @Test
    void registersAllToolsAndReadOnlyFlags() {
        assertEquals(9, tools.size());
        var readOnly = tools.stream().filter(t -> t.annotations().readOnlyHint())
                .map(McpToolDefinition::name).toList();
        assertEquals(List.of("list_portfolio_projects", "get_portfolio_project", "update_portfolio_project",
                "preview_portfolio_repository", "get_portfolio_options"), readOnly);
    }

    @Test
    void invalidArgumentsReturnStructuredError() {
        assertError(invoke("get_portfolio_project", Map.of()), "INVALID_ARGUMENT");
        assertError(invoke("list_portfolio_projects", Map.of("status", "bogus", "featured", "yes")), "INVALID_ARGUMENT");
        assertError(invoke("create_portfolio_project", Map.of("slug", "x")), "INVALID_ARGUMENT");
        assertError(invoke("preview_portfolio_repository", Map.of("repoUrl", "")), "INVALID_ARGUMENT");
        verifyNoInteractions(projects, repositories, settings);
    }

    @Test
    void listProjectsPassesFilters() {
        ListResult<Project> page = new ListResult<>(1, 20, 0L, List.<Project>of());
        when(projects.list(any(ProjectQuery.class))).thenReturn(Mono.just(page));
        var result = invoke("list_portfolio_projects", Map.of("status", "published", "keyword", "halo",
                "featured", true));
        assertFalse(result.error());
        verify(projects).list(argThat(q -> "published".equals(q.getStatus())
                && "halo".equals(q.getKeyword()) && "true".equals(q.getFeatured())));
    }

    @Test
    void getProjectProjectsWhitelistedFields() {
        var project = new Project();
        project.setSlug("demo");
        project.setTitle("Demo");
        project.setStatus(ProjectStatus.PUBLISHED);
        project.setFeatured(true);
        when(projects.getBySlug("demo")).thenReturn(Mono.just(project));
        var result = invoke("get_portfolio_project", Map.of("slug", "demo"));
        assertFalse(result.error());
        assertEquals("demo", result.structuredContent().get("slug"));
        assertEquals("PUBLISHED", result.structuredContent().get("status"));
        assertEquals(Set.of("slug", "title", "status", "featured"), result.structuredContent().keySet());
    }

    @Test
    void createProjectDelegates() {
        when(projects.create(any())).thenReturn(Mono.just(new Project().setSlug("demo").setTitle("Demo")));
        var result = invoke("create_portfolio_project", Map.of("title", "Demo",
                "techStacks", List.of("Java"), "featured", true));
        assertFalse(result.error());
        verify(projects).create(argThat(p -> "Demo".equals(p.getTitle())
                && p.getTechStacks().equals(List.of("Java")) && Boolean.TRUE.equals(p.getFeatured())));
    }

    @Test
    void updateProjectOnlySetsProvidedFields() {
        when(projects.update(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        var result = invoke("update_portfolio_project", Map.of("slug", "demo", "title", "New"));
        assertFalse(result.error());
        verify(projects).update(argThat(p -> "demo".equals(p.getSlug()) && "New".equals(p.getTitle())
                && p.getTags() == null && p.getStatus() == null));
    }

    @Test
    void previewRepositoryProjectsSnapshot() {
        var snapshot = new RepositorySnapshot("github", "o", "r", "https://github.com/o/r", "r",
                "desc", "", "Java", "MIT", "main", 10, 2, 1, List.of("halo"), false,
                "2026-01-01", "2026-01-02", "# readme", "https://github.com/o/r#readme");
        when(repositories.preview("https://github.com/o/r")).thenReturn(Mono.just(snapshot));
        var result = invoke("preview_portfolio_repository", Map.of("repoUrl", "https://github.com/o/r"));
        assertFalse(result.error());
        assertEquals(10, ((Number) result.structuredContent().get("stars")).intValue());
        assertEquals("https://github.com/o/r", result.structuredContent().get("url"));
    }

    @Test
    void syncRepositoryDelegates() {
        when(repositories.sync("demo")).thenReturn(Mono.just(new Project().setSlug("demo")));
        var result = invoke("sync_portfolio_repository", Map.of("slug", "demo"));
        assertFalse(result.error());
        verify(repositories).sync("demo");
    }

    @Test
    void optionsProjectWhitelistedFields() {
        var options = new ProjectOptions(List.of(new PortfolioSetting.OptionItem("GitHub", "github")),
                List.of(new PortfolioSetting.OptionItem("插件", "plugin")));
        when(settings.getProjectOptions()).thenReturn(Mono.just(options));
        var result = invoke("get_portfolio_options", Map.of());
        assertFalse(result.error());
        assertEquals(1, ((List<?>) result.structuredContent().get("platformOptions")).size());
        assertEquals("github", ((Map<?, ?>) ((List<?>) result.structuredContent().get("platformOptions"))
                .get(0)).get("value"));
    }

    @Test
    void errorsDoNotLeakExceptionMessage() {
        when(projects.getBySlug("demo")).thenReturn(Mono.error(new IllegalStateException("secret=token")));
        var result = invoke("get_portfolio_project", Map.of("slug", "demo"));
        assertError(result, "INTERNAL");
        assertFalse(result.structuredContent().toString().contains("secret=token"));
    }
}
