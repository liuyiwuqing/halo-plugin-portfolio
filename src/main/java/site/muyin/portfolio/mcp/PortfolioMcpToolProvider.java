package site.muyin.portfolio.mcp;

import org.springframework.util.MultiValueMap;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolProvider;
import site.muyin.portfolio.enums.ProjectStatus;
import site.muyin.portfolio.query.ProjectQuery;
import site.muyin.portfolio.scheme.Project;
import site.muyin.portfolio.service.PortfolioSettingService;
import site.muyin.portfolio.service.ProjectService;
import site.muyin.portfolio.service.RepositoryService;

import java.util.List;
import java.util.Map;

import static site.muyin.portfolio.mcp.McpSchemas.*;

public final class PortfolioMcpToolProvider implements McpToolProvider {
    private final McpToolSupport support;
    private final ProjectService projects;
    private final RepositoryService repositories;
    private final PortfolioSettingService settings;

    PortfolioMcpToolProvider(McpToolSupport support, ProjectService projects,
                             RepositoryService repositories, PortfolioSettingService settings) {
        this.support = support;
        this.projects = projects;
        this.repositories = repositories;
        this.settings = settings;
    }

    @Override
    public Flux<McpToolDefinition> tools() {
        return Flux.just(
                support.tool("list_portfolio_projects", "查询项目列表", "Page through portfolio projects (console view). Filter by keyword, platform, type, status (DRAFT/PUBLISHED/ARCHIVED), tag or featured. Read-only.",
                        true, true, paged(fields("keyword", optionalText(200),
                                "platform", optionalText(60), "type", optionalText(60),
                                "status", choice("draft", "published", "archived"), "tag", optionalText(100),
                                "featured", bool())),
                        McpOutputs.pageOf(McpOutputs.project()), args -> {
                            MultiValueMap<String, String> params = McpToolSupport.queryArgs(args);
                            return projects.list(new ProjectQuery(new ReadOnlyQueryExchange(params)))
                                    .map(page -> McpViews.page(page, McpViews::project));
                        }),
                support.tool("get_portfolio_project", "查询项目详情", "Get a portfolio project by slug. Read-only.",
                        true, true, object(fields("slug", text(80)), "slug"), McpOutputs.project(),
                        args -> McpToolSupport.required(projects.getBySlug((String) args.get("slug")))
                                .map(McpViews::project)),
                support.tool("create_portfolio_project", "创建项目", "Create a portfolio project. title is required; slug is normalized from slug or title; status defaults to DRAFT, platform/type default to other, featured defaults to false. Not idempotent.",
                        false, false, object(fields("title", text(120), "slug", optionalText(80),
                                "summary", optionalText(500), "content", optionalText(20000),
                                "cover", optionalText(1000), "platform", optionalText(60),
                                "type", optionalText(60), "techStacks", stringArray(50),
                                "tags", stringArray(50), "repoUrl", optionalText(1000),
                                "demoUrl", optionalText(1000), "docsUrl", optionalText(1000),
                                "sourceProvider", optionalText(60), "repoOwner", optionalText(120),
                                "repoName", optionalText(120), "priority", integer(-100000, 100000),
                                "featured", bool(), "status", choice("draft", "published", "archived")), "title"),
                        McpOutputs.project(), args -> {
                            var project = new Project();
                            applyFields(project, args);
                            return projects.create(project).map(McpViews::project);
                        }),
                support.tool("update_portfolio_project", "更新项目", "Update a portfolio project by slug. Only provided fields are changed; omitted fields keep current values. Changing repoUrl clears the stored repository snapshot. Idempotent for the same input.",
                        true, true, object(fields("slug", text(80), "title", optionalText(120),
                                "summary", optionalText(500), "content", optionalText(20000),
                                "cover", optionalText(1000), "platform", optionalText(60),
                                "type", optionalText(60), "techStacks", stringArray(50),
                                "tags", stringArray(50), "repoUrl", optionalText(1000),
                                "demoUrl", optionalText(1000), "docsUrl", optionalText(1000),
                                "sourceProvider", optionalText(60), "repoOwner", optionalText(120),
                                "repoName", optionalText(120), "priority", integer(-100000, 100000),
                                "featured", bool(), "status", choice("draft", "published", "archived")), "slug"),
                        McpOutputs.project(), args -> {
                            var project = new Project();
                            project.setSlug((String) args.get("slug"));
                            applyFields(project, args);
                            return projects.update(project).map(McpViews::project);
                        }),
                support.tool("delete_portfolio_project", "删除项目", "Delete a portfolio project by slug. Not idempotent; a missing project returns NOT_FOUND.",
                        false, false, object(fields("slug", text(80)), "slug"), McpOutputs.project(),
                        args -> McpToolSupport.required(projects.deleteBySlug((String) args.get("slug")))
                                .map(McpViews::project)),
                support.tool("preview_portfolio_repository", "预览公开仓库", "Fetch metadata and README of a public GitHub/Gitee repository without saving. Read-only.",
                        true, true, object(fields("repoUrl", text(1000)), "repoUrl"), McpOutputs.snapshot(),
                        args -> repositories.preview((String) args.get("repoUrl")).map(McpViews::snapshot)),
                support.tool("import_portfolio_repository", "导入公开仓库", "Import a public GitHub/Gitee repository as a DRAFT project with its current metadata and README. Fails with CONFLICT when the repository was already imported. Not idempotent.",
                        false, false, object(fields("repoUrl", text(1000)), "repoUrl"), McpOutputs.project(),
                        args -> repositories.importRepository((String) args.get("repoUrl"))
                                .map(McpViews::project)),
                support.tool("sync_portfolio_repository", "同步项目仓库快照", "Re-fetch the public repository metadata for an existing project by slug and update its snapshot; README is backfilled only when content/docsUrl are empty. Not idempotent for changing remote data.",
                        false, false, object(fields("slug", text(80)), "slug"), McpOutputs.project(),
                        args -> repositories.sync((String) args.get("slug")).map(McpViews::project)),
                support.tool("get_portfolio_options", "查询项目管理选项", "Get configured platform and type option lists. Read-only.",
                        true, true, object(fields()), McpOutputs.options(),
                        args -> settings.getProjectOptions().map(McpViews::options))
        );
    }

    private static void applyFields(Project p, Map<String, Object> args) {
        if (args.get("title") instanceof String s) p.setTitle(s);
        if (args.containsKey("summary")) p.setSummary(string(args.get("summary")));
        if (args.containsKey("content")) p.setContent(string(args.get("content")));
        if (args.containsKey("cover")) p.setCover(string(args.get("cover")));
        if (args.get("platform") instanceof String s) p.setPlatform(s);
        if (args.get("type") instanceof String s) p.setType(s);
        if (args.containsKey("techStacks")) p.setTechStacks(strings(args.get("techStacks")));
        if (args.containsKey("tags")) p.setTags(strings(args.get("tags")));
        if (args.get("repoUrl") instanceof String s) p.setRepoUrl(s);
        if (args.containsKey("demoUrl")) p.setDemoUrl(string(args.get("demoUrl")));
        if (args.containsKey("docsUrl")) p.setDocsUrl(string(args.get("docsUrl")));
        if (args.get("sourceProvider") instanceof String s) p.setSourceProvider(s);
        if (args.get("repoOwner") instanceof String s) p.setRepoOwner(s);
        if (args.get("repoName") instanceof String s) p.setRepoName(s);
        if (args.get("priority") instanceof Number n) p.setPriority(n.intValue());
        if (args.get("featured") instanceof Boolean b) p.setFeatured(b);
        if (args.get("status") instanceof String s) {
            p.setStatus(java.util.Objects.requireNonNull(ProjectStatus.fromValue(s), "Invalid status: " + s));
        }
    }

    private static String string(Object value) {
        return value == null ? null : value.toString();
    }

    private static List<String> strings(Object value) {
        if (!(value instanceof List<?> list)) return null;
        return list.stream().map(Object::toString).toList();
    }
}
