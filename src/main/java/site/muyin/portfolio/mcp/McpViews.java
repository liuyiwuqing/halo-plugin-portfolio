package site.muyin.portfolio.mcp;

import run.halo.app.extension.ListResult;
import site.muyin.portfolio.model.ProjectOptions;
import site.muyin.portfolio.model.RepositorySnapshot;
import site.muyin.portfolio.setting.PortfolioSetting;
import site.muyin.portfolio.scheme.Project;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** 明确的输出白名单，不序列化 Extension metadata 与内部字段。 */
final class McpViews {
    private McpViews() {
    }

    static Map<String, Object> values(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object value = pairs[i + 1];
            if (value != null) result.put((String) pairs[i], value instanceof Enum<?> e ? e.name() : value);
        }
        return result;
    }

    static <T, V> Map<String, Object> page(ListResult<T> page, Function<T, V> mapper) {
        var items = page.getItems().stream().map(mapper).toList();
        return values("page", page.getPage(), "size", page.getSize(), "total", page.getTotal(),
                "hasNext", page.hasNext(), "hasPrevious", page.hasPrevious(), "items", items);
    }

    static Map<String, Object> snapshot(RepositorySnapshot s) {
        if (s == null) return null;
        return values("provider", s.provider(), "owner", s.owner(), "name", s.name(), "url", s.url(),
                "suggestedSlug", s.suggestedSlug(), "description", s.description(), "homepage", s.homepage(),
                "language", s.language(), "license", s.license(), "defaultBranch", s.defaultBranch(),
                "stars", s.stars(), "forks", s.forks(), "openIssues", s.openIssues(), "topics", s.topics(),
                "archived", s.archived(), "pushedAt", s.pushedAt(), "syncedAt", s.syncedAt(),
                "readme", s.readme(), "readmeUrl", s.readmeUrl());
    }

    static Map<String, Object> project(Project p) {
        return values("slug", p.getSlug(), "title", p.getTitle(), "summary", p.getSummary(),
                "content", p.getContent(), "cover", p.getCover(), "platform", p.getPlatform(),
                "type", p.getType(), "techStacks", p.getTechStacks(), "tags", p.getTags(),
                "repoUrl", p.getRepoUrl(), "demoUrl", p.getDemoUrl(), "docsUrl", p.getDocsUrl(),
                "sourceProvider", p.getSourceProvider(), "repoOwner", p.getRepoOwner(),
                "repoName", p.getRepoName(), "repository", snapshot(p.getRepository()),
                "priority", p.getPriority(), "featured", p.getFeatured(), "status", p.getStatus(),
                "createTime", p.getCreateTime(), "updateTime", p.getUpdateTime());
    }

    static Map<String, Object> optionItem(PortfolioSetting.OptionItem item) {
        return values("label", item.getLabel(), "value", item.getValue());
    }

    static Map<String, Object> options(ProjectOptions options) {
        return values("platformOptions", options.platformOptions().stream().map(McpViews::optionItem).toList(),
                "typeOptions", options.typeOptions().stream().map(McpViews::optionItem).toList());
    }
}
