# 架构决策记录（ADR）

> 记录「为什么这么设计」，防止 AI 或团队成员后续给出相反方案。
> 格式：上下文 → 决策 → 理由 → 来源 → 影响。状态：已采纳 / 待确认 / 已废弃。

---

## ADR-001：统一响应信封与成功码 200

- **日期**：`待填写`
- **状态**：已采纳
- **来源**：`.ai/specs/frontend.md` §6（ADR-0003）、`.ai/specs/backend.md` §0.3

**上下文**
前后端需要一致的接口响应结构，避免各接口自行定义字段。

**决策**
所有接口统一返回 `{ "code": 200, "msg": "操作成功！", "data": {} }`，**成功码为 200**；非 200 一律视为失败，前端展示 `msg`。

**理由**
原 ADR-0003 已确立信封结构；前端规范明确成功码 200 并列出关键错误码（1009/1014/1001/5001）。初版骨架曾假设成功码为 0，已按实际规范修正。

**影响**
后端异常统一由 `@RestControllerAdvice` 转为错误码；前端每个调用处必须显式判断 `code === 200`，不判 code 直接使用 data 属红线。

---

## ADR-002：数据库只做持久化，禁止 JOIN 与数据库端计算

- **日期**：`待填写`
- **状态**：已采纳
- **来源**：`.ai/specs/database.md`「数据库定位」、`Java编码规范` §0.1

**上下文**
TDSQL 面向 OLTP 高并发场景，数据库 CPU/IO 是瓶颈。

**决策**
数据库仅做 ACID 关系数据持久化与增删改查。**禁止 JOIN / 连表查询、禁止数据库端函数运算（md5/sha 等）、禁止外键、禁止存储过程/函数/触发器/视图/游标/事件**；关联数据通过宽表设计或应用层组装解决。

**理由**
JOIN 与数据库端运算会使列索引失效、增加 CPU/IO；外键影响插入速度，不适合分布式高并发；数据库特性会耦合业务逻辑、难以监控优化。

**影响**
建模阶段必须按接口查询需求提前设计宽表；AI 生成任何 SQL 前须先自查 `.ai/specs/database.md` 末尾的 AI 自查清单。

---

## ADR-003：核心业务表主键禁用自增

- **日期**：`待填写`
- **状态**：已采纳
- **来源**：`.ai/specs/database.md`「主键设计规范」

**上下文**
自增主键在分布式、分库分表、高并发场景存在写入热点、迁移冲突等问题。

**决策**
所有表必须有主键且唯一不变；**核心业务表与高并发表禁止使用自增列**，推荐使用雪花算法或中台序号发生器由应用侧生成。

**理由**
自增列无业务含义、依赖数据库环境、各节点独立生成易重复、高并发下产生锁竞争瓶颈。

**影响**
后端 ID 生成策略需统一封装；初版骨架中「推荐自增 BIGINT」的表述已废弃。

---

## ADR-004：前端技术栈锁定与 UI 库唯一

- **日期**：`待填写`
- **状态**：已采纳
- **来源**：`.ai/specs/frontend.md` §1、§4.1

**上下文**
工程存在 Vue/Webpack 版本较老、三套 UI 库并存的历史现状。

**决策**
前端锁定 **Vue 2.5.x + vue-router 3.x(history) + Vuex 3.x + element-ui 2.4.x + Webpack 3.x + JavaScript(ES6+)**，不做移动端适配、不引入 i18n、不使用 TypeScript。**全站唯一 UI 库为 element-ui**。

**理由**
与既有工程保持一致；三套 UI 库混用是已核实的反模式；升级属跨团队决策，不得在业务迭代中擅自进行。

**影响**
新代码只认 `el-*` 组件；禁止引入第二套 UI 库；升级前必须走 ADR。

---

## ADR-005：请求方法与接口路径统一

- **日期**：`待填写`
- **状态**：已采纳（GET 例外待确认，见 Q-001）
- **来源**：`.ai/specs/backend.md` §0.2、`.ai/specs/frontend.md` §5.2

**上下文**
存量存在 URL 拼查询串、路径缺前缀、带空格等缺陷。

**决策**
接口统一使用 **POST + JSON body**，参数不拼查询串；路径格式 `/udp-aplt/{域}/{方法}`，禁止前导/尾随空格；请求头由前端 axios 拦截器统一注入，业务代码不手写。

**理由**
参数走 body 避免路径污染；拦截器统一注入保证全局字段一致性。

**影响**
文件上传由拦截器自动切 `multipart/form-data`；新增全局请求字段改拦截器而非各接口。

---

## ADR-006：字段类型选型（时间/枚举/大字段）

- **日期**：`待填写`
- **状态**：已采纳
- **来源**：`.ai/specs/database.md`「字段设计规范」

**上下文**
TIMESTAMP 受时区影响且 2038 年溢出；enum/set 变更属 DDL 会锁表；大字段拖慢查询。

**决策**
时间统一用 `DATETIME`（**禁 TIMESTAMP**）；状态/枚举用 `TINYINT`/`SMALLINT`（**禁 enum/set/bit**）；避免 MEDIUMBLOB/LONGBLOB/MEDIUMTEXT/LONGTEXT，大字段垂直分表；字符集 `utf8mb4` / `utf8mb4_bin`，显式 `ENGINE=InnoDB`。

**理由**
见各条目规范说明。

**影响**
初版骨架中「DATETIME 或 TIMESTAMP」的宽松表述已废弃。

---

## ADR-007：前端 mock/api 双模式与接口全 POST 落地

- **日期**：2026-12-02
- **状态**：**已被 ADR-010 取代（2026-12-07）**；其中「接口全 POST」部分继续有效
- **来源**：本次全栈实现，依据 `.ai/specs/backend.md` §0.2 与 `.ai/specs/api-contract.md`

**上下文**
前端原工程内置 mock adapter，登录页还使用 GET 读取配置与人员；后端规范仅允许 POST，本地演示又需要无后端可运行。

**决策**
- 前端通过 `API_MODE` 切换：默认 `mock` 使用本地 adapter，`API_MODE=api` 走真实后端并由 devServer 代理 `/udp-aplt/**`。
- 所有接口（含配置读取）统一改为 POST + JSON body；请求头由 axios 拦截器统一注入，POST body 自动补 `projectId`。
- 后端为所有非白名单接口校验 JWT；成员仅能更新自己名下任务，管理者拥有完整权限。

**理由**
在不破坏本地演示能力的前提下满足后端 POST-only 红线，同时把权限判定收敛到服务端，避免仅依赖前端隐藏按钮。

**影响**
前端 `configApi.getConfig` 由 GET 改为 POST；后端 `person/list` 保留为登录页人员下拉白名单接口，其余接口均需有效 token。Q-001 仍待人工确认，若评审允许保留历史 GET，需同步更新本 ADR 与契约。

**废止说明（2026-12-07）**
mock 分支未能覆盖任务模块，`/udp-aplt/team/task/*` 落到兜底分支返回 `1005 接口不存在`，双模式带来「两套数据源、两套行为」的漂移风险，已由 ADR-010 取消。

---

## ADR-008：登录采用「角色选择 + 前端校验」的极简无状态模式

- **日期**：2026-12-03
- **状态**：已采纳（最终口径，2026-12-03 评审确认）
- **来源**：`docs/design/M-05-身份与权限-设计方案.md` §1.3、§2.4、§8

**上下文**
PRD 只定义三类角色与权限矩阵，未定义用户实体、账号与口令。团队 50 人内部使用，登录的真实诉求是「区分角色与成员身份」，而非「防止未授权访问」。

**决策**
- **不建用户表、不做口令校验、不做登录失败锁定/找回密码**；身份由 `role + personId` 组合表达。
- 表单必填、长度、角色-人员配对、下拉选项有效性**全部前移前端**（`el-form` rules）。
- 服务端只保留两条契约级校验：角色枚举合法、`role=member` 时 `personId` 非空；**不校验 personId 是否存在**（避免平台域依赖业务域）。
- **不设任何访问限制**：不限内网/外网、不做 IP 白名单、不做设备或频次限制。
- 令牌为无状态 JWT（HS256），claims 仅 `{userId, role, personId}`，**不设有效期**（不下发 `iat`/`exp`）；密钥取环境变量 `TEAM_JWT_SECRET`，为空或长度 <32 则启动失败。
- 鉴权只认令牌 claims，不信任前端注入的 `role`/`userId` 头；角色判定用 `@RequireRole` 拦截器；**数据范围仍由各业务写服务判**（红线不变）。
- 无服务端登出与令牌吊销，前端清空本地登录态即可。

**理由**
无口令体系下再加密钥管理、重置、审计表，成本与风险不成比例；PRD 无用户管理需求。把「表单是否填全」交给前端，可让后端只剩身份与角色两件事。令牌过期同样不带来实际防护——重新选择身份即可再取令牌，因此过期、续期、`expire-hours` 配置一并去掉，减少一条分支与一项配置。

**影响**
- 任何能访问服务的人均可选择「管理者」进入并获得全部写权限；**这是显式接受的代价**，不设上线前置条件、不阻塞交付（见 M-05 §8 L-01）。
- 登录页依赖免鉴权的 `person/list`；在岗人员 >100 时下拉不全（M-05 L-02）。
- 令牌不含姓名，登录页展示的姓名来自人员下拉选项，不由后端反查。
- 业务模块不得因「登录简化」而放松服务端角色与数据范围判定。
- 如后续需要管控，走新 ADR 增量接入认证或网关白名单，只换拦截器实现，不改本模块契约。

---

## ADR-009：人员删除前置校验采用依赖倒置端口，不跨模块读表

- **日期**：2026-12-03
- **状态**：已采纳
- **来源**：`docs/design/M-01-人员档案-设计方案.md` §5.2

**上下文**
PM-01 要求「有历史任务关联时置离场而非物理删除」，判定依据在 `team_task_member`（归 M-02）。若 M-01 直接查该表，则同时出现「跨模块直读」与「M-01↔M-02 双向依赖」，违反 01 §2.2。

**决策**
- 在 M-01 定义端口 `PersonReferenceChecker#hasTaskReference(personId)`，由 M-02 提供唯一实现（单表 `LIMIT 1` 查询）。
- 编译期依赖保持 M-02 → M-01；运行期由 Spring 注入反向调用；M-01 源码不出现 `team_task_member`。
- 该 Bean 为**必需依赖**，缺失则启动失败（宁可起不来，不可静默放行导致孤儿关系）。单独联调 M-01 时用测试作用域桩。

**理由**
端口仅 1 个方法，成本极低，却能同时满足「一个模块一个写方」「依赖单向」「删除策略单点」三条结构判据；相比在 M-01 复制一份关系表查询，避免了口径与权限的双份实现。

**影响**
M-01 与 M-02 必须同批交付（M1 内已满足）；若端口方法增长到 3 个以上，改为由 M-02 暴露统一 `TaskQueryService`，并更新本 ADR。

---

## ADR-010：前端取消 mock 双模式，统一接真实后端

- **日期**：2026-12-07
- **状态**：已采纳
- **取代**：ADR-007 中的「`API_MODE` 双模式」部分（接口全 POST 部分继续有效）

**上下文**
按 ADR-007 保留的 mock 适配器只实现了 `auth/login` 与 `person/*` 六个接口，任务模块的 7 个接口全部落到兜底分支，返回 `{ code: 1005, msg: '接口不存在：...' }`。表现为：mock 模式下人员管理正常，点开任务管理即报「接口不存在」。后端 `TaskController` 实际已实现全部接口，数据库亦有种子数据。

**决策**
- 删除 `src/mock/` 与 axios 的 adapter 挂载，前端任何环境都只请求真实后端。
- 移除 `API_MODE` 环境变量（`config/dev.env.js`、`config/prod.env.js`）；`/udp-aplt/**` 一律由 devServer 代理到 `http://localhost:8081`。
- 精简 npm 脚本：去掉 `dev:api`/`dev:api:modern`；`dev`/`build` 默认带 `--openssl-legacy-provider`（Node ≥17 跑 webpack 3 必需），老 Node 用 `dev:legacy`/`build:legacy`。

**理由**
1. 双模式意味着两套数据源、两套行为，任何一边漏实现就是一次「接口不存在」，且只有点到那个页面才暴露。
2. mock 无法覆盖服务端状态机（8 态 9 事件、`version` 乐观锁、引用校验），用它演示等于演示一个不存在的系统。
3. 后端与数据库本地均已就绪，mock 的「无后端可演示」价值已不成立。

**影响**
- 本地开发必须先起后端（8081）再起前端；后端启动必须提供 ≥32 位 `TEAM_JWT_SECRET`，否则启动失败（`team.auth.secret` 强校验）。
- 切换后浏览器里残留的 mock 假令牌会被后端判为无效，返回 1009 并自动踢回登录页，重新登录一次即可。
- 原 `src/mock/index.js` 已备份到 `.workbuddy/backup/20261207-src-mock-index.js.bak`（项目无版本控制，防止误删不可恢复）。

**代价**
失去「无数据库、无后端」的纯前端演示能力；若后续确需离线演示，应改为在测试环境用独立数据库 + 后端，而不是恢复前端 mock。

---

## ADR-011：产能实时计算、不建表、不缓存，区间归属按自然日比例拆分

- **日期**：2026-12-07
- **状态**：已采纳（口径细节 Q-012 仍待人工确认，本 ADR 只锁定「不建表 + 单点实现」的形态）
- **来源**：`.ai/requirements/prd.md` §10「产能为推导数据，不单独建表存储」、`01-功能域与模块整体设计.md` §5 D-01/D-02、`M-03-产能核算-设计方案.md` §3.1/§5.2

**上下文**
产能要回答「区间内排进去的活 vs 能干出来的活」。最直觉的做法是建日/月汇总表，查询快；但汇总表一旦落库，就必须回答「什么时候刷新、日历改了怎么重算、两个人同时改任务会不会写串」——这些问题的答案都会变成新的失败模式。

**决策**
1. 产能**零表**：`capacity` 包内不得出现任何表名，取数一律经 M-01/M-02/M-04 的查询服务。
2. 算法是**纯函数** `CapacityCalculator`（无 IO、无 Spring 注入），公式、舍入、定级只有这一处实现。
3. **不缓存**配置与核算结果；配置变更立即生效。
4. 单任务区间归属按**计划区间自然日比例**拆分（`workload × overlap ÷ planDays`），每个任务先 `HALF_UP` 到 1 位再求和。

**理由**
- 建表等于把推导结果变成第二真相：口径漂移不会报错，只能靠人对账发现（这类错最贵）。
- 50 人 / 数百任务规模下，单次核算 = 3~5 次单表查询 + ≤1000 次内存运算，实测毫秒级，实时算的成本远低于维护汇总表的一致性成本。
- 纯函数可被单测直接锁死样例数字（132.0 / 150.3 / 18.3 / 13.9），任何人想「顺手改一下」都要先过测试。

**影响**
- 任务量突破 5000 行时，评估加汇总表并保留实时口径做校验（走新 ADR），不是直接改实现。
- `planDays` 必须取任务**完整的**计划天数，不能取「与区间的重叠天数」；否则同一任务在不同区间算出不同系数，跨月任务各段之和 ≠ 工作量（`M-03` §2.4 AC-7）。
- 前端不得重算五个值中的任何一个（含百分比与颜色映射）。

---

## ADR-012：日历只存例外日，判日单点在后端，接口整月铺平返回

- **日期**：2026-12-07
- **状态**：已采纳
- **来源**：`M-04-配置与日历-设计方案.md` §2.3/§4.4/§5.4、`01-功能域与模块整体设计.md` §4.4

**上下文**
工作日数直接乘进理论产能，因此「哪天算工作日」必须只有一个判定处。「默认周一至周五上班」+「节假日/调休例外」两层规则，很容易在 Java、前端、SQL 三处各写一遍。

**决策**
1. `team_calendar_day` **只存例外日**（`day_type` 1 上班 / 2 休息），不存全年 365 行。
2. 判日唯一实现在 M-04 的 `WorkdayResolver`（纯函数，例外优先于默认规则）；M-03 只调 `countWorkdays(S,E)`，**不自行判日**。
3. `config/calendarList` **返回整月每一天的判定结果**（含 `isWorkday`、`dayType`、`dayOfWeek`、`isException`），不只返回例外行。
4. 例外「回到默认」= 删除该行（`dayType=0`），不存 `day_type=0`。

**理由**
- 只返回例外行会把「周几算上班」的判定推回浏览器，前端要再用 `Date` 写一遍默认规则；改默认规则时漏改前端，就会「日历显示 22 个工作日、产能按 21 算」——这类不一致用户只能靠怀疑发现。
- 31 行响应约 2KB，一次往返解决，代价远小于口径分裂。
- 不存全年行：维护成本从「填 365 行」降到「填 <=30 个例外」，且默认规则变化时自动生效。
- 不存 `day_type=0`：例外表里一堆 0 是噪音，判日还多一层分支；删行语义更干净。

**影响**
- 日历变更**即时生效**（无缓存），核算结果在下次请求就变。
- 前端日历格只提交「变更格」，未提交的日期不动（契约语义约束，避免整月覆盖误删例外）。
- 若将来要接节假日库，替换 `WorkdayResolver` 的数据来源即可，接口不变。

**落地补充（2026-12-07，M-04 编码时定）**

1. `calendarList` / `calendarSave` 的每日响应**增 `defaultWorkday`**：合并后的 `isWorkday` 无法支撑「回到默认」的待保存态上色，若不加此字段，前端只能自己用 `dayOfWeek` 推「周一至周五算上班」——正是本 ADR 要禁的口径复制。默认规则仍由 `WorkdayResolver.defaultWorkday()` 单点发布。
2. 种子日历日期由 `04-06 上班 / 04-07 休息` 改为 `04-06 休息 / 04-11 上班`：原选两日都是周一/周二（默认工作日），「周一标调休上班」零效果，演示不出声明的 ±1。
3. AC-6 的「22 = 21 + 1」是**接续 AC-5 状态**的累积值；孤立执行只剩 +1（=23）。用例必须写明这是累积场景，否则会被当成单条用例的期望值而误判失败。

---

## ADR-013：产能两条百分比不可互换，判定与展示用同一个数

- **日期**：2026-12-08
- **状态**：已采纳（M-03 落地时把两处边界争议一并定案）
- **来源**：`M-03-产能核算-设计方案.md` §2.3 R-09/R-14、§7.2 C-12/C-19b、`prd.md` §8.2 CM-02/CM-03

**上下文**
产能要对两类对象说「超出多少」：团队（已排期 vs 理论产能）和人（负载 vs 个人产能）。两者分母相同、含义不同，且阈值判定存在两个边界：

1. 阈值用**全精度**还是**展示值**？`gapRatio` 真值 10.04% 会显示 `10.0%`。
2. 个人占比恰为 `100.0%`（负载 = 产能、缺口 = 0）算「正常」还是「提醒」？原方案 C-19b 写「提醒」，而 R-14 写「≤100.0 → 正常」，自相矛盾。

**决策**
1. **团队用缺口率 `gapRatio`**（`gap ÷ capacity × 100`，13.9% = 超了 13.9%）；**个人用占比 `loadRatio`**（`workload ÷ capacity × 100`，265.2% = 一个人干了 2.65 个人的活）。字段名**刻意不同**，禁止互相套用。
2. **判定与展示用同一个数**（已舍入的 1 位百分数）：`>10.0` → 3、`>0` → 2、`≤0` → 1；个人等价为 `>110.0` → 3、`>100.0` → 2、`≤100.0` → 1。
3. **`100.0%` 判「正常」**：负载恰等于产能时 `gap = 0`，不属于超载；与团队侧「缺口率 0 → 正常」同构。C-19b 原文按 R-14 修订。
4. **`capacity = 0` 时百分比为 `null` 而非 `0`**：前端显示「—」并说明原因，绝不显示 `0%`（那会被读成「没有缺口」）。

**理由**
- 若用全精度判定，管理者会看到「10.0% 却标红」，第一反应是系统算错——为 0.04% 牺牲可解释性不划算；反过来漏掉的只是一次「早提醒」，不是错算人天。
- 若个人也叫 `ratio` 且仍是缺口率，会出现「89.4% 却标红」（89.4% 是缺口率、对应占比 189.4%）。这个坑是画 UI 稿时发现的，已回改契约。
- `capacity = 0` 且有活必须红、无活必须绿（`M-03` §5.2 `levelOf`）；个人侧同理，且为此给 `personLevelOf` 补了 `gap` 参数——否则 `W=0` 时个人判绿、团队判红，同一个事实两个结论。

**影响**
- 两个页面各自只展示自己的百分比，团队页不展示个人占比、个人页不反推缺口率。
- 阈值只在 `CapacityCalculator` 常量里定义，前端只按 `alertLevel` 取 `ALERT_LEVEL_MAP` 的颜色与文案，**页面内禁止写 `if (ratio > 10)`**。
- 新增任何百分比口径时，必须先回答「分母是什么」，并确认与这两个字段的关系。

---

## 待确认问题（Open Questions）
> **编号唯一性（2026-12-07 归位）**：Q-008 / Q-009 原各被两组问题占用。现约定 **Q-008 = 主色口径**（已确认）、**Q-009 = 设计规范代码形态**（待确认）；原占用同号的工作量口径两项改为 **Q-012（区间归属）/ Q-013（人员负载分摊）**。Q-010 / Q-011 由登录身份、姓名唯一占用，未变动。引用 Q-008 / Q-009 的历史文档（`changelog.md`、`.workbuddy/memory/`）为当时记录，不回改。

| 编号 | 问题 | 提出方 | 日期 | 状态 |
|---|---|---|---|---|
| Q-001 | 后端规范 §0.2 要求「只用 POST」，前端规范 §5.2 允许「少数场景 GET」并给出 `getDppRole` 示例。二者冲突：GET 是全禁还是仅限历史接口保留？ | AI 整合规范时发现 | `待填写` | 待确认 |
| Q-002 | 前端规范 V1.0 状态为「待评审」，是否已生效并作为硬约束执行？ | AI | `待填写` | 待确认 |
| Q-003 | Java 精简规范附录 C：被降级的【推荐】条目（方法行数上限、集合初始容量、构造器注入）是否需要回升为强制？ | 规范原文 | `待填写` | 待确认 |
| Q-004 | 日志留存天数、Appender 策略等运维项是否需要单独在部署规范中规定？ | 规范原文 | `待填写` | 待确认 |
| Q-005 | 数据库审计字段（`created_at`/`updated_at`/`created_by`/`updated_by`/`is_deleted`）是否强制每张表都加？原数据库规范未明确，初版骨架曾列为强制，已暂按「非强制」处理。 | AI | `待填写` | 待确认 |
| Q-006 | 查询返回 1000 行上限与分页大小上限如何取值？规范只限定单次结果集，未明确默认 pageSize。 | AI | `待填写` | 待确认 |
| Q-007 | Java 规范 §6.2 第 2 条要求本地化提示不得硬编码并使用 `ResourceBundle`；项目总览与 AGENTS 明确「不做国际化、中文文案硬编码」。是否对该项目豁免，还是补充 `ResourceBundle` 兜底资源文件？ | 后端合规审查 | 2026-12-02 | 待确认 |
| Q-008 | `ui.md` 内部主色不一致：§2 主色体系为 `#D21F3E / #B01A34 / #8E152A`（与 §15.1 CSS 变量一致），而 §15.2 Tailwind 配置、§16 验收清单、§17 假设均使用 `#A7000E / #C8102E / #8B000C` 另一套。两套的对比度结论也不同（5.24:1 vs 7.93:1）。以哪套为准？未定前不改代码、不填验收单。 | 设计规范纳入时发现 | 2026-12-04 | **已确认（2026-12-07）**：以 §2 的 `#D21F3E / #B01A34 / #8E152A` 为唯一主色，`ui.md` 升 v1.1 修正 §15.2 色阶、§16 验收项、§17 假设与问题陈述；`#C8102E` 仅作为 PANTONE 186 C 的屏幕参考值保留在「参考标准」中。前端 `tokens.css` 与三份 UI 稿 `:root` 本已按此值，**无需改码** |
| Q-009 | `ui.md` §15 的代码示例为 React + TypeScript + Tailwind（Button 组件、Tailwind 配置、CSS Grid 骨架），与项目锁定的 Vue 2.5 + element-ui + 无 TS 冲突。是否确认：**只取 token 与结构，不采用其代码形态**，落地映射为 CSS 变量 + element-ui 主题覆盖？ | 设计规范纳入时发现 | 2026-12-04 | 待确认 |
| Q-012 | 已排期工作量的区间归属：按计划区间自然日比例拆分，还是按里程碑所属月份整体归属？当前方案按比例拆分（单点 `CapacityCalculator.allocate()`，可切换）。 | 01-功能域与模块整体设计 §4.3（源自 PRD Q1） | 2026-12-03 | 待确认（M-03 已按「比例拆分」落地并有单测锁死；若要切换口径，只改 `allocate()` 一处）※原编号 Q-008，2026-12-07 改为 Q-012 |
| Q-013 | 人员负载的每人人天如何取得？任务工作量是任务级总量，当前方案按参与人均分、余数给负责人；替代方案是给 `team_task_member` 增加 `workload` 列（每人独立填报）。 | 01-功能域与模块整体设计 §4.3 | 2026-12-03 | 待确认（不阻塞建模，阻塞 CM-03 验收）※原编号 Q-009，2026-12-07 改为 Q-013 |
| Q-010 | 登录为角色选择式、无口令校验，成员身份由使用者自选（personId）。 | 01-功能域与模块整体设计 §4.5 L-01 | 2026-12-03 | **已确认（2026-12-03）**：不做任何访问限制（不限内网/外网、不加白名单），不接统一认证，登录越简单越好；按 ADR-008 执行，不再作为待确认项 |
| Q-011 | 人员姓名唯一范围：**全局唯一（含离场）** 还是仅对在岗唯一？当前取全局唯一，以保证离场人员的历史任务可追溯；若团队确有同名成员，需改为「姓名 + 类型」或增加工号列。 | M-01-人员档案-设计方案 §2.3 R1、D-M01-04 | 2026-12-03 | **已确认（2026-12-03）**：姓名全局唯一（含离场）按现方案执行，暂不考虑同名成员场景；如未来出现同名，再改组合唯一键（接口不变） |
| Q-M03-01 | 预警阈值（>10%）的判定用**全精度**还是**展示值（1 位小数百分数）**？现取展示值：宁可漏 0.04% 的提醒，也不让管理者看到「10.0% 却标红」。 | M-03-产能核算-设计方案 §2.3 R-09 | 2026-12-07 | **已落地按展示值实现（2026-12-08）**，见 ADR-013；单测 `shouldJudgeByRoundedValue` 锁死（真值 10.04% → 显示 10.0、判 level 2）。仍未获人工确认，若要改回全精度只动 `levelOf` 一行 |
| Q-M03-02 | `api-contract.md` 把 API-14（月度趋势）登记为「登录用户」，而 PRD §12 写「面向管理者」。现按 PRD 收紧为管理者并同步改契约，是否认可？ | M-03-产能核算-设计方案 §2.2/§4.5 | 2026-12-07 | **已确认（2026-12-07）**：以 PRD 为准，API-14 仅管理者可调；`api-contract.md` §2 权限列与说明已修订，`/capacity/trend` 路由 meta 一并收紧为 `[manager]` |
| Q-M03-03 | `capacity/summary` 是否随响应返回 `breakdown`（参与核算的任务明细，≤1000 行）？现取「返回」，理由是让管理者能核对「明细加总 = 汇总值」。 | M-03-产能核算-设计方案 §9.2 | 2026-12-07 | **已落地按「返回」实现（2026-12-08）**，契约 §3.13 已定稿；仍未获人工确认（改为懒加载也只是加一个接口） |
| Q-M04-01 | 配置字段 `online_excluded`（`1` = 已投产**移出**已排期）语义方向易混，是否改名为 `online_included`（`1` = 计入）？现保持原名，避免与 01 §6.2 已定义的字段名连锁改名。 | M-04-配置与日历-设计方案 §9.2 | 2026-12-07 | 待确认（不阻塞，改名涉及库表/契约/前端） |
| Q-M04-02 | 日历是否需要「复制上月」快捷操作？现不做（PRD 未要求）。 | M-04-配置与日历-设计方案 §9.2 | 2026-12-07 | 待确认（纯前端交互增量） |
| Q-M02-06 | P1 两视图的 4 处口径（多节点只出一条取最近、排除 60/80、`days` 0~30 缺省取配置并回显、交付桶固定补满 12 个月）是否认可？ | M-02-任务与参与人-设计方案 §10.3（D-06~D-09） | 2026-12-08 | **已按裁决落地（2026-12-08）**，单测 TC-TM-060~065e 锁死。四条只影响输出形状、不改表结构；若要翻案，改动集中在 `TaskQueryServiceImpl` 两个方法内 |
| Q-M02-07 | 「版本交付统计」接口编号由方案原定的 API-20 改为 **API-22**（API-20/21 已被 M-04 日历占用）。是否认可换号而非改 M-04？ | `api-contract.md` §2（v0.4 换号说明） | 2026-12-08 | **已按换号落地（2026-12-08）**：接口编号为全项目唯一标识，M-04 两条已在契约与前端引用，改动成本更高；若坚持保留 API-20，需同步改 M-04 契约与代码 |
| Q-M03-04 | 趋势页**默认期限取 6 个月**（PRD 与契约都未规定，页面只给 3 / 6 / 12 三档）。6 是折中：3 个月看不出季节性，12 个月在 1280px 下每柱仅约 40px，两个系列各 12px 已接近可读下限。 | M-03-产能核算-设计方案 v0.5 §6.4、UI 稿 v1.1 §4 | 2026-12-08 | **已按 6 落地**（`TrendPage.data.months = 6`）。若改为 12，只动一行默认值；若要开放自由输入（1~12），需同时解决横轴拥挤与「月末对齐」两件事，不建议 |
| Q-M03-05 | 趋势页**不做「点柱 ⇄ 跳产能总览该月」联动**（PRD 未要求）。柱子目前只有 `title` 提示，没有点击行为。 | 同上 | 2026-12-08 | 待确认（纯前端增量，约 10 行：`router.push({ path:'/capacity', query:{ start, end } })` + `CapacityRangeBar` 读 query 初始化。不加的理由是先给「看趋势」，跨页联动会让区间状态出现两个来源） |
| Q-M02-08 | `team_task` 按《任务详情.xls》29 列表头扩展（迁移 `20261217101500_add_task_detail_fields.sql`，已有 7 列 + 新增 22 列）：①「任务单状态」沿用现有 `status` TINYINT（10~80 状态机），未另加文本状态列；②「版本情况」列名取 `version_desc`（避免与乐观锁 `version` 冲突）；③「总工作量」沿用现有 `workload`，其余 6 个分项工作量新增独立列、均允许 NULL，暂不校验「总=分项之和」；④模板无计划起止日期，但 `plan_start_date`/`plan_end_date` 仍为 NOT NULL 且产能核算在用，是否改可空待定；⑤既有 `description`/`priority`/`owner_person_id`/`member_count` 等列本次保留不删；⑥新增列暂不建索引。 | backend/任务详情.xls | 2026-12-17 | **已按默认落地（2026-12-17）**：后端实体/Mapper/DTO/VO/导入导出/前端已全链路适配；④取「保持 NOT NULL」：导入时未提供计划起止日期（兼容列）则按「测试版本时间 ~ 投产时间」推导（单测 `U-11/U-12` 锁死）；①导入「任务单状态」留空按待开始、填中文名或码值可解析（`U-28`）；③⑧导入允许任务暂无参与人/负责人（迁移 `20261217110000_allow_task_owner_null.sql` 放开 `owner_person_id` 可空）；导入导出模板/导出/备份列数见 `api-contract.md` §3.18。若业务要求计划日期可空，需同步改产能核算并走 ADR |
| Q-M02-09 | 任务编号改为**手工录入 / 导入模板提供**（原 `TaskNoGenerator` 自动生成 `RW-yyyyMMdd-NNN` 已删除）：新建必填、≤24 字、创建后不可修改；**任务编号与任务名称均允许重复**（2026-12-17 追加：一个「任务」是大的版本/项目任务，其下按「需求项名称」拆多个小任务，多条记录可共用编号与名称）；导入不再按同名跳过、不再预查编号占用，文件内重复编号/名称合法。 | 用户 2026-12-17 需求调整（含后续纠正） | 2026-12-17 | **已落地（2026-12-17）**：迁移 `20261217120000_drop_task_no_name_unique.sql` 删除 `uk_task_no`/`uk_task_name` 并补普通索引 `idx_task_no`/`idx_task_name`；`TaskWriteServiceImpl` 删除 `ensureNameUnique/ensureTaskNoAvailable`，`deleteOne` 不再改名；`TaskRowMapper` 只校验编号/名称非空与长度；`ExchangeServiceImpl` 移除 `existingNames/existingTaskNos` 预查与 skipped（字段保留恒为 0）；前端表单/导入弹窗文案同步；`TaskQueryService.existingNames/existingTaskNos` 与 `TaskMapper.selectExistingTaskNosIncludingDeleted` 已删除 |
| Q-M02-10 | 人员/任务列表新增多选与批量删除、批量编辑：接口返回 `BatchResultVO` 允许部分成功（人员被引用者记 1006 失败、其余继续；任务不存在按幂等成功），单次 ≤200 条；任务批量编辑只开放 8 个字段（优先级/分类/类型/牵头部门/牵头产品/拟定批次/实施部门/实施团队），**不含状态与任务编号**；前端批量操作条按 ui.md §7.3（`primary-50` 底 + 已选 N 项 + 操作），>100 条删除需输入「删除」确认（§7.7）。 | 用户 2026-12-17 需求调整 | 2026-12-17 | **已落地（2026-12-17）**：API-27~30 已登记契约 §3.19；前端 `BatchEditDialog`（勾选字段才修改）+ `notifyBatchResult`（全成功 toast / 有失败弹窗列明细）；刷新后清选、整页删空回退一页、人员列表同步刷新统计卡 |
| Q-M02-11 | 新建/编辑任务表单补全 `team_task` 全部可录入字段（29 列 + 优先级/参与人/描述/计划起止日期）：基本信息 11 个文本列、任务单状态（新建可选、编辑只读由状态机流转）、优先级、计划区间、三个里程碑、总工作量与 10 个明细工作量、功能点数、参与人、描述；明细工作量/功能点数在表单与后端 `TaskWriteServiceImpl.validateDetailFields` 双向校验（非负、精度、上限），空值不落 0（null 表示未填写）。 | 用户 2026-12-17 需求调整 | 2026-12-17 | **已落地（2026-12-17）**：`TaskFormDialog.vue` 分区两栏布局（800px 弹窗、主体滚动、底部操作条固定）；后端 `validateDetailFields` + 单测；导入与手工录入数值口径一致；新建默认状态「待开始」、参与人仍至少 1 人（导入通道可无参与人） |
| Q-M06-01 | 01 §4.6 原把导入导出登记在 `task/` 域（`task/import`、`task/export`），M-06 方案改为 `exchange/taskImport`、`exchange/taskExport` | `M-06-数据交换-设计方案.md` v0.2 §4.1 | 2026-12-08 | **已确认按方案（2026-12-08）**：01 §4「域与模块一对一」是硬规则（`exchange`↔M-06），挂在 `task/` 下会出现「URL 指向 M-02、实现却在 M-06」，看日志找模块会找错；01 §4.6 已回填四条 `exchange/*` |
| Q-M06-02 | 01 §4.6 列 3 条接口，方案为 **4 条**（多 API-23 `exchange/taskTemplate` 模板下载） | 同上 §3.3、§4.2 | 2026-12-08 | **已确认按方案（2026-12-08）**：模板表头必须与解析器认的列名**逐字一致**；前端放静态 xlsx 会在改列名时各改一半，症状是「用户按模板填完却报缺列」，开发自测碰不到 |
| Q-M06-03 | Excel 库选型：初版方案曾拟 **POI 5.2.5 直用**，与项目依赖约定冲突 | 同上 §5.9、§5.5 | 2026-12-08 | **已确认：按 `.ai/specs/backend.md`「依赖红线」用 easyexcel 3.0.5（2026-12-08）**，POI 直用属「重复引入同类文件处理库」，该裁决废止。落地要点：不走 `@ExcelProperty` 注解模型（列名会落两处），读走 `Map<Integer,String>` + `invokeHeadMap` 自校验表头，写走动态表头 + `ExcelWriter` 分批；`TaskSheetParser` 需单独 catch `ExcelAnalysisException`。`deploy.md` 需补约 16~17 个传递 jar 的离线清单（实测 3.0.5 传递 poi 4.1.2 / ehcache 3.8.1 / cglib 3.3.0 / commons-csv 1.8，单工件无 core/support 子模块） |
| Q-M06-04 | 模板的参与人列**只支持姓名**（PRD 写「工号/姓名」，本项目 `team_person` 无工号列） | 同上 §3.3、§9.1 A-02 | 2026-12-08 | **已确认按方案（2026-12-08）**：依赖 Q-011「姓名全局唯一（含离场）」；若未来出现同名或需要工号，模板加列并保留姓名列兼容 |
| Q-M06-05 | 导入的任务状态**固定为 `10 待开始`**，模板不含状态列；不支持导入「已投产/已关闭」的存量任务 | 同上 §2.3 R-X10 | 2026-12-08 | **已确认按方案（2026-12-08）**：状态是过程产物，系统没有状态流水，导入「已投产」会伪造无法追溯的历史，且直接影响产能口径（投产是否移出已排期）。若业务确实要导历史完成态，需单开「数据迁移」通道并单独评估口径 |
| Q-M06-06 | 备份导出**不承诺可回灌**（不含主键/编号/创建时间/关系 ID，配置为单行覆盖语义，日历有日期唯一键） | 同上 §3.5、§8 L-02 | 2026-12-08 | **已确认按方案（2026-12-08）**：PRD §11 只要求「导出备份」；回灌不是导出的逆运算，等于再写一个导入器。UI 上已明写「只读快照，不能直接还原」 |
| Q-M06-07 | 上限取值：导入 **500 行 / 5MB**、导出 **10000 行**、行级错误最多列 **100 条** | 同上 §2.3 R-X05/R-X17、§5.4 | 2026-12-08 | **已确认按方案（2026-12-08）**：对应假设 A-01「≤50 人 / ≤1000 任务」；四个值都是常量，调整只改一处 |
| Q-M02-12 | 更正 Q-M02-08 ①：**「任务单状态」与「任务状态」不是同一概念**。任务单状态（如 归档）新建/导入时填写，独立存 `team_task.task_sheet_status` VARCHAR(32)；任务状态（待开始/开发中/…/投产完成）仍是 `team_task.status` TINYINT，用于列表/详情状态展示、筛选与产能口径。导入模板「任务单状态」列映射到 `task_sheet_status`；导出新增仅导出列「任务状态」展示流程状态。 | 用户 2026-12-17 纠正 | 2026-12-17 | **已落地（2026-12-17）**：迁移 `20261217130000_add_task_sheet_status.sql`（`task_sheet_status`，实体/DTO/VO/转换器/写入服务/导入行映射/模板说明/表单/详情全链路）；`ExchangeColumn.STATUS` 改为 `TASK_SHEET_STATUS` 并新增 `TASK_STATUS`（仅导出，导出 37 列）；导入不再解析流转状态（默认待开始）；前端表单「任务单状态」改为文本输入（选填，如 归档），详情基本信息展示；状态 50 文案改「投产完成」，列表/详情流转按钮已移除 |
| Q-M02-13 | 任务状态改为**按日期自动判定**（用户反馈：新建时选「待开始」但当天已是投产日，列表仍显示待开始）。方案见 `docs/design/M-02-任务状态自动判定-设计方案.md` v0.2 精简版：`10~50` 由 `prod→release→ft→planStart` 最高已达成里程碑推导（当天生效）；**写入后调用一次 `TaskStatusRefresher.refresh(ids)`**（新建/批量新建/导入/编辑共用），跨天每日 00:00 + 启动 `refreshAll()`；不改表结构、不新增日期校验、不动 `changeStatus` | 用户 2026-12-17 反馈及简化意见 | 2026-12-17 | **已落地（2026-12-17）**：`TaskStatusResolver`、`TaskStatusRefresher(Impl)`、`TaskStatusSyncJob`、`@EnableScheduling`；`TaskWriteServiceImpl` create/createBatch/update 落库后刷新、`buildEntity` 先落 10；`TaskCreateDTO.status` 已删；task 包 67 条单测全绿，冒烟：投产当天新建→50/今天投产、编辑交付日→40/今天交付、未来任务→10；启动刷新扫描 5 更新 5 自动纠正存量 |
| Q-M02-14 | D1：`60/70/80` 刷新时跳过、原样保留；写入的 `TaskCreateDTO.status` 移除，插入默认 10 后以刷新结果为准 | 同上 §7 | 2026-12-17 | **已落地（2026-12-17）**：`TaskStatusResolver.isManual` / `TaskStatusRefresherImpl` 跳过 60/70/80；单测 `TaskStatusRefresherImplTest` 锁死 `changeStatus` 接口保持原实现未改 |
| Q-M02-15 | D2：当天边界提示取「单个状态标签内替换文案 + 当天高亮样式」：文案 `statusHint || statusDesc`（当天显示 `今天投产` 等，其余显示原状态文案）；当天标签升级为 `.status-tag--today`（实心品牌主色胶囊 + `flag` 图标 + 白色加粗文字，无动效），`TaskVO` 新增只读 `statusHint`，同日多边界取最高阶段 | 同上 §7 + 用户 2026-12-17 反馈「临界点只需替换一下，不要两个标签并排」「临界点标签特殊化、更明显、美观」 | 2026-12-17 | **已落地（2026-12-17，按反馈修正）**：`TaskVO.statusHint` + `TaskConverter.toVO` 计算；`TaskList.vue` 状态列宽 120、当天单标签 `.status-tag--today`（`<app-icon name="flag">` + `statusHint`），非当天普通 tag；`TaskDetail.vue` 标题卡同样；`element-theme.css` 用主色/中性/圆角/阴影 token，红仅用于该单枚强调标签且无动效；UI 设计稿补 `.tag-today` 示例；单测覆盖提示优先级与人工状态返回 null |
| Q-M02-17 | 版本情况（`versionDesc`）改为必填，仅两个选项：**有版本 / 仅配合测试**（用户纠正原拟「进配合测试」）。新建/编辑表单必选下拉；后端 `TaskCreateDTO.@NotBlank` + `TaskWriteServiceImpl.validateFields` 校验缺失与选项合法性（`1001`）；导入模板该列改必填并由 `TaskRowMapper` 校验两选项；任务列表新增版本情况筛选（`task/list` 与导出共用 `TaskListQueryDTO.versionDesc`，非法值 `1001`）。既有 `version_desc` 为空的历史任务不回填 | 用户 2026-12-17 需求 | 2026-12-17 | **已落地（2026-12-17）**：`VersionDescEnum`；表单 `el-select` 必填（`VERSION_DESC_OPTIONS`）；`TaskList.vue` 筛选下拉；`TaskQueryServiceImpl.list` 增 `versionDesc` 等值筛选；`ExchangeColumn.VERSION_DESC` required=true、模板说明与导入弹窗文案、`TaskRowMapper.validateVersionDesc` 行级校验；单测 task+exchange 121 条全绿；接口冒烟：缺/错版本情况→1001，有版本/仅配合测试创建与筛选正确，数据已清理；api-contract v0.10、CHANGELOG 同步 |
| Q-M02-18 | 任务列表/详情/临界点展示调整：① 列表「计划区间」列改为展示「投产时间」(`prodDate`)；② 详情标题卡移除「优先级」标签；③ **临界点当天保持上一阶段，次日推进**（投产当天仍 `40 已交付正式版`，标签显示 `今天投产`，不提前归为 50）；④ 里程碑提醒页状态标签与任务列表一致（`MilestoneItemVO` 增 `statusHint`，临界点高亮胶囊替换文案） | 用户 2026-12-17 需求 | 2026-12-17 | **已落地（2026-12-17）**：`TaskStatusResolver.resolve` 改为严格 `today.isAfter(milestone)`，`hintOf` 仍按当天相等提示；`TaskStatusRefresherImpl.AUTO_STATUSES` 扩为 `10~50`（含 50，修正边界日旧数据）；`MilestoneItemVO.statusHint` + `TaskQueryServiceImpl.upcomingMilestones` 组装；`TaskList.vue` 投产时间列、`TaskDetail.vue` 去优先级 tag 与方法、`MilestonePage.vue` 状态列复用 `.status-tag--today`；单测更新并通过，冒烟：边界日任务 `40/已交付正式版/今天投产`、不命中 status=50、`test_task2` 启动刷新 50→40、里程碑返回 `statusHint=今天投产`；api-contract v0.11、设计方案 v0.3、CHANGELOG 同步；无 DDL |
| Q-M02-19 | 任务列表展示「需求项名称」列（任务名称之后）；新建/编辑任务与任务导入的总工作量校验改为**大于等于 0**（0 ~ 9999.9，仍为 0.5 步进，负数拒绝），明细工作量与功能点保持非负校验。调整工作量接口同口径；调整工作量弹窗原工作量为 0 时不再兜底成 1。 | 用户 2026-12-18 需求 | 2026-12-18 | **已落地（2026-12-18）**：`TaskList.vue` 新增 `reqItemName` 列（空显示「—」）；`TaskWriteServiceImpl.validateWorkload`、`TaskRowMapper.parseWorkload`、`ExchangeServiceImpl` 模板说明、`TaskWorkloadUpdateDTO.@DecimalMin(0)`、`TaskFormDialog`/`WorkloadDialog` `el-input-number :min="0"` 与文案同步；新增单测（总工作量 0 合法、负数 2001、明细 0 合法）并通过；接口冒烟：创建 workload=0 成功、-0.5 返回 2001，列表返回 `reqItemName`；UI 冒烟 PASS；api-contract、CHANGELOG、设计文档与 UI 稿同步 |
| Q-FE-01 | 前端控制台零报错约定：`index.html` 内置内联 SVG favicon（不新增静态文件），消除浏览器自动请求 `/favicon.ico` 的 404 红字；`tests/ui-smoke.js` 只忽略开发期 sockjs 噪音，不再忽略 favicon/资源 404；每次页面改动后以 `problems=[]` 为通过门槛 | 用户 2026-12-18 反馈「控制台有报错，并记录对应问题，谨防再次发生」 | 2026-12-18 | **已落地（2026-12-18）**：`frontend/team-capacity/index.html` 增加 `<link rel="icon" type="image/svg+xml" href="data:image/svg+xml,...">`；`tests/ui-smoke.js` 的 `IGNORED = ['sockjs']`；无头浏览器巡检 9 个页面 + 交互操作控制台 0 报错，ui-smoke `problems=[]`、`verdict=PASS` |
| Q-M02-20 | 任务列表任务名称展示不全：用户选方案 B —— 合并「任务名称」「需求项名称」为「任务 / 需求项」一列双行，第一行任务名称（链接，最多 2 行），第二行需求项名称（小字灰字，单行省略）；悬停整格 `el-tooltip` 浮层显示完整两段文字；压缩其余列宽使 1440 视口一屏无横向滚动 | 用户 2026-12-18「任务名称展示不完全，试一下 B」 | 2026-12-18 | **已落地（2026-12-18）**：`TaskList.vue` 删原两列合并为「任务 / 需求项」`min-width:248`（`.task-link-text` 2 行 `-webkit-line-clamp` + `.task-req` 单行省略），hover 不再放大字号（改颜色 + 下划线，避免行数抖动）；列宽 44/132/248/118/94/104/62/84/170，实测 1440 视口 `scrollWidth=clientWidth=1058` 无横向滚动、首屏 4 行任务名 1 行、行高 71、长需求项浮层完整换行，控制台 0 报错，`tests/ui-smoke.js` PASS；UI 设计稿 M-02、CHANGELOG 同步 |
| Q-M02-21 | 任务列表「任务 / 需求项」列视觉精修（在 Q-M02-20 方案 B 之上）：任务名称默认深灰加粗、hover 才主色；需求项加「需求项」小胶囊标签 + 单行省略；悬停浮层由 dark 改为 light 浅色卡片；操作列详情/编辑默认中性深灰，仅删除保留危险色 | 用户 2026-12-18「感觉不是很美观」后确认方案 1 | 2026-12-18 | **已落地（2026-12-18）**：`TaskList.vue` `.task-link-text` neutral-900/600、`.task-req-tag` 胶囊 + `.task-req-text` 省略、`el-tooltip effect="light"` 配合 `.task-name-tip` 白底细边框阴影（含箭头颜色覆盖）、`.op-btn` 中性深灰；实测 1440 无横向滚动（1058px）、首屏任务名两行 600 字重、浅色浮层白底 `neutral-200` 边框、控制台 0 报错、ui-smoke PASS |
| Q-M02-22 | 工作量口径统一为「开发工作量 = 功能工作量 + 非功能工作量 + 管控工作量」：任务列表展示与排序、产能总览已排期工作量/明细/人员负载/趋势全部改用开发工作量；总工作量 `workload` 字段保持原值仅供详情/编辑/导出 | 用户 2026-12-18 需求 | 2026-12-18 | **已落地（2026-12-18）**：`TaskConverter.sumDevWorkload` 求和（null 按 0，1 位小数）；`TaskVO.devWorkload` 输出；`TaskConverter.toSlice` 以开发工作量作为产能切片 workload；`listByPlanRange` 补查三列；任务列表排序 `workload` 改为 `COALESCE(func_workload,0)+COALESCE(non_func_workload,0)+COALESCE(control_workload,0)`；`TaskList.vue` 展示 `devWorkload`；新增 `TaskConverterTest`，相关单测 58 条通过；接口冒烟本月已排期 235.7（原 276.3）、下月 432.6（原 505.9），列表首行 279.0 人天；api-contract、UI 稿、CHANGELOG 同步 |
| Q-M03-23 | 产能归属口径由「按计划区间重叠天数摊分」改为「按**投产日期**整笔计入」：任务 `prodDate` 落在核算区间即全额计入（开发工作量），否则不计入；不跨月摊分 | 用户 2026-12-18 举例：10 月开始、1 月投产的任务，工作量记到 1 月 | 2026-12-18 | **已落地（2026-12-18）**：`TaskSliceVO` 新增 `prodDate`；`TaskQueryService.listByPlanRange` 更名 `listByProdDateRange` 并按 `prod_date` 过滤；`CapacityCalculator.allocate` 改为整笔归属；`CapacityTaskVO.overlapDays` 替换为 `prodDate`；`CapacityPage.vue` 明细列改「投产时间」并更新脚注；产能算法/服务测试按新口径更新并通过；接口实测本月 0.0、下月 665.0、下季度 676.0，趋势 2027-01 为 665.0。api-contract、M-03 设计文档同步 |
| Q-M02-23 | 导入任务无计划开始日期导致大量「待开始」且跳过开发中：取消导入回填 `计划开始=测试版本时间`，计划起止日期改为选填可空；缺计划开始日期时测试版本时间前按「开发中」判定（有计划开始日期/里程碑已过仍按原规则）；不新增特殊状态（曾拟「待补工作量」已按用户要求撤回） | 用户 2026-12-18「测试版本时间没到就标识开发中状态」「不要新增待补充工作量」 | 2026-12-18 | **已落地（2026-12-18）**：迁移 `20261218160000_allow_null_plan_dates.sql` + 数据清理 `team_task_20261218_clear_derived_plan_dates.sql`；`TaskRowMapper` 不再回填、`TaskStatusResolver` 缺计划开始按 ft 判定、`TaskCreateDTO` 计划日期选填、`TaskWriteServiceImpl` 空值安全校验；`CapacityCalculator.allocate` 计划区间缺失不再剔除；前端表单计划日期选填；单测更新（Resolver 9 / RowMapper 32 / CapacityCalculator 28 等）全通过；重启启动刷新后 16 条任务状态刷新为 6 开发中 + 10 功能测试中，接口/页面验证控制台 0 报错 |
| Q-M02-24 | 任务与需求项拆分（用户确认 5 项）：① 需求项保留全部工作量字段；② 任务总开发工作量 = 全部需求项开发工作量自动合计（只读）；③ 成员改工作量改为按需求项修改；④ 同任务编号重复导入时同名需求项报冲突（不同名则追加）；⑤ 导入需求项名称必填。建模选方案 A：新增 `team_task_item` 子表，`team_task` 一任务一行并保留工作量汇总列；列表按任务展示（不展示需求项），详情展示需求项清单与各自开发工作量；产能/里程碑/交付按任务汇总统计 | 用户 2026-12-21 需求与确认 | 2026-12-21 | **已落地（2026-12-21）**：迁移 `database/migrations/20261221150000_split_task_items.sql`（备份表 `team_task_bak_20261221`）；16 行归并为 12 任务 + 16 需求项，迁移前后工作量合计一致；新增 `TaskItemEntity/Mapper/DTO/VO`，改 `TaskWriteServiceImpl`（items 增删改、汇总、appendItems、updateWorkload 按需求项局部更新）、`TaskQueryServiceImpl`（详情 items + 汇总、按 taskNo 查已有任务）、`TaskConverter`、`ExchangeServiceImpl`（归并/冲突/导出展开/备份需求项 sheet/模板说明）、前端 `TaskList/TaskDetail/TaskFormDialog/WorkloadDialog/TaskImportDialog`；单测 286 条全绿，`tests/ui-task-items.js` 19 项 PASS（dev 与 dist 生产包），`console-check.js` 11 检查点 0 报错，`ui-smoke.js` PASS；接口实测导入归并/同名冲突/导出 16 行、产能 2027-01 仍 665.0；设计方案 `docs/design/M-02-任务与需求项拆分-设计方案.md`、api-contract v0.14、CHANGELOG 同步 |
| Q-M05-01 | 登录与权限重构（M-05）：推翻旧「角色选择式登录 / 无口令 / 令牌无有效期」；改为账号 + 密码（BCrypt cost 10）、JWT 带 `exp`（12h）+ `ver`、每请求按库加载角色与权限；新增 4 张表（`team_user` / `team_role` / `team_role_permission` / `team_user_role`）；一个账号多角色（权限取并集、数据范围取最宽）；权限点 19 个（`PermissionEnum` 代码枚举，不做表）+ `@RequirePermission` 替换 `@RequireRole`（架构测试强制标注）；内置角色 manager（全权锁定）/ team_leader（初始全权可调）/ member / viewer + 自定义角色增删改停；角色权限页 `/role` 与账号管理页 `/account`（挂系统配置组）；保护规则：manager 权限锁定、内置角色不可删停改编码、有账号绑定的自定义角色不可删停、至少保留一个同时拥有 `account:manage` 与 `role:manage` 的启用账号、不能停用自己；密码 8~32 位含字母数字；首次登录 / 重置强制改密；初始管理员由 `TEAM_ADMIN_PASSWORD` 启动创建 | 用户 2026-12-21「改为多角色方案吧，同时增加配置角色权限的页面」及前序确认 | 2026-12-21 | **已落地并验证（2026-12-21）**：迁移 `database/migrations/20261222100000_create_team_auth.sql`；后端 auth 包重构（新增实体 / Mapper / 枚举 / 拦截器 / 账号服务 / 角色服务 / 初始管理员，删除 `RequireRole` / `RoleInterceptor`）；5 个业务 Controller 共 31 个接口标注权限点；`TaskWriteServiceImpl` / `TaskStatusMachine` 数据范围改造；前端新增 `Login` / `ChangePassword` / `AccountList` / `RoleList` / `PermissionTree` 并改造 store / 守卫 / 路由 / 菜单 / 按钮；后端单测 337 条全绿（含新增 auth 测试类 10 个）；`console-check.js` 13 个检查点 0 报错；`ui-smoke.js` PASS、`ui-task-items.js` 19 项 PASS、`ui-exchange.js` PASS（重复导入断言按现行「同名需求项冲突」更新）、新增 `ui-auth-role.js` 19 项 PASS；开发库预置测试账号 admin / member01 / member07 / viewer01（不写入迁移脚本）；api-contract v0.15、CHANGELOG、设计方案 v0.2、技术方案 v1.0 同步 |
| Q-M08-11 | 主观评价权限由「仅团队负责人」放宽为「团队负责人或系统管理员」，与 M-05「系统管理员与团队负责人同为全权」一致；管理员账号通常不绑定人员，故 `team_line_evaluation.evaluator_person_id` 放开 NULL，记录列表评分人展示「系统管理员」，并支持按「系统管理员」筛选。PRD R-05-1 / R-11-3 / 权限矩阵 / 接口清单与 Q-M08-04 同步修订 | 用户 2026-12-23「系统管理员没有权限对团队成员进行主观评价吗，为什么我没有找到对应的入口」 | 2026-12-23 | **已落地（2026-12-23）**：迁移 `20261223100000_allow_manager_evaluation.sql`；`LineEvaluationServiceImpl.create` 改为 `isManager || isTeamLeader` 且允许评分人人员ID为空，`toVO` 兜底「系统管理员」，`list` 支持 `evaluatorName` 含「系统管理员」筛选；前端 `LineOverview.vue canEvaluate` 增加 `ROLE_MANAGER`；单测 353 条全绿、`ui-line.js` 14 项 PASS、console-check 17 页 0 报错；api-contract v0.18、技术方案与 PRD 同步 |
| Q-M08-12 | 条线模块页面与权限重构（2026-12-23 用户四项要求）：① 主观评价独立成页 `/line/evaluation`，不再嵌在排名总览；② 排名总览改名「条线排名」；③ 主观评价页仅系统管理员与团队负责人可访问（路由 `meta.roles` + 菜单过滤 + 后端 `evaluationList`/`evaluationCreate` 同步收紧）；④ 系统管理员与团队负责人可就任意有效条线对参评成员加减分与撤销（不再要求绑定人员或担任该条线负责人，无绑定人员时以登录账号记录操作人、仅支持文字证明） | 用户 2026-12-23「条线管理模块需要大范围修改」 | 2026-12-23 | **已落地（2026-12-23）**：新增 `LineEvaluation.vue` 与路由角色准入（`permission.js` / `menu.js` / `AppNav.vue` 支持 `meta.roles`）；`LineOverview.vue` 改名条线排名、移除内嵌评价入口与侧栏「评价维度」标题；`LineRecords.vue` 移除评价页签；后端 `LineEvaluationServiceImpl.list` 收紧、`LineScoreServiceImpl.create/canRevoke` 放宽、`LineRankingServiceImpl.canScore` 放宽；迁移 `20261223120000_grant_team_leader_line_score.sql` 补授 team_leader `line:score`；单测 356 条全绿，`ui-line.js` 20 项 PASS（dev 与 dist），`console-check.js` 18 页 0 报错；api-contract v0.19、技术方案与 PRD 同步 |
| Q-M08-13 | 条线统计周期扩展（2026-12-23 用户要求）：① 主观评价页展示全部参评成员、每行「评价」按钮，支持月度/季度/年度；② 条线排名页删除「主观评价」按钮并支持月度/季度/年度排名。口径：评价按 `evaluated_at`、加减分按 `occurred_at` 归属自然月/自然季度/自然年；同一周期内最新一条评价为该成员当前主观分；写操作始终发生在当前周期，历史周期只读、未来周期 1001 | 用户 2026-12-23「主观评价页面修改…条线排名页面…」 | 2026-12-23 | **已落地（2026-12-23）**：新增 `LinePeriodTypeEnum`/`LinePeriod`、`EvaluationOverviewVO`/`EvaluationMemberVO`、`POST /line/evaluationOverview`；`overview`/`evaluationList` 周期过滤；前端新增 `LinePeriodBar.vue`，重写 `LineEvaluation.vue`，`LineOverview.vue` 移除主观评价入口并接入周期；单测 362 条全绿、`ui-line.js` 25 项 PASS（dist）、console-check 18 页 0 报错；api-contract v0.20、PRD/技术方案同步 |
| Q-M08-14 | 条线体验优化（2026-12-23）：① 加减分入口重新设计——条线排名页醒目操作条 + 成员行内快捷加减分，记录中心拆为「加分」「减分」双按钮，弹窗支持带入并锁定成员、标题/提交按钮随方向变化；② 综合排名支持月度/季度/年度（`comprehensiveRanking` 增加 `periodType/periodNo`，规则仍按年度配置）；③ 分段单选按钮选中态统一为主色红色（`element-theme.css` 补 `el-radio-button` 主题）；④ 修复粒度切换沿用原期号（季度 4 → 4 月），切换粒度时重置为默认期号 | 用户 2026-12-23 多条反馈 | 2026-12-23 | **已落地（2026-12-23）**：`LinePeriodBar.vue`、`LineOverview.vue`、`LineRecords.vue`、`ScoreDialog.vue`、`LineContribution.vue`、`element-theme.css`、`LineRankingServiceImpl`/`ComprehensiveQueryDTO`/`ComprehensiveRankingVO`；后端 362 条单测全绿，`ui-line.js` 28 项 PASS，console-check 18 页 0 报错；api-contract v0.21、PRD/技术方案同步 |
| Q-M08-15 | 条线绩效指标与积分规则：每条线按年度配置绩效指标（名称/目标值/考核口径）与积分规则（名称/说明），**仅作展示与人工加减分参考、不自动计分**；全员在条线排名页选中该条线即可看到介绍；维护入口为条线设置→条线维护→「指标/规则」，仅系统管理员且仅当前年度可改；另左侧菜单父级名称由「条线排名」恢复为「条线管理」（子项仍为条线排名） | 用户 2026-12-23 需求与确认 | 2026-12-23 | **已落地（2026-12-23）**：迁移 `20261223140000_create_line_perf.sql`（`team_line_indicator`/`team_line_score_rule`）；`LinePerfService`、`POST /line/perfGet`/`perfSave`、`LineRankingVO.perf`；`LineOverview.vue`/`LineSettings.vue`/`lineApi.js`/`router/index.js`；`LinePerfServiceTest` 4 条；console-check 18 页 0 报错；api-contract v0.23、PRD S-08、CHANGELOG 同步 |
| Q-M08-16 | 主观评价不再作为独立页面/菜单，并入「条线排名」：左侧条线列表末尾增加与普通条线样式一致的「主观评价」入口（仅 manager/team_leader 可见，团队成员菜单与页面均不展示）；右侧嵌入原主观评价视图（成员评价/评价记录），周期复用顶部年度/季度/月度选择；旧路由 `/line/evaluation` 保留重定向到 `/line?view=evaluation` | 用户 2026-12-23 需求 | 2026-12-23 | **已落地（2026-12-23）**：`router/index.js` 移除独立页菜单（改为隐藏重定向）；`LineEvaluation.vue` 支持 `embedded` + 周期 props；`LineOverview.vue` 左侧入口与右侧切换；`tests/check-eval-embed.js` 8 项 PASS、console-check 18 页 0 报错，dist 已重建 |
| Q-M08-17 | 主观评价成员支持拖拽排名：成员评价列表行首加拖拽手柄，拖动后自动重排 1..N；名次数字可直接编辑且允许并列（不做唯一约束，输入 1,1,3 即两人并列第 1）；页面临时保存 + 「保存排名」按钮显式保存，按年度+周期持久化；历史周期只读不可拖拽/保存；名次仅辅助排序，不折算分数 | 用户 2026-12-23 需求与确认 | 2026-12-23 | **已落地（2026-12-23）**：迁移 `20261223160000_create_line_eval_rank.sql`（`team_line_eval_rank`）；`LineEvalRankEntity`/`LineEvaluationServiceImpl.saveRanks`/`rankMapOf`、`POST /line/evaluationRankSave`；`LineEvaluation.vue` 拖拽列表 + 保存/重置；`LineServiceRulesTest` 新增排名用例；`tests/check-eval-rank.js` 5 项 PASS、console-check 18 页 0 报错；api-contract v0.24、PRD S-09、CHANGELOG 同步 |
| Q-M08-18 | 综合排名改为「名次加权」：① 条线积分只用于条线内排名，不再用分算综合排名；② 全部有效条线的平均名次作为客观名次（各条线名次算术平均，2 位小数）；③ 主观名次取拖拽排名，整周期无排名时按主观分降序兜底（同分并列），仍无则待评价；④ 综合指数 = 主观名次×主观名次权重% + 条线平均名次×条线名次权重%（越小越靠前），并列沿用 tieMode，辅助排序 RECENT_RECORD_TIME / SUBJECTIVE_SCORE（后者综合排名按主观名次更靠前；条线排名仍按主观分更高）；⑤ 历史年度不保留旧分值口径开关，统一新口径（当前仅 2026 年度） | 用户 2026-12-23 确认 | 2026-12-23 | **已落地（2026-12-23）**：`LineCalculator.computeComprehensive` 重写（新增 savedSubjectiveRanks 入参、BreakdownItemVO 增 rank、ComprehensiveRowVO/WaitingRowVO 字段调整）；`LineRankingServiceImpl` 读取 `team_line_eval_rank` 并传入；`LineTexts.formulaText/ruleSummaryAsc`；`LineSettingServiceImpl` 综合摘要；`LineContribution.vue`/`LineSettings.vue` 更新；`LineCalculatorTest` 新口径 3 条；全量后端单测通过；console-check 18 页 0 报错，页面实测 9 人并列排名综合指数正确；api-contract v0.25、PRD、CHANGELOG 同步 |
| Q-M08-19 | 综合排名支持双口径：默认 RANK 加权名次（现有逻辑不变）；POINT 加权分数：n = 当前周期全部参评人数，名次折算为 n−名次+1 分（第 1 名 n 分、第 2 名 n−1 分），综合得分 = 主观得分×主观权重% + 条线平均得分×条线权重%（越大越靠前），并列/待评价/辅助排序/周期逻辑沿用；口径按年度配置（`team_line_setting.ranking_mode`），在条线设置维护、综合排名页展示口径标签与得分+名次 | 用户 2026-12-23 确认 | 2026-12-23 | **已落地**：迁移 `20261223200000_add_line_setting_ranking_mode.sql`；`LineRankingModeEnum`、`LineSettingEntity/DTO/VO`、`LineSettingServiceImpl`、`LineTexts`、`LineCalculator`、`LineRankingServiceImpl`；`LineContribution.vue`/`LineSettings.vue`；`LineCalculatorTest` 2 条 + `LineServiceRulesTest` 校验；全量单测通过、console-check 17 页 0 报错 |
| Q-M08-20 | 条线管理参评成员仅含自有人员：口径由「在岗 ∩ 非团队负责人」收紧为「自有（person_type=1）∩ 在岗 ∩ 非团队负责人」，外援不参评、不进入排名与评价/加减分候选、不得担任条线负责人（1001「外援人员不能担任条线负责人」）；前端无改动、无数据库迁移 | 用户 2026-12-24「条线管理模块应该只有自有人员参与，不包括外援」 | 2026-12-24 | **已落地（2026-12-24）**：`PersonQueryService.listActiveSelfBrief()` 过滤下推 SQL；`LineAccessSupport.participants()`/`normalizeLeader()` 接入；`LineServiceRulesTest` 与 `PersonQueryServiceImplTest` 新增 2 条用例，全量单测通过；PRD、技术方案、api-contract v0.28、CHANGELOG 同步 |
| Q-M05-02 | 账号管理强口令与批量建号姓名拼音（2026-12-25 用户确认：跳过「新建账号免后续重置」项、不新增第三方依赖、重名从 01 起 + 多音姓氏字典）：① 密码策略升级为 8~32 位 ASCII 且须同时含大写字母、小写字母、数字、特殊字符，系统生成初始/临时密码统一 16 位随机强口令（覆盖新建、批量创建、重置、初始管理员 `TEAM_ADMIN_PASSWORD`）；② `batchCreate` 账号名改为姓名小写全拼（王二→wanger，重名 wanger01/02…），内置 MIT 开源 `mozillazg/pinyin-data` v0.16.2 压缩静态码表（仅资源文件、不新增 jar），配多音单姓/复姓优先字典，生僻字与单字姓名（<3 位）回退 `u+personId`，存量账号不自动改名；③ 部署脚本同步生成/校验 16 位强口令，避免升级后 start fail-fast | 用户 2026-12-25「批量导入按姓名拼音、强口令、新建免重置」及三项口径确认 | 2026-12-25 | **已落地**：新增 `char_pinyin.txt`、`PinyinUsernameGenerator`；改 `PasswordHasher`、`UserAccountServiceImpl`、前端 `AccountList.vue`/`ChangePassword.vue` 提示与校验、`deploy/lib/common.sh`/`install.sh`/env 模板；新增 `PinyinUsernameGeneratorTest`、更新 `PasswordHasherTest`/`AuthServiceImplTest`/`UserAccountServiceImplTest`，全量单测通过；api-contract v0.29、M-05 设计方案/技术方案、部署说明书、CHANGELOG 同步 |
| Q-M05-03 | 账号删除与角色清空（覆盖 M-05 原 R-U-7「不物理删除，只停用」）：① 新增 `POST /user/delete` 物理删除账号，同事务先删 `team_user_role` 再删 `team_user`，释放账号名与人员绑定；禁删当前登录账号（1001）、不存在 1004、删后须仍存在「启用且其启用角色同时具备 account:manage 与 role:manage」的可管理账号（1001 回滚），启用/停用账号均可直接删；② `POST /user/updateRoles` 允许 `roleIds: []` 清空角色（null 仍 1001），空角色账号维持 1010 禁止登录，新建账号仍要求至少 1 个角色；③ `POST /user/bindPerson` 契约不变（清空 personId 即解绑，不要求换绑或分配角色） | 用户 2026-12-25「支持删除账号；直接解绑不用绑定其他角色」及口径确认 | 2026-12-25 | **已落地（2026-12-25）**：`UserUpdateRolesDTO` 改 `@NotNull`、`UserAccountService`/`Controller`/`Impl` 新增 `delete()` 与 `validateRoleIds(allowEmpty)`；前端 `userApi.js`、`AccountList.vue`（删除二次确认弹窗三态、空角色警示、操作列宽 304）；`UserAccountServiceImplTest` 新增 4 条，全量单测 386 条全绿；变更设计方案 v0.2、UI 设计稿 v1.1 第 8 节、api-contract v0.30、M-05 设计/技术方案、CHANGELOG 同步。无数据库迁移 |
| Q-M05-04 | 外援不建账号（覆盖 M-05 原「在岗人员均可建号」口径）：① `POST /user/batchCreate` 改调 `PersonQueryService.listActiveSelfBrief()`，仅未绑定账号的在岗自有人员（`status=1 AND person_type=1`）进入批量建号；② `POST /user/create` 与 `POST /user/bindPerson` 的 `validatePersonForBinding()` 增加自有类型校验，外援返回 `1001`「外援人员不能绑定账号，请选择自有在岗人员」；③ 前端 `AccountList.vue` 人员下拉传 `personType: PERSON_TYPE_SELF` 并同步 4 处文案；④ 存量外援账号物理删除（本地 4 个：liuyang / sunlei / xutao / zhoujie），提供幂等单表脚本 `database/team_user_20261225_remove_outsource_accounts.sql` 供内网按本库 ID 执行；外援人员档案与任务/产能口径不变，`personId` 为空的账号仍可建 | 用户 2026-12-25「优化，不需要为外援创建账号」及两项口径确认（全部入口限制、存量一并删除） | 2026-12-25 | **已落地（2026-12-25）**：`UserAccountServiceImpl`、`PersonQueryService` 注释、`AccountList.vue`；新增 3 条单测，全量后端单测通过、前端构建通过；变更设计方案 v0.2、UI 设计稿 v1.2 第 9 节、api-contract v0.31、CHANGELOG 同步。无表结构变更 |
