package site.muyin.portfolio.mcp;

import java.util.Map;

import static site.muyin.portfolio.mcp.McpSchemas.fields;
import static site.muyin.portfolio.mcp.McpSchemas.object;

final class McpOutputs {
    private McpOutputs() {
    }

    static Map<String, Object> type(String type) {
        return Map.of("type", type);
    }

    static Map<String, Object> model(String strings, String integers, String numbers, String booleans) {
        var properties = fields();
        add(properties, strings, "string");
        add(properties, integers, "integer");
        add(properties, numbers, "number");
        add(properties, booleans, "boolean");
        return object(properties);
    }

    private static void add(Map<String, Object> properties, String names, String type) {
        if (!names.isBlank()) for (String name : names.split(" ")) properties.put(name, type(type));
    }

    static Map<String, Object> arrayOf(Map<String, Object> item) {
        return Map.of("type", "array", "items", item);
    }

    static Map<String, Object> pageOf(Map<String, Object> item) {
        return object(fields("page", type("integer"), "size", type("integer"), "total", type("integer"),
                "hasNext", type("boolean"), "hasPrevious", type("boolean"),
                "items", arrayOf(item)), "page", "size", "total", "hasNext", "hasPrevious", "items");
    }

    static Map<String, Object> snapshot() {
        var schema = model("provider owner name url suggestedSlug description homepage language license "
                + "defaultBranch pushedAt syncedAt readme readmeUrl", "", "", "archived");
        @SuppressWarnings("unchecked")
        var properties = (Map<String, Object>) schema.get("properties");
        properties.put("topics", arrayOf(type("string")));
        properties.put("stars", type("integer"));
        properties.put("forks", type("integer"));
        properties.put("openIssues", type("integer"));
        return schema;
    }

    static Map<String, Object> project() {
        var schema = model("slug title summary content cover platform type repoUrl demoUrl docsUrl "
                        + "sourceProvider repoOwner repoName priority createTime updateTime",
                "", "", "featured");
        @SuppressWarnings("unchecked")
        var properties = (Map<String, Object>) schema.get("properties");
        properties.put("status", type("string"));
        properties.put("techStacks", arrayOf(type("string")));
        properties.put("tags", arrayOf(type("string")));
        properties.put("repository", snapshot());
        return schema;
    }

    static Map<String, Object> optionItem() {
        return model("label value", "", "", "");
    }

    static Map<String, Object> options() {
        return object(fields("platformOptions", arrayOf(optionItem()), "typeOptions", arrayOf(optionItem())),
                "platformOptions", "typeOptions");
    }
}
