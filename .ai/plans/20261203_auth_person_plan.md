# 实施计划：登录与人员管理（M-05 + M-01）

日期：2026-12-03　|　状态：待确认（方案已定稿草案，等待人工评审后开工）
上游方案：`docs/design/M-05-身份与权限-设计方案.md`、`docs/design/M-01-人员档案-设计方案.md`
里程碑：M1（PRD §14）

## 一、目标与范围

打通「登录 → 人员名册 → 统计口径」最小闭环，为 M-02 任务模块提供人员主数据与身份判定能力。

范围内：
- M-05：`auth/login`、JWT 签发与解析、角色拦截、登录页、路由守卫、1009 跳转。
- M-01：`team_person` 迁移与种子、5 个接口、人员页面（列表/统计/新增/编辑/删除）、删除引用校验端口。
- 两者契约与用例回写。

范围外（明确不做）：口令与用户表、人员导入导出、人员详情页、软删除、拼音排序（详见各方案「不做清单」）。

## 二、交付顺序（关键约束）

```text
T0 公共支撑（M-07）──► T1 建表+种子 ──► T2 人员「只读」接口 ──► T3 登录（M-05）
                                                                      │
                                                                      ▼
                                              T4 人员写接口 ◄──── 需要角色判定
                                                   │
                                                   ▼
                                     T5 M-02 引用校验实现 ──► T6 人员页面 ──► T7 验证与回写
```

**为什么不能先做登录**：登录页的成员下拉依赖 `person/list`（免鉴权），而人员写接口又依赖登录态与角色判定——两者互为前置。**解法：先把 `person/list` 做成无写能力的只读接口**（白名单，靠种子数据支撑），再做登录，最后补写路径。若顺序颠倒，登录页将无数据可渲染，联调被卡。

**为什么 M-02 的引用校验先于人员页面**：删除按钮的 1006 分支需要有真实任务关联才能验收；先落 5 行的 `TaskPersonReferenceChecker`，人员页面的删除流程才能端到端跑通。

## 三、任务清单

| # | 任务 | 主要产出 | 依赖 | 完成定义（DoD） |
|---|---|---|---|---|
| T0 | 公共支撑就位 | `Result`、`BizException`、错误码字典（1001/1003/1004/1005/1006/1009）、雪花 ID、分页 VO | — | 错误码与 01 §7.3 一致；分页上限 100 生效 |
| T1 | 建表与种子 | `database/migrations/20261203100000_create_team_person.sql`（up/down）；`database/seeds/` 10 人 | T0 | up 可执行、down 可回滚；种子满足 M-01 §3.4；`uk_person_name` 与 `idx_status_type` 存在 |
| T2 | 人员只读接口 | `PersonQueryService`、`PersonController#list`、`PersonVO`、枚举 | T1 | 未带 token 调 `list` 返回 200；分页/筛选/排序白名单生效；空结果 `[]` |
| T3 | 登录与角色判定 | `RoleEnum`、`JwtTokenProvider`、`AuthService`、`AuthInterceptor`、`RoleInterceptor`、`AuthContext`、`AuthProperties` | T0、T2（下拉数据） | 三角色可登录；令牌不含时间类 claim；1009/1003 正确；密钥缺失启动失败；`AuthContext` 在 `afterCompletion` 清理 |
| T4 | 人员写接口 | `create`/`update`/`delete`、`PersonWriteService`、DTO 校验、审计字段、日志 | T3 | R1–R9 全部有分支；重复新增 1004；删除幂等；统计随写操作变化 |
| T5 | 引用校验端口 | M-01 `PersonReferenceChecker`；M-02 `TaskPersonReferenceChecker`（`selectOne ... LIMIT 1`） | T4 | 有任务时删除返回 1006；无任务时物理删除；M-01 源码不含 `team_task_member` |
| T6 | 人员页面 + 登录页 | `authApi.js`、`personApi.js`、`Login.vue`、`PersonList.vue`、`PersonFormDialog.vue`、`store/modules/user.js`、`permission.js`、路由 | T3、T5 | 表单校验不发无效请求；按钮按角色隐藏；1006 弹「置为离场」；统计条取自接口；每条调用判 `code` |
| T7 | 验证与回写 | 单测（写/查服务）、25 条人员用例 + 14 条登录用例执行记录、契约登记、追踪矩阵 | T6 | P0 全绿；`stats` 与 SQL 手算一致；`docs/test/` 用例落盘；`api-contract.md` 登记接口现状 |

## 四、文件清单（预期）

```text
backend/src/main/java/**/common/           Result、BizException、ErrorCode、PageVO、SnowflakeId
backend/src/main/java/**/auth/             AuthController、AuthService、JwtTokenProvider、AuthInterceptor、
                                           RoleInterceptor、AuthContext、AuthUser、RoleEnum、@RequireRole、
                                           TeamAuthProperties、WebMvcConfig
backend/src/main/java/**/person/           PersonController、PersonWriteService(+Impl)、PersonQueryService(+Impl)、
                                           PersonMapper、PersonEntity、PersonConverter、DTO/VO、枚举、
                                           PersonReferenceChecker
backend/src/main/resources/                application.yml（TEAM_JWT_SECRET 占位；无有效期配置）
database/migrations/20261203100000_create_team_person.sql
database/seeds/*team_person*.sql
frontend/team-capacity/src/api/authApi.js、personApi.js
frontend/team-capacity/src/views/login/Login.vue
frontend/team-capacity/src/views/person/PersonList.vue、PersonFormDialog.vue
frontend/team-capacity/src/store/modules/user.js
frontend/team-capacity/src/permission.js、src/router/index.js、src/plugins/axios.js
docs/test/M-01-人员档案-测试用例.md、docs/test/M-05-身份与权限-测试用例.md
```

## 五、验证命令（实现阶段执行）

```bash
# 后端
cd backend && mvn -o clean test          # 单测：写服务 R1–R9、查询统计、JWT
# 前端
cd frontend/team-capacity && npm run build
# 冒烟（后端启动后）
curl -X POST http://localhost:8080/udp-aplt/team/person/list -H "Content-Type: application/json" -d '{"pageNo":1,"pageSize":10}'
```

## 六、风险与前置确认

| 项 | 说明 | 处置 |
|---|---|---|
| A-01 姓名全局唯一 | **已确认**：暂不考虑同名成员场景 | 按现方案执行；出现同名时改组合唯一键，接口与页面不变 |
| Q-010 无口令登录 | **已确认**：不设任何访问限制，登录越简单越好 | 不加白名单/频次限制，不设上线前置；令牌无有效期 |
| 端口 Bean 必需 | `PersonReferenceChecker` 缺失将导致启动失败 | M-01/M-02 同批合并交付；单独联调时用测试桩 |
| 前端工程路径 | 既有工程为 `frontend/team-capacity/`，本计划按此路径 | 若目录调整，仅改路径不改结构 |

## 七、执行记录（2026-12-03）

| 任务 | 状态 | 产出 / 偏差 |
|---|---|---|
| T0 骨架与公共层 | ✅ | `Result`/`PageResult`/`ErrorCode`/`BizException`/全局异常/雪花 ID/MP 分页/Druid 手工装配 |
| T1 只读 `person/list` | ✅ | `PersonQueryService.list` + 分页与排序白名单护栏 |
| T2 登录链路 | ✅ | `JwtTokenProvider`（无 exp/iat）、双拦截器 10/20、`@RequireRole`、启动期密钥校验 |
| T3 人员写路径 | ✅ | `PersonWriteService`（唯一性、默认值、审计、幂等删除）+ 5 接口 Controller |
| T4 统计与批量口径 | ✅ | `stats`（内存计数、单点口径）、`mapByIds`（500/批） |
| T5 引用校验端口 | ⚠️ 部分 | 端口 `PersonReferenceChecker` 已建；M-02 实现未落地，暂用 `NoopPersonReferenceChecker` 占位（见 M-01 §L-04） |
| T6 页面与接口层 | ✅（未运行） | 登录页 / 人员页 / 表单弹窗 / axios 拦截器 / 路由守卫 / mock 适配器全部产出；按人工决策沿用 Webpack 3，本机 Node 22 无法启动，仅做静态校验 |
| T7 验证与回写 | ✅ | 40 个单测全绿；两份用例落盘（自动化/接口/页面三档状态）；`api-contract.md` 补 3.0–3.6 |

### 与计划的偏差

1. **M-02 引用校验未实现**：为避免抢先定义 `team_task_member` 结构，改用占位实现 + 启动 WARN + 「共存即启动失败」的显式销账机制，并在 M-01 设计文档登记为 L-04。
2. ~~**前端无法运行验证**~~ → **已推翻（2026-12-04）**：Webpack 3 在 Node 22 上加 `NODE_OPTIONS=--openssl-legacy-provider` 可正常运行，已实测生产构建成功（29.8s，`dist/` 产物完整）与 dev server 返回 200。新增 `dev:modern` / `build:modern` 脚本承载该 flag；同时把 `vue`/`element-ui` 由 `^` 改为 `~`，回到 ADR-004 要求的 Vue 2.5.22 + element-ui 2.4.11。
3. **验证命令修正**：后端须 `JAVA_HOME` 指 JDK 8、解除全局 `JAVA_TOOL_OPTIONS`，并设 `MAVEN_OPTS=-Xmx512m -XX:TieredStopAtLevel=1`，否则 Maven 自身会因 C2 native 内存分配失败而崩溃。
