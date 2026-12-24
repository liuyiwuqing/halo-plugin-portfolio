# 项目集插件接入 Halo MCP Server

项目集插件贡献 9 个 MCP Tools：5 个查询工具、4 个写入工具，覆盖项目维护、仓库预览/导入/同步与管理选项。协议入口、访问密钥、逐工具授权和调用记录由 Halo MCP Server 提供；插件复用现有领域服务。

- API 版本：`run.halo.mcpserver:api:1.5.0`（`compileOnly` + `testImplementation`）。
- 可选依赖：`mcp-server?: ">=1.5.0 & <2.0.0"`。
- 注册方式：`PortfolioMcpConfiguration` 使用 `@ConditionalOnClass(name = "run.halo.mcpserver.api.McpToolProvider")`，Provider 不参与组件扫描。
- 权限：插件无独立授权开关，`permission` 回调固定放行，由 MCP Server 的访问密钥与逐工具授权控制。

## 工具清单

| 类型 | 本地名称 | 能力与边界 |
| --- | --- | --- |
| 查询 | `list_portfolio_projects` | 后台分页查询项目，支持 `keyword`、`platform`、`type`、`status`、`tag`、`featured` |
| 查询 | `get_portfolio_project` | 按 slug 查询项目详情 |
| 写入 | `create_portfolio_project` | 创建项目；`title` 必填，`slug` 由 slug 或标题规范化生成，状态默认 draft |
| 写入 | `update_portfolio_project` | 按 slug 更新项目；仅覆盖传入字段；更改 `repoUrl` 会清空仓库快照 |
| 写入 | `delete_portfolio_project` | 按 slug 删除项目；不存在返回 NOT_FOUND |
| 查询 | `preview_portfolio_repository` | 读取公开 GitHub/Gitee 仓库元数据与 README，不保存 |
| 写入 | `import_portfolio_repository` | 导入公开仓库为草稿项目；已导入返回 `CONFLICT` |
| 写入 | `sync_portfolio_repository` | 重新同步项目仓库快照；仅在 content/docsUrl 为空时回填 README |
| 查询 | `get_portfolio_options` | 查询平台与类型选项列表 |

## 输入与输出

- 分页参数 `page` 从 1 开始，`size` 默认 20、最大 100。
- 状态使用小写值：`draft`、`published`、`archived`（与项目查询参数一致）；`featured` 为布尔。
- `create_portfolio_project` 必填 `title`；`techStacks`、`tags` 为字符串数组（最多 50 项）。
- 省略字段在更新时保持现值；但 `summary`/`content`/`cover`/`techStacks`/`tags`/`demoUrl`/`docsUrl` 等服务层允许清空的字段在工具中传入空字符串或空数组即可清空。
- 输出为显式白名单字段，不返回 Extension metadata。
- 错误统一返回结构化的 `INVALID_ARGUMENT`、`NOT_FOUND`、`CONFLICT`、`FORBIDDEN`、`TOOL_TIMEOUT`、`INTERNAL`。

## 未暴露的能力

- 公开页面列表与推荐项目接口基于同一查询服务，可直接使用 `list_portfolio_projects` 并传 `status=published`、`featured=true`。

## 验证

```bash
./gradlew test --tests 'site.muyin.portfolio.*' -x processResources -x processUiResources
```
