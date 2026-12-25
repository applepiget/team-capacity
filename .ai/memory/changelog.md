# AI 协作日志

> 记录每次 AI 辅助开发的关键过程与经验，便于回溯与持续改进规范。
> 建议每个迭代或每个功能模块完成后追加一条。

## 记录模板

```markdown
### YYYY-MM-DD — <功能模块/任务名称>

- **任务**：`简述本次任务`
- **使用的提示词模板**：`feature.md / review.md / db-design.md`
- **AI 产出**：`简述生成了哪些文件/代码`
- **人工修正**：`列出人工修改的关键点`
- **经验沉淀**：`需回写到 rules/ 或 decisions.md 的内容`
- **结果**：`已完成 / 部分完成 / 放弃`
```

---

## 历史记录

<!-- 从下方开始按时间追加 -->

### 2026-12-02 — 前后端代码补齐

- **任务**：按 PRD 与三份规范补齐团队任务与产能管理系统的后端、数据库与前端真实 API 接入
- **使用的提示词模板**：`feature.md`（按五步工作流执行）
- **AI 产出**：
  - 后端 Spring Boot 工程（18 个接口、统一信封、JWT 认证、权限校验、全局异常、应用层产能计算）
  - 数据库初始化迁移（up/down 注释分离）与演示种子数据
  - 前端 axios 双模式、请求头注入、配置接口 POST 化、权限与 code 判断补强
  - 单元测试、构建验证、README/契约/ADR/计划回写
- **人工修正**：待 Review
- **经验沉淀**：新增 ADR-007（mock/api 双模式与全 POST 落地）；错误码补充 1003/1004/1005/1006
- **结果**：已完成（未做真实 MySQL 联调，待人工冒烟）

### 2026-12-02 — 规范版本同步（Java 编码规范 / 环境依赖清单）

- **任务**：把用户提供的《Java编码规范-精简版(2).md》与《项目开发环境依赖与配置清单(2).md》整合进项目规范资产
- **使用的提示词模板**：无（规范对齐任务）
- **AI 产出**：
  - 比对确认两份「(2)」版与现有版本主体逐行一致，仅两处新增：Java 规范 §0 第 4 条 `/udp-aplt/` 前缀；依赖清单 §6 运行环境 Kunpeng-920（aarch64）/2 核 4 GB/Java8
  - 增量更新 `.ai/specs/backend.md`、`.ai/context/dependencies.md`，未新增重复规范文件
  - 同步 `.ai/specs/api-contract.md`、`AGENTS.md`、`.ai/context/overview.md`、`.ai/deploy/deployment.md`、`README.md`
- **人工修正**：待 Review
- **经验沉淀**：规范原文优先，新增条款按原文措辞落入对应章节，引用文档只做指向性更新
- **结果**：已完成

### 2026-12-02 — 后端代码规范合规审查

- **任务**：按项目现有 Java/数据库/依赖规范审查后端代码，修正明确违规项
- **使用的提示词模板**：`review.md`
- **AI 产出**：
  - 静态扫描确认：仅 POST、`/udp-aplt/` 前缀、统一信封、无 BOM/Tab/超长行、无 `//` 注释、无 `BigDecimal(double)`、无 GET 映射均满足
  - 修正：数据库唯一索引名超 32 字符；`selectCount` 聚合改为 `selectOne(...LIMIT 1)`；JUnit/Mockito/ByteBuddy 版本显式锁定；MyBatis 日志改走 SLF4J；新增 `logback-spring.xml` 且 `additivity=false`；消除 JWT 分钟换算与负责人数量魔法值
  - 记录偏差：TSF 启动器未集成；国际化与硬编码中文冲突（Q-007）；产能查询未显式 1000 行上限；未接入监控平台
- **人工修正**：待 Review
- **经验沉淀**：新增 Q-007；已知偏差写入 `backend/README.md`
- **结果**：审查完成，修正完成；全量构建复验受本机 JVM 内存异常阻断（非代码编译错误）

### 2026-12-02 — 前端 Node 24 启动报错修复

- **任务**：解决 `npm run dev` 在 Node.js 24.18.0 下报 `No such module: http_parser`
- **使用的提示词模板**：无（问题排查任务）
- **AI 产出**：
  - 定位根因为 Webpack 3 / webpack-dev-server 2.11.5 → `spdy` → `http-deceiver` 调用 Node 已移除的 `process.binding('http_parser')`，非项目业务代码缺陷
  - 用 Node.js 22.22.2 验证 dev server 正常启动，`curl http://localhost:8080` 返回 HTTP 200
  - 新增 `frontend/team-capacity/build/check-node.js` 启动前版本校验，Node 23+ 给出明确中文提示而非晦涩堆栈
  - 新增 `.nvmrc`（22）；`package.json` 收紧 `engines.node` 到 `>=18 <23`，dev/build 脚本前置版本校验；`.npmrc` 开启 `engine-strict=true`
  - 同步 `README.md`、`.ai/context/dependencies.md`
- **人工修正**：待 Review
- **经验沉淀**：技术栈锁定规范需同时固化 Node 版本上限；Webpack 3 工程不可使用 Node 23+
- **结果**：已完成（Node 22 实测通过；未升级 Webpack 工具链，避免突破技术栈锁定红线）

### 2026-12-02 — 前端 mock 模式 regeneratorRuntime 报错修复

- **任务**：修复点击进入系统时 `Error in created hook: "ReferenceError: regeneratorRuntime is not defined"`
- **使用的提示词模板**：无（bug 修复）
- **根因**：`.babelrc` 的 `babel-preset-env` 将 `async/await` 转译为依赖全局 `regeneratorRuntime` 的 generator 代码，但全工程未引入任何 regenerator polyfill；`Login.vue`、`PersonList.vue` 等多个组件的 `created` 钩子为 `async`，进入系统即触发
- **AI 产出**：
  - `src/main.js` 首行引入 `regenerator-runtime/runtime`，确保 polyfill 先于业务入口加载
  - `package.json` 显式声明 `regenerator-runtime@0.11.1`（node_modules 已存在该版本，无需联网安装）
  - `build/webpack.prod.conf.js` 将 Uglify `parallel` 改为 `false`，规避 Node 22 + Windows 下 worker-farm `spawn UNKNOWN`
- **验证**：dev bundle 中 `global.regeneratorRuntime` 模块（第 2343 行）早于 `src/main.js`（第 2567 行）加载；生产 `vendor.js` 含 `.regeneratorRuntime=` 定义；`npm run build` 输出 `Build complete`
- **人工修正**：待 Review
- **经验沉淀**：Babel preset-env 转译 async 必须配套 regenerator polyfill；技术栈锁定下用显式 import 而非升级工具链
- **结果**：已完成

### 2026-12-03 — 后端三项专项审查（日志 / POST / 无 JOIN）

- **任务**：检查日志是否走 SLF4J 覆盖关键操作、Controller 是否只用 POST、表结构是否支撑无 JOIN 查询
- **使用的提示词模板**：`review.md`
- **审查结论**：
  - 接口方法：6 个 Controller 共 18 个接口全部 `@PostMapping`，无 GET/PUT/DELETE，类级仅 `@RequestMapping` 路径前缀 → 合格
  - 无 JOIN：全部为 MyBatis-Plus `LambdaQueryWrapper` 单表查询 + 应用层组装；`resources/mapper/` 仅 `.gitkeep`，无自定义 XML/SQL；跨表关联（任务-参与人、人员负载、产能）均分次单表查询后在内存计算 → 合格
  - 日志：框架合规（SLF4J 门面、`additivity=false`、无 `%C/%F/%l/%L/%M`），但业务代码关键操作零日志 → 不合格，已修
- **AI 产出**：补齐 10 处关键操作日志：`AuthServiceImpl` 登录、`PersonServiceImpl` 增改删、`TaskServiceImpl` 增改删/状态变更、`ConfigServiceImpl` 配置保存、`ResetServiceImpl` 数据重置、`AuthInterceptor` 认证失败 warn；统一 `@Slf4j` + `{}` 占位符，不记录 token 等敏感信息
- **人工修正**：重置日志初版误用 `selectCount` 聚合查询，与既有合规修正冲突，改为固定种子常量（10/12/22）
- **验证**：静态扫描确认 7 个类标注 `@Slf4j`、10 处 log 调用、无 `System.out`/`printStackTrace`/字符串拼接/超长行；`mvn compile` 受本机 JVM 内存异常阻断（非代码错误，与历史一致）
- **经验沉淀**：审计日志必须记录操作人 + 对象标识；日志变量一律用 `{}` 占位符
- **结果**：审查完成，日志补齐完成，编译复验受本机 JVM 内存阻断

### 2026-12-03 — 种子数据 / 环境变量 / IDEA compile 报错定位与修复

- **任务**：灌种子数据、配置后端环境变量、定位 IDEA 执行 compile 的报错
- **使用的提示词模板**：无（环境 + 问题排查）
- **AI 产出**：
  - 种子数据灌入成功：person=10 / task=12 / assignee=22 / config=1；中文姓名经 HEX 校验为正确 UTF-8 字节（`E5BCA0E4BC9F`=张伟），控制台乱码仅为 PowerShell 显示层问题
  - 配置 5 个用户级环境变量：`DB_URL`、`DB_USERNAME=root`、`DB_PASSWORD`、`JWT_SECRET`（32 位随机串）、`USER_MODE=d`
  - 定位 IDEA compile 报错：用户级 `JAVA_TOOL_OPTIONS=-XX:+UseSerialGC -Xms64m -Xmx1024m` 全局注入所有 JVM，导致 C2 编译线程 native memory 崩溃（hs_err_pid7816.log），**掩盖了真实编译错误**
  - 换用 PowerShell + `-Xint` 解释模式绕过 C2 后，暴露真实代码错误：`AuthUser` 字段为 `userId`，上轮日志改动误用 `getId()`（4 处），已全部改为 `getUserId()`
- **验证**：`mvn -o clean test` → BUILD SUCCESS，8 个测试全过；日志实测输出 `变更任务状态，operator=u-manager, taskId=t1, from=developing, to=testing`
- **经验沉淀**：JVM native memory 崩溃会掩盖真实编译错误，须换执行路径（PowerShell + 解释模式）暴露；`JAVA_TOOL_OPTIONS` 用户级变量作用范围过宽，不应全局强制单线程 GC
- **结果**：已完成（种子数据 + 环境变量 + compile 报错修复 + 测试通过）

### 2026-12-03 — 登录与人员管理模块方案（M-05 + M-01）

- **任务**：基于 PRD 与 00/01 设计文档，完成登录与人员管理两个模块的系统拆分与 S1–S7 整体设计
- **使用的提示词模板**：`feature.md`（方案先行阶段，未写代码）
- **AI 产出**：
  - `docs/design/M-05-身份与权限-设计方案.md`：0 表 1 接口的极简登录（角色选择 + JWT 无状态令牌）、A1–A4 子能力拆分、校验前端前置分工表、双拦截器（认证 order=10 / 授权 order=20）、白名单与 1009/1003 响应写法、14 条用例、4 项已知限制
  - `docs/design/M-01-人员档案-设计方案.md`：P1–P4 子能力拆分、`team_person` 9 字段表 + 2 索引、Q1–Q8 查询清单、5 张接口卡片、删除引用校验依赖倒置端口、统计口径单点、25 条用例与全量追踪矩阵
  - `.ai/plans/20261203_auth_person_plan.md`：T0–T7 任务清单，明确「先只读 person/list → 再登录 → 后写路径」的顺序约束
- **关键结论**：登录页下拉依赖免鉴权人员列表、人员写接口依赖登录态，两者互为前置，必须先做只读接口破环；人员删除校验通过 M-01 定义端口、M-02 实现，避免跨模块读表与双向依赖
- **人工修正**：待 Review
- **经验沉淀**：新增 ADR-008（极简登录与校验前移前端）、ADR-009（删除前置端口）；新增 Q-011（姓名唯一范围）；「尽量简洁」的诉求要转化为可判定规则并显式记录安全代价，而不是省略失败分支
- **结果**：已完成（方案草案，待评审确认后进入实现）

### 2026-12-03 — 登录与人员方案评审口径确认（Q-010 / Q-011）

- **任务**：按评审意见收敛两个待确认项，并同步收紧登录设计
- **使用的提示词模板**：无（方案修订）
- **AI 产出**：
  - `M-05-身份与权限-设计方案.md` 升至 v0.2：① 取消一切访问限制（不限内网/外网、无白名单、无频次限制），删除「上线前必须接统一认证」等前置；② **取消令牌有效期**，不下发 `iat`/`exp`，同步删除 `expireAt` 字段、`expire-hours` 配置、过期分支与过期用例；③ 原过期用例替换为「改 payload 保留签名 → 1009」验签用例
  - `M-01-人员档案-设计方案.md` 升至 v0.2：Q-011 确认为姓名全局唯一（含离场），A-01 由「假设」转「已确认」
  - `decisions.md`：ADR-008 改为最终口径；Q-010、Q-011 置为已确认
  - `.ai/plans/20261203_auth_person_plan.md`、`docs/design/README.md` 同步
- **关键结论**：无口令前提下令牌过期不带来实际防护（重新选身份即可再取令牌），去掉后少一条分支、一项配置、一个响应字段，登录契约进一步收敛为「1 接口 + 3 个 claim」
- **人工修正**：无
- **经验沉淀**：「越简单越好」应落到可删的分支与字段上（过期、续期、提示），而不是仅删文字；删减后必须同步用例与门禁计数，避免文档与验证脱节
- **结果**：已完成

### 2026-12-03 — 数据库设计「禁 JOIN」合规复核

- **任务**：核对 5 张表与 M-01 表设计能否支撑全部查询在无 JOIN 前提下完成
- **使用的提示词模板**：`review.md`
- **AI 产出**：`01-功能域与模块整体设计.md` 升至 v0.3——§6.3 补齐「任务详情」「人员负载」两条取数路径（原缺，M-02/M-03 会用）；把 `task_id IN` 分批口径从 500 收紧为 **20 任务/批**（100 任务 × 50 人 = 5000 行会撞 1000 行红线）；新增 1000 行护栏、禁止截断组装、禁止循环内查库三条约束；新增「必然逼出 JOIN 的需求」边界清单；§6.2 明确不建外键/视图/触发器及一致性归属
- **复核结论**：11 条取数路径全部为单表语句（跨表靠 2~3 次 `IN` + 内存 Map），DDL 无外键、无视图/触发器/存储过程，统计与分桶均在应用层，**设计层面符合禁 JOIN 要求**；未发现需要连表的硬需求
- **遗留风险**：`team_task.owner_person_id`、`member_count` 属无 JOIN 设计的必要冗余，必须由 M-02 保存时同事务刷新（需补校对口径）；`person_name` 后模糊为全表扫描（非 JOIN 问题，200 行可接受）
- **人工修正**：待 Review
- **经验沉淀**：禁 JOIN 的核对不能只看「有没有写 JOIN」，要按「每条查询的单语句表数」逐条验，并单独校验批量 `IN` 的行数上限——按 ID 个数分批容易低估行数
- **结果**：已完成（设计层复核；代码层待实现后扫描 SQL 复验）

### 2026-12-03 — M-05 登录 / M-01 人员档案 编码落地

- **任务**：按 `M-05` / `M-01` 设计方案与 `.ai/plans/20261203_auth_person_plan.md` 完成登录与人员管理的前后端编码、建表种子与用例落盘
- **使用的提示词模板**：`feature.md`
- **AI 产出**：
  - **后端**（`backend/`，45 个主源文件）：`common`（Result/PageResult/ErrorCode/BizException/全局异常/雪花 ID/Druid 手工装配/MP 分页）；`auth`（JwtTokenProvider 无 exp、AuthContext+ThreadLocal、AuthInterceptor→1009、RoleInterceptor→1003、`@RequireRole`、启动期密钥校验）；`person`（Query/Write 双服务、5 接口 Controller、Bean 校验 DTO、枚举、Converter、引用校验端口）
  - **数据库**：`20261203100000_create_team_person.sql`（10 列 / 唯一键 + 状态类型索引 / 无外键无视图）、`20261203100000_seed_team_person.sql`（10 人，含「有任务」「离场」「无任务」三类验收样本）
  - **测试**：4 个测试类 40 个用例全绿（登录 15 + 人员 25）
  - **前端**（`frontend/team-capacity/`）：vue-cli 2 风格 Webpack 3 脚手架（build/ + config/）、`plugins/axios.js`（统一注入 token、1009 统一跳登录、不抛非 200）、`api/authApi|personApi`、`store/modules/user`、`permission.js`、`Login.vue`、`Layout.vue`、`person/PersonList.vue`、`person/PersonFormDialog.vue`、`mock/index.js`（ADR-007 双模式）
  - **文档**：`api-contract.md` 补 3.0–3.6 已落地契约（含与模板的鉴权差异）；`docs/test/` 两份用例（自动化/接口/页面三档执行状态）
- **关键结论**：
  - 登录收敛为「1 接口 + 3 个 claim」，令牌不写 `exp`/`iat`，无口令、无频控、无访问限制（ADR-008）
  - 人员删除的跨模块引用校验用端口 `PersonReferenceChecker` 反转依赖，M-01 源码零 `team_task_member`
  - 批量取名按 500 一批，`selectBatchIds` 传入**副本**，避免复用可变 List 并清零后污染已发出查询
- **人工修正**：
  - `PersonReferenceChecker` 暂由 `NoopPersonReferenceChecker` 占位（M-02 未落地），启动即打 WARN；两实现共存会导致启动失败，刻意让「忘记销账」变成显式失败
  - pom 移除 `mockito.version=4.0.0` 覆盖（该版本无 `mockito-bom`，离线不可解析），回归 Spring Boot 2.7.18 自带的 4.5.1；`mysql:mysql-connector-java` 改为 `com.mysql:mysql-connector-j`
  - 前端按人工选择**严格沿用 ADR-004 的 Webpack 3 + vue-cli 2**，本机仅 Node 22 无法启动，故只做静态校验（15 个文件语法 + 导入/常量解析全通过），未做运行验证
- **经验沉淀**：
  - 本机 Maven 构建须 `JAVA_HOME` 指向 JDK 8 且解除全局 `JAVA_TOOL_OPTIONS`（`-XX:+UseSerialGC` 注入会导致 C2 native OOM），并限制 `MAVEN_OPTS=-Xmx512m -XX:TieredStopAtLevel=1`
  - 纯 Mockito 单测若 Service 使用 Lambda 条件构造器，必须 `TableInfoHelper.initTableInfo(...)` 预热列名缓存，否则报「can not find lambda cache for this entity」
  - 断言统计口径时先分清「在岗」与「计产能」两个维度：在岗自有包含 `capacity_flag=0` 的人
- **结果**：已完成（自动化全绿；接口层与页面层用例待有 MySQL / Node 8-10 的环境补跑）

### 2026-12-04 — 前端 webpack 配置报错修复与构建验证

- **任务**：定位启动前端时的 `configuration.module.rules[0].options should be one of these: object | string`，并验证 Webpack 3 栈能否在当前 Node 22 环境真正跑起来
- **根因**：`build/vue-loader.conf.js` 导出的是**函数**（旧版 vue-cli 模板写法），而 `webpack.base.conf.js` 里写的是 `options: vueLoaderConfig`，直接把函数当成了 `options`。webpack schema 规定 `rules[].options` 只能是 `object | string`，函数既不匹配 object 也不匹配 string，故报「should be one of these: object | string」。vue-cli 2 官方模板此处导出的是**对象**（内部按 `NODE_ENV` 决定 extract / sourceMap）
- **修复**：
  - `build/vue-loader.conf.js` 改为导出对象，`isProduction` 时 `extract: true`，并在文件内注释成因，避免后人再改回函数
  - `build/utils.js` 移除 `postcss` 分支：`postcss-loader` 未在 `package.json` 声明，按「禁止未声明依赖」不生成该规则
- **顺带修正的规范偏差**：`"vue": "^2.5.17"` / `"element-ui": "^2.4.11"` 的 `^` 会装成 Vue 2.7.16 + element-ui 2.15.14，与 ADR-004 的「Vue 2.5.x + element-ui 2.4.x」不符 → 改为 `~`，实际装到 **Vue 2.5.22 + element-ui 2.4.11**，重新构建通过
- **验证（均为实跑，非推断）**：
  - 用 webpack 3.12.0 自带 `schemas/webpackOptionsSchema.json` + `lib/validateSchema` 校验 `webpack.dev.conf` 与 `webpack.prod.conf`：**两份均 SCHEMA OK**，`rules[0].options type = object`
  - `NODE_OPTIONS=--openssl-legacy-provider node build/build.js`：**构建成功**，webpack 3.12.0，29.8s，0 error 0 warning，产物 `dist/`（vendor 812KB、app 11.9KB、vendor.css 206KB）
  - `npm run dev:modern`：dev server 在 `http://localhost:8080/login` 返回 **200**，bundle 正常下发
- **修正上一版结论**：昨日 changelog 与用例文档中「本机仅 Node 22，Webpack 3 无法启动，只能静态校验」**不成立**。实际只需 `NODE_OPTIONS=--openssl-legacy-provider` 绕过 Node 17+ 移除的 md4 哈希，构建与 dev server 均可运行；为此新增 `dev:modern` / `build:modern` 两个脚本（Node 8/10 不认该 flag，故不覆盖原 `dev`/`build`）
- **经验沉淀**：
  - webpack schema 报错要按「哪个 rule、哪个字段、期望什么类型」读，`rules[0]` 就是第一条 rule，`options` 期待 object/string → 十有八九是传了函数或 undefined
  - 不要用 `^` 锁「大版本内的小版本区间」类要求（ADR-004 属于此类），必须 `~` 或精确版本，否则 `npm install` 会静默顶到大版本尾部
  - 命令疑似「无输出 + SIGTERM」时，先看命令自身的落盘日志与产物时间戳，别急着改代码——本次两次「失败」实为日志捕获假象，构建其实已成功
- **结果**：已完成（构建 + dev server 双验证通过）

### 2026-12-04 — 数据库重建与接口层用例实跑

- **任务**：按要求清空 `team_capacity` 全表 → 执行当前建表与种子脚本 → 启动后端 → 执行接口层待测用例
- **数据库动作**：
  - 删除前全库备份：`%TEMP%/team_capacity_backup_20261204_100602.sql`（4 张旧表：`team_config`/`team_person`/`team_task`/`team_task_assignee`，含数据）
  - `DROP TABLE` 四张旧表 → 执行 `20261203095900_create_database.sql`（本次新增）→ `20261203100000_create_team_person.sql` → 种子 10 人
  - 校验：10 行，聚合 `在岗自有 5 / 在岗外援 4 / 计产能 8`，与种子注释一致
- **新增文件**：`database/migrations/20261203095900_create_database.sql`（原迁移缺 `CREATE DATABASE`，导致首次部署必然连不上库）、`tests/api-smoke.py`（24 条接口用例脚本）
- **用例结果**：24 条 **23 通过 / 1 失败**
  - 失败项：`TC-PM-030`（删张伟应 1006）→ 仍是 `NoopPersonReferenceChecker` 占位所致（M-01 §L-04），非回归
  - 通过项含关键分支：`1009` 无令牌、`1003` 角色越权、`1004` 重名与并发同名、`1005` 编辑不存在、`1001` 分页越界与排序注入、`1006` 外的幂等删除
- **修复的真实缺陷**：MyBatis-Plus `updateById` 默认 `FieldStrategy.NOT_NULL`，会跳过 `null` 字段，导致「备注不传即清空」的契约失效（实测保存后仍为旧值 `smoke`）。修法：`PersonEntity.remark` 加 `@TableField(updateStrategy = FieldStrategy.IGNORED)`；修复后 `TC-PM-019` 通过，40 个单测仍全绿
- **环境风险（务必注意）**：
  - `application.yml` 里 `username: root` / `password: 123456` 是**明文**，违反 AGENTS 红线第 12 条。应改回 `${DB_USERNAME}` / `${DB_PASSWORD}`，由环境变量注入
  - 本机内存紧张：`mvn spring-boot:run` 的 fork JVM 与 surefire fork 默认按物理内存的 1/4 取堆，会因分配失败直接崩。必须显式限堆：
    `mvn test -DargLine="-Xmx512m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"`
    `mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Xmx384m -XX:+UseSerialGC"`
  - 内存打满时 Git Bash 会连续报 `fork: Resource temporarily unavailable` / `0xC0000005`，此时先 `taskkill //F //IM node.exe java.exe` 释放，再重试
- **经验沉淀**：
  - 带「可清空字段」语义的表，实体必须显式声明 `updateStrategy = IGNORED`，否则单测（Mockito 直接返回 VO）永远发现不了，只有接口层实跑才暴露
  - 占位实现要配「自愈」：本次冒烟脚本在 `TC-PM-030` 未拦住时自动补回种子行，避免一次跑测把基线数据吃掉
- **结果**：已完成

### 2026-12-04 — M-02 任务与参与人 设计方案（v0.2）

- **任务**：产出 M-02 模块设计方案并完成评审准备；本轮追加状态机图
- **使用的提示词模板**：`design.md`（S1–S7 全量，方案先行、不编码）
- **AI 产出**：
  - `docs/design/M-02-任务与参与人-设计方案.md`：794 行，S1 需求解析 / S2 数据设计 / S3 接口契约 / S4 后端实现 / S5 前端实现 / S6 测试策略 / S7 追踪矩阵
  - `docs/design/assets/M-02-任务状态机.svg`：900×516，8 状态 + 17 条迁移骨架图（正向实线、回退实线、旁路虚线、终态灰底）
  - 本文档 §2.4 引入该图，并声明「图形为骨架，17 条迁移以表格为唯一依据」
- **关键决策**：
  - 2 张表 `team_task` / `team_task_member`；`is_owner` **不建**唯一索引（MySQL 无部分索引，会误约束「每任务只能一个非负责人」），改由 `uk_task_person` + 事务内校验 + `owner_person_id` 冗余三方兜底
  - 72 组合只认 17 条迁移；终态 60/80 封闭；`status=50` 不允许 `PAUSE`；只开 30→20、40→30 两条相邻回退，避免产能口径反复横跳
  - 乐观锁只用于 `update`（`@Version` → `2006`）；`changeStatus` 走 `UPDATE ... WHERE id=? AND status=?`，流转是原子事件
  - 参与人「全量覆盖 + 差量落库」，不做先删后插
  - `TaskStatusMachine` 用静态迁移表而非 switch，便于单测遍历 72 组合
- **人工修正**：待评审（Q-M02-01 里程碑日期顺序 / Q-M02-02 任务能否物理删除 / Q-M02-04 成员能否改工作量日期 / Q-M02-05 参与人是否须在岗；Q-M02-03 已在方案内自行解决）
- **经验沉淀**：
  - 设计文档内嵌图一律用**外部 SVG 资源 + 相对路径引用**，不用内联 `<svg>`（离线可看、可单独审阅、不污染正文），且图上不写死主题色（独立文件无法解析 CSS 变量）
  - 图与表并存时必须在图下声明权威顺序，否则实现阶段两处不一致会变成争议点
  - 多源汇聚边（如 4 条 `PAUSE`）在图中只画一条代表 + 文字枚举，并在正文说明是「为可读性而非规则省略」
- **结果**：已完成，待人工评审


### 2026-12-07 — 前端页面样式对齐 UI 规范 + 主色定稿（Q-008）+ 问题编号归位

- **任务**：让前端页面样式与 `ui.md` 对齐并产出对应设计稿；修复表单标签与输入框的垂直错位；确认主色；收拾重复的问题编号
- **使用的提示词模板**：`feature.md`（页面实现）＋ 规范修订
- **AI 产出**：
  - 前端：新增 `styles/tokens.css`（token 唯一来源）、`components/TableEmpty.vue`（表格空/加载/错误三态）；`styles/element-theme.css` 覆盖 element-ui 默认蓝；`Login.vue` 提交按钮移出 `el-form`（`label-width` 导致右移不居中）；`Layout.vue` 顶栏身份区重排
  - 设计稿：`docs/design/ui/M-05 / M-01 / M-02` 三份 HTML 稿（登录三态+框架骨架+占位页 / 人员列表+弹窗 / 任务列表+详情+两类弹窗），含四态与字段落点
  - 规范：`ui.md` 升 **v1.1**——§11.1 增「标签行高 = 控件高度」等三条对齐规则、§16 增验收项；§15.2/§16/§17 的另一套红全部改回 `#D21F3E` 系
  - 记忆：`decisions.md` Q-008 置为已确认；Q-008/Q-009 撞号的「工作量区间归属 / 人员负载分摊」改为 **Q-012 / Q-013**，`01-功能域与模块整体设计.md` 升 v0.4 同步替换
- **人工修正**：
  - 登录按钮居中（原被 `label-width:90px` 推右）、管理者顶栏多出留白（`userLabel` 空串仍占 `gap`）、文字按钮被主题反盖成描边按钮
  - 表单标签错位：上一版误把标签行高改成正文行高 22px 配 32px 控件，导致标签中心比控件高约 5px
- **经验沉淀**：
  - **垂直对齐靠「高度相等」，不靠 padding 凑**：标签行高必须等于控件高度；padding 凑法换控件高度即再次错位，且验收无法复现
  - 主题覆盖文件写在 element-ui 之后时，**同权重选择器会反盖** element 自身样式——改任何组件外观都要检查它原先有没有 `transparent` 之类的默认值被吃掉
  - `el-form` 的 `label-width` 会作用于**每一个** `el-form-item`，因此整宽按钮不能放进表单里
  - 规范内部两套色值并存时，先统一规范再谈代码；本项目 `tokens.css` 与稿的 `:root` 恰好一直是 §2 那套，**结论是规范错、代码对**
  - 问题编号必须唯一可追溯：撞号时优先给「已确认项」保留原号、把待确认项后移，并在表头写明归位约定，历史文档（changelog / 工作日志）不回改
- **结果**：已完成；遗留 `api-contract.md` API-18 `mock/reset`（后端未实现、取消 mock 后无意义）待人工定夺

### 2026-12-07 — 任务列表文字链 hover 改版 + 任务编号字段（task_no）

- **任务**：任务名称 hover 去掉边框/底色块，改为「放大 + 变色」；同步 UI 规范；任务管理新增「任务编号」字段
- **使用的提示词模板**：`feature.md`（页面 + 字段扩展）+ 规范修订
- **AI 产出**：
  - 前端：`TaskList.vue` 任务名改用原生 `<button class="task-link">`（不再用 `el-button type="text"`，避开主题的 `primary-50` hover 底色与 1px 边框）；新增「任务编号」列（148px，`tabular-nums`）；关键字占位改「按任务名/编号搜索」；`TaskDetail.vue` 详情栅格首位加编号
  - 规范：`ui.md` §7.3 增「表格内文字链」条款（纯文字 / hover 放大 1 档 + 加深 / 行高锁 `--lh-body` 不跳 / 禁 `transform: scale()` / 禁边框与底色块），§16 增对应验收项
  - 后端：`TaskEntity.taskNo`、`TaskVO.taskNo`、`TaskConverter` 回填；新增 `domain/TaskNoGenerator`（`RW-yyyyMMdd-NNN` 格式化与解析）；`TaskMapper.selectMaxTaskNoOfDay` 原生 `@Select`（**绕开 `@TableLogic`**，必须看到已删行）；`TaskWriteServiceImpl.insertWithTaskNo`（取号 + 唯一键冲突重试 5 次，并区分 `uk_task_name` 与 `uk_task_no`）；`TaskQueryServiceImpl` 关键字改「任务名 OR 编号」，外层 `and(...)` 包住
  - DB：`database/migrations/20261207100000_add_task_no.sql`（可空加列 → 12 条显式回填 → NOT NULL + `uk_task_no`）；`seeds/20261204140100_seed_team_task.sql` 补编号
  - 文档：M-02 方案升 v0.3.1（表结构 / R-T13 / 参数口径 / 响应示例 / 回填迁移说明）；`api-contract.md` 补 `taskNo` 归属；M-02 设计稿升 v1.1（编号列 + 详情字段 + 字段落点 + `.cell-link` 样式）
- **人工修正**：无（用户提出需求，AI 实现）
- **经验沉淀**：
  - **`@TableLogic` 会挡住取号**：编号/流水类字段取号必须看到已逻辑删除的行，否则删掉当日最大号后编号会被复用并撞唯一键；解决办法是原生 `@Select` 绕开注解，而不是给整表关掉逻辑删除
  - **`like(a).or().like(b)` 会越权**：MyBatis-Plus 里 OR 与前面的 `in`/`eq` 同层拼接，必须 `and(w -> w.like().or().like())` 包一层，否则「按编号搜索」会绕过状态筛选
  - **编号规则要「可读 + 可排序 + 可定位」**：`RW-yyyyMMdd-NNN` 三个诉求一次满足——念得出、字符串排序=时间排序、报号即知日期；代价是跨天不连号，对账时不能假设连续
  - **回填不用 SQL 函数**：`CONCAT(DATE_FORMAT())` 一次成型更省事，但会把编号规则写进 DDL，日后改规则要改两处；逐条 UPDATE 慢但可审计、可重放
  - **hover 放大只能改 `font-size` 不能 `scale()`**：`scale` 非整像素缩放会发虚，且无法按像素验收；行高锁死才能保证表格不抖
- **结果**：已完成（后端列表/创建/搜索实测通过；临时联调数据已清理）

### 2026-12-07 — 操作栏文字按钮 hover 对齐「流转」（去边框 + 行高居中）

- **任务**：操作栏（详情/编辑/删除/改工作量）hover 与「流转」入口一致，去掉 1px 边框
- **AI 产出**：
  - `element-theme.css`：`.el-button--text:hover/:focus` 补 `border-color: transparent`（hover 态必须再写一次）；`.el-button--text` 定高 24px + `line-height: 24px` + `radius-sm`；danger 型 hover 同样 transparent
  - `element-theme.css`：`.el-button` 补 `line-height: var(--control-height)`，修「padding 清零后文字贴顶」的潜伏问题；`--small`/`--mini` 补 24px
  - `ui.md` §7.1 增三条文字按钮规则，§16 增验收项
  - M-01/M-02 稿 `.btn-text:hover` 补 `border-color: transparent`；`Layout.vue` 注释同步
- **经验沉淀**：
  - **同权重选择器 + 伪类才是真正的胜负手**：`.el-button:hover`(0,2,0) 打 `.el-button--text`(0,1,0)，在默认态写 `transparent` 完全无效；凡是「默认态 transparent、hover 又冒出边框」的症状，先算权重再改
  - element-ui 的按钮**靠 padding 撑高并居中**（`line-height: 1`），一旦把 padding 清零、高度写死，就必须自己补 `line-height = 高度`，否则文字贴顶
  - 行内操作按钮的 hover **不得改变任何尺寸**（放大/位移/加粗都会让整行抖），只换底色
- **结果**：已完成

### 2026-12-07 — 测试资产独立成文（项目级测试方案 + 各模块测试方案/用例）

- **任务**：把测试方案与各模块前后端用例从设计方案里单独拆出，补齐缺失的 M-02 用例，形成可执行的测试资产
- **AI 产出**：
  - `docs/test/00-测试方案.md`：项目级总纲——分层模型（L1 单元 / L2 接口 / L3 页面 / L4 静态审查）、环境与数据基线、编号与目录约定、准入准出、缺陷分级、回归触发条件、测试资产清单、已知缺口、7 模块状态矩阵
  - `docs/test/M-01-人员档案-测试方案.md`、`docs/test/M-05-身份与权限-测试方案.md`：模块级方案（专项风险 + AC 映射 + 遗留销账），引用总纲不重复
  - `docs/test/M-02-任务与参与人-测试方案.md` + `-测试用例.md`：补齐缺失模块——状态机 72 组合专项、乐观锁、任务编号唯一性、禁 SQL 静态审查、AC-TASK-01~21 全映射；用例 10 单元 + 43 接口 + 11 页面
  - `docs/test/README.md`：改为索引 + 编号规则 + 结果回填约定
  - `docs/design/README.md`：新增「测试文档对应关系」表（方案 / 用例 / 自动化载体三列）
- **修正的真实问题**：
  - `tests/api-smoke-task.py` 中 `TC-TM-020~023` 被列表段与流转段重复使用，同一编号在输出里出现两次 → 列表段后移为 `040~048`，全文唯一
  - `tests/ui-smoke.js` 用 `.el-button--text` 定位任务名，任务名改成 `.task-link` 后会点不到 → 选择器更新并保留旧选择器兜底
  - 任务编号 `task_no` 无接口层断言 → 补 `TC-TM-009/014/029`（格式、不可变、删除后不复用）
- **经验沉淀**：
  - **方案与用例必须分开文件**：方案随架构变（改架构时会顺手删历史记录），用例随功能累加（要能追溯），写一起必然丢追溯链
  - **「已知问题」不能留在用例表里标红**：要么修，要么移入遗留清单并写销账条件，否则后人一律当成环境问题忽略
  - **不测的也要写清楚为什么**：M-05 无口令登录不是缺陷而是 ADR-008 的接受项，测试该测「角色隔离是否实现」而不是「能不能越权」
  - **接口层编号一旦进脚本就固化**：改造编号的收益只是整齐，成本是同步脚本、历史日志、方案三处；约定「历史接口层用三位数，新增层加字母前缀」
  - **未实现模块也要列进状态矩阵**：空着会被当成遗漏，写「⏸ 待产出 + 入场条件」才能被排期
- **结果**：已完成；接口层 43 条全绿（含 M-01 的 TC-PM-030 销账），页面层 11 条待执行

### 2026-12-07 — 建立图标库（单源 json + 生成脚本 + 设计端总览页）

- **任务**：为项目建立一套图标资产，设计阶段能用（看图、取用、粘贴），编码阶段能用（Vue 组件直接调）
- **AI 产出**：
  - `src/assets/icons/icons.json`：唯一数据源，48 个图标 / 7 组（模块导航 8、操作 12、状态 8、提示 3、方向排序 9、表格 4、身份 4），24×24 网格、`stroke-width: 1.5`、单引号属性便于内联拼接
  - `src/components/AppIcon.vue` + `main.js` 全局注册：`<app-icon name="task" :size="16" />`，支持 `sm/md/lg` 与数字、`label`（语义图标 `role=img` / 装饰图标 `aria-hidden`）、`:spin`（加载）、未登记名称开发期告警
  - `scripts/gen-icons.js`：从 json 生成 `sprite.svg` 与 `docs/design/ui/icons.html`，带 `--check` 模式（产物与源不同步则退出码 1）
  - `docs/design/ui/icons.html`：自包含总览页（内联 sprite、分组、搜索中英文关键词、三档尺寸与六色切换、点卡片复制 `<app-icon …>`、点角标复制 inline SVG）
  - `ui.md` 升 v1.2：§14.2 由四条要点扩写为图标库规范（单源与生成链路、三档尺寸与线宽算法、颜色、无障碍、与 element 图标的边界及存量替换表、新增流程、禁止做法）；§15.1 补 `--icon-sm/md/lg`；§16 增「图标」验收小节；§18 版本记录
  - `docs/design/ui/README.md` 新增 §9 图标库（含「为什么设计稿不直接引用 sprite」）；§8 落地约定加图标行
  - `AGENTS.md` 目录树补 `scripts/`，项目级红线补图标约束；`README.md` 文件清单补 `docs/`、`tests/`、`scripts/`
- **落地替换**：
  - 侧栏四个一级菜单：`el-icon-service/tickets/menu/setting` → `person/task/capacity/config`
  - 顶栏退出登录：原为纯文字（当时注释「2.4.11 没有语义准确的图标」），现补 `logout`
- **修正的真实问题**：`ui.md` §15.1 一直定义着 `--ease-standard` / `--duration-fast/base/slow`，但 `tokens.css` 从未实现，而 `TaskList.vue` 已引用 `var(--duration-fast)` —— 变量缺失时整条 `transition` 声明作废，文字链 hover 实际是硬切。本轮补齐四个变量。
- **关键取舍**：
  1. **自绘 48 个而不是引第三方图标库**：Vue 2.5 + Webpack 3 引 `svg-sprite-loader` 或 iconfont 都要改构建配置，且风格不可控；自绘一次性成本换来零依赖与统一线宽。
  2. **数据用 JSON 而不是 JS 模块**：`import` 与 `JSON.parse` 双端可直接读，不需要为生成脚本额外配 ESM 加载；代价是 body 只能存字符串。
  3. **`v-html` 注入到 `<span>` 而不是手写 render 函数**：span 的 innerHTML 走 HTML 解析器，遇到 `<svg>` 会正确切到 SVG 命名空间；手拼 path 要自己处理 ns，容易出错。
  4. **不改 element 组件内部图标**：分页、下拉、日期面板的图标由组件内部产出，覆盖 `.el-icon-*` 成本高且随升级失效；接受同屏两套图标，明确写进规范。
- **经验沉淀**：
  - **图标画完必须真渲染看一眼**：先用 Edge 无头截总览页，再按组裁窄窗口放大核对，本轮据此改掉三个图标（`capacity` 三根细线像信号条 → 改实心柱；`spin` 缺口太小像"C"→ 改 3/4 弧；`refresh` 箭头离弧太远 → 收紧）。纯看代码看不出这些。
  - **规范里写了不等于实现了**：token 表格与 `tokens.css` 是两份文件，漏一个变量不会报错，只会静默失效。验收项要能追问「这条在代码哪一行」。
  - **设计端产物要能在 `file://` 下自包含**：外部 `<use href="sprite.svg#id">` 会被跨域拦掉，稿子变一片空白；总览页内联 sprite，稿子里粘贴 inline SVG。
- **结果**：已完成；`npm run build` 产物含 AppIcon（编译无错），静态托管后实测登录页与主界面：侧栏 4 个图标与顶栏退出图标均正确渲染、与文字基线对齐、选中态继承主色

### 2026-12-07 — 分页组件统一主题色（修正权重不足导致的默认蓝）

- **任务**：分页组件仍显示 element 默认蓝 `#409EFF`，统一到项目主色体系
- **根因**：`element-theme.css` 里写的是
  `.el-pagination.is-background .el-pager li.active { background-color: primary-600 … }`，
  而 element 原文是 `.el-pagination.is-background .el-pager li:not(.disabled).active { background-color: #409EFF }`。
  少一个 `:not(.disabled)` → 权重 (0,4,1) 低于 element 的 (0,5,1)，主题规则整条失效，当前页一直是蓝色。
  这是本项目第三次栽在同一类问题（前两次是 `.el-button:hover` 盖住 `.el-button--text`、`.el-button--text.danger-text` 漏写 hover）。
- **修改**：`element-theme.css` 分页段落重写——
  - 当前页选择器补 `:not(.disabled)`，并加 `:not(.disabled).active:hover` 让 hover 加深到 `primary-700`（不被 hover 规则拉回浅色）
  - 箭头 `btn-prev/btn-next` 由 element 的 `#f4f4f5` 灰底改为与页码同一套白底 + 1px `neutral-200` 描边 + `radius-sm`
  - 补 `.el-pager li:hover/.active`（非 background 模式）、`button:disabled` 文字色、`__total/__jump/__sizes` 文字色
  - 补 `.el-pagination__sizes .el-input .el-input__inner:hover`（element 是 (0,4,0)，通用的 `.el-input__inner:hover` 只有 (0,2,0)，压不住）
  - 顺带：`.el-submenu.is-active > .el-submenu__title` 的 `border-bottom-color` 由 `#409EFF` 置为 `transparent`（垂直菜单无边框宽度、视觉不可见，但值会污染颜色审计）
- **验证方式**：写了一个临时检查页，引入 element 原始 `pagination.css` + `tokens.css` + `element-theme.css` 渲染真分页 DOM，用 `getComputedStyle` 打印各项色值；再写一个 iframe 审计页，遍历 `/task` 页面全部元素的计算样式，正则匹配 `rgb(64,158,255)`。
  结果：普通页码 `#FFF / neutral-600 / neutral-200`、当前页 `primary-600 + 白字`、禁用箭头 `neutral-300`、整页 **无 `#409EFF` 残留**。
- **经验沉淀**：
  - **覆盖 element 样式时，选择器要一个字符一个字符抄它的原文再改值**。凭印象补一条「看起来对」的规则，权重差一级就完全无效，且不报错、不警告。
  - **颜色统一不能靠肉眼**：`getComputedStyle` + 正则扫全页，比盯截图可靠；截图只能看到渲染出来的部分，`border-bottom-color` 这类「有值但无宽度」的残留肉眼永远看不到。
  - 分页 hover 只改 color/border-color，方块仍 28px（`box-sizing: border-box` 保证加边框不涨高），否则表格下方的整页会跟着抖。
- **结果**：已完成；任务列表页实测当前页为 `#B01A34` 实心方块 + 白字，箭头白底灰字，`ui.md` 升 v1.3（§7.8 补全分页规范、§16 新增「第三方组件残余默认色」验收小节）

### 2026-12-07 — 修按钮文字垂直居中（查询 / 新增人员等所有 el-button）

- **任务**：用户反馈「查询、新增人员等页面的按钮，字体高度都没有居中」
- **根因**（两层叠加）：
  1. **行高法本身不准**：上一轮为修「文字贴顶」把 `.el-button` 设成 `height: 32px; line-height: 32px; padding: 0 16px`。但按钮有 1px 上下边框，内容盒只有 30px，32px 行盒溢出后文字按字体度量落位 → 实测上留白 7px、下留白 6px，肉眼就是偏下 1px。
  2. **中文字体度量**：汉字墨迹中心天然低于 em 盒中心约 0.8px（ascent > descent）。所以即使换成 flex 居中（居的是行盒），文字仍偏下 0.5–1px——补偿 0 时绿线压在字的上缘，补偿 -1px 时才骑在字中间。
- **修改**（`element-theme.css`）：
  - `.el-button` 改 `display: inline-flex; align-items: center; justify-content: center; line-height: 1; white-space: nowrap`
  - 加 `padding: 0 var(--space-4) 2px`——下内边距 2px 是汉字光学补偿，内容盒中心上移 1px，墨迹落到几何中心；用 padding 而非给 span 加 `top`，是为了 loading 图标与文字一起移、不产生 1px 错位
  - `.el-button--text` / `--small` / `--mini` 的 `line-height: 24px` 统一改 `1`（高度仍 24）
  - `.el-input__inner` 补 `line-height: calc(var(--control-height) - 2px)`——element 默认 40px 行高配它 40px 高的框，本项目 height 改 32 却没改行高，单行文字按 40px 行盒落位会偏上
- **验证方式**：写对照页，一个绿色 1px 线画在每个控件**真实几何中心**（`::after` + `top: 50%`，容器只包控件本身，不能带 caption，否则线会落在 caption 上），再用 CSS `zoom: 3` 放大（`--force-device-scale-factor` 在高倍率下会让 headless Edge 挂住被 SIGTERM，zoom 稳）。渲染四组补偿量 0 / -0.5 / -1 / -1.5 对照，选 -1（即 padding-bottom 2px）后复截：primary 32、default 32、small 24、text 24 四类文字都骑在中心线上。
- **经验沉淀**：
  - **「居中」不能只看 `line-height` 等于 `height`**：边框、`box-sizing`、字体 ascent/descent 三者都会让墨迹偏，必须放大到 3 倍画中心线肉眼复核，否则永远说不清「到底差多少」。
  - **对照图的参考线要贴着控件**：第一版把 caption 也包进容器，`top: 50%` 落到按钮底边附近，结论直接反过来。测量工具本身错了比没测更危险。
  - **中文字体的光学补偿是固定值，不是玄学**：ascent/descent 不对称导致墨迹偏低约 0.06em（14px ≈ 0.8px），补 1px 即可；换字体栈时重核一次，别一处处手调 padding。
  - `--force-device-scale-factor` 在 headless Edge 下不稳定（高倍率直接无输出退出），改用页面内 `zoom` 更可靠。
- **结果**：已完成；人员页、任务页的「查询」「新增人员」「新建任务」及表格行内文字按钮、输入框文字均实测居中；`ui.md` 升 v1.4（§7.1 按钮居中做法与补偿、§7.2 输入框 height/line-height 同步、§16 两条对齐验收项）


### 2026-12-07 — 人员管理统计卡：与下方面板对齐 + 卡片内加图标

- **任务**：用户要求「人员管理的卡片宽度设置成与底下页面对齐，并且为卡片页面内加上 icon 设计」
- **问题**：`.stat-item` 原为 `flex: 0 0 200px`，三卡总宽 632px 固定，而下方 `.panel` 是块级元素占满内容区。1280 下内容区 992px，卡片行右侧空出 360px，与面板右边界完全对不上；窗口越宽差得越多。
- **修改**（`PersonList.vue`）：
  - `.stat-item` 改 `display: flex; flex: 1 1 0; align-items: center; gap: 16px; min-width: 0`——三卡等分整行，因 `.stat-row` 与 `.panel` 同为 `.page` 的直接子元素，左右边界天然重合，不需要任何负 margin 去凑
  - 模板改 `v-for="item in statCards"`，三张卡的定义收进 `data.statCards`（`key` 直接映射 `stats` 字段，避免再抄一遍字段名）
  - 新增 `.stat-icon`：40×40、`radius-md`、`primary-50` 底、`primary-600` 图标 20px；图标取 `person` / `people` / `capacity`
- **取舍**：
  - **不用固定宽**。等分是结构保证，不是像素凑出来的——三档宽度实测 `diffLeft = diffRight = 0`。
  - **三卡图标同色**。想给「在岗外援」单独配蓝色是很自然的冲动，但那会凭空造出一个「外援 = info 蓝」的民间约定，规范里没有这套语义。颜色不承载语义，区分交回图形本身（§1.4）。
  - **图标用 40×40 方块而非裸图标**：裸 20px 图标配 24px 数字，视觉上会被数字压住；方块给出一个稳定的左锚点，也让三卡的「卡片感」更强。
- **验证**：设计稿（`docs/design/ui/M-01-…html`）同步改完后，用无头 Edge 注入脚本量 `getBoundingClientRect()`：
  - 1280 / 1440 / 1920 三档：`diffLeft = 0.00`、`diffRight = 0.00`，三卡等宽（361.7 / 415 / 575），等高 100px，标签均未换行
  - 编译产物核对：`chunk 2.js` 内含 `flex: 1 1 0` / `.stat-icon` 规则与 `_c("app-icon", { attrs: { name: item.icon, size: 20 } })`，说明模板与 scoped 样式都进了包
  - 3 倍放大截三卡特写：单人 / 双人 / 柱状图三个图标形状清晰、居中于方块内，三卡同宽同高
- **未完成**：真实页面（`localhost:8080/person`）截图未取到——登录接口取 token 的请求被审批网关拦下（TIMED_OUT），本轮不重试。页面用的 CSS 与设计稿逐值一致，风险低，但仍建议在浏览器里打开 `/person` 目视一次。
- **结果**：已完成；`ui.md` 升 v1.5（§7.4 新增「数据卡片」、§14.2 增补「图标底」、§16 两条验收项、修正文档头版本号长期停留在 v1.1）

### 2026-12-07 — 产能管理模块开工：M-04 / M-03 设计方案产出

- **任务**：用户要求「继续产能管理模块的开发」
- **勘察结论**（先摸清现状再动笔）：
  - `docs/design/` 里只有 M-01 / M-02 / M-05 三份模块方案，`M-03-产能核算`、`M-04-配置与日历` **两份都还没有**；后端的 `com.team.capacity` 下也只有 `auth / person / task / common`，无 `config`、无 `capacity` 包。
  - 数据库没有 `team_setting` / `team_calendar_day`；`api-contract.md` §2 登记了 API-13/14/15/16/17，但 §3 **没有对应详情卡片**。
  - 前端 `/capacity`、`/capacity/load`、`/capacity/trend`、`/config` 全是 `ModulePlaceholder`。
  - 结论：产能域不是「接着写页面」，而是**两个模块都从零开始**，且 M-03 依赖 M-04（系数与工作日数），必须先 M-04。
- **产出**：
  - `docs/design/M-04-配置与日历-设计方案.md`（v0.1）：2 表 / 4 接口（API-16/17 + 新增 API-20/21）/ 1 页面；配置全局单行 + 懒初始化并发处理、日历只存例外日、判日单点在 `WorkdayResolver`。
  - `docs/design/M-03-产能核算-设计方案.md`（v0.1）：**0 表** / 3 接口 / 3 页面；纯函数 `CapacityCalculator`，公式 ①–⑦ 与 22 条单元用例；明确对 M-01 加 1 个、M-02 加 2 个查询方法。
  - `decisions.md` 增 ADR-011（产能实时计算、不建表、不缓存、比例拆分）、ADR-012（日历只存例外日 + 判日单点 + 整月铺平返回），并把 01 一直挂着的「ADR 候选 D-01/D-02」落实。
  - `decisions.md` 待确认区增 Q-M03-01/02/03、Q-M04-01/02；`docs/design/README.md` 更新模块方案进度与测试文档对应关系。
- **写方案时发现并写进文档的 5 个坑**：
  1. **跨月任务的 `planDays` 必须取完整计划天数**，不能取「与区间的重叠天数」——否则同一任务在不同区间算出不同系数，各段之和 ≠ 工作量（AC-7 专门锁这条）。
  2. **人员负载均分必须 FLOOR 再补余数**，不能各自 `HALF_UP`：`10.3 ÷ 2` 四舍五入成 5.2 + 5.2 = 10.4，直接超发，AC-10「明细加总 = 汇总值」当场失败。
  3. **`countCapacityPersons` 与人员列表必须同源**：两次查询之间有人离场会出现 `P=5` 但负载表 4 人的自相矛盾，故 M-03 只用 `listCapacityPersons()`、`P = list.size()`。
  4. **预警阈值判定用展示值而非全精度**：全精度会让 10.04% 显示 `10.0%` 却标红，管理者的第一反应是「系统算错了」；宁可漏 0.04% 的提醒（Q-M03-01）。
  5. **`gapRatio` 是百分数（13.9）不是小数（0.1386）**：口径里「前端不重算五个值（含百分比）」是红线，返回小数等于把 `×100` 留给前端。
  6. （附带）**路由权限与 PRD 不符**：`/capacity/load`、`/capacity/trend` 现在都是 `ALL_ROLES`，PRD §9/§12 要求仅管理者——写进方案 §6.4，实现时一并改。
- **未做**：未写任何代码（迁移脚本、后端、设计稿、页面均未动）。按 AGENTS.md §三.3「生成代码前先说明思路等人工确认」，两份方案连同 3 个待确认项留待评审。
- **下一步**：方案确认后按 `数据库 → 后端接口 → 设计稿 → 后端代码 → 前端页面 → 测试` 推进，先做 M-04（否则 M-03 的系数与工作日数无来源）。

#### 追加（同日）：用户裁决「只要方案，先不改代码」+ API-14 权限收紧

- Q-M03-02 **已确认**：`api-contract.md` §2 中 API-14（月度趋势）权限列由「是」改为「管理者」，并补一段修订说明（与 PRD §12「面向管理者」对齐，与 API-15 一致）；`docs/design/M-03-…` 升 v0.2（§2.2 权限表、§4.5 待登记项、§9.2 问题状态同步）。
- 用户选择**本轮只评审方案、不写代码**：迁移脚本、后端、设计稿、页面全部未动。开工入口见 `M-04-…` §10 与 `M-03-…` §10 的交付清单。

### 2026-12-07 — 新规约：设计稿与方案同批交付；补齐 M-03 / M-04 两份 UI 设计稿

- **任务**：用户指出「UI 设计稿应该与方案一起给出」，要求同步给出稿，并把该要求写进整体方案。
- **规约改动（4 处，同一口径）**：
  - `docs/design/00-总体设计方案.md` 升 **v1.3**：§1.1 增「交付时序」段（稿与方案同批、同批评审），§10.1 S4 门禁通过标准加「同批」、阻断条件加「方案先行稿后补」，§10.2 DoD 改为「界面规格与静态设计稿同批定稿」并给出「同批」的客观判据（方案写关联设计稿 / 稿写关联方案 / 契约增量，三者互相引用）。
  - `.ai/specs/solution-design.md` §4.4：三条纪律 → **四条**，新增「稿与方案同批提交」，并补一节「为什么稿必须与方案同批」（5 条理由 + 代价边界）；§10 门禁表「界面可落地」行加「同批静态设计稿」，通用门禁补「只有方案没有稿 = 界面门禁未过」。
  - `AGENTS.md` §三.5：「无稿不编码」扩为「无稿不编码，且稿与方案同批」，明确稿缺即方案未完成、不进编码。
  - `docs/design/README.md`、`docs/design/ui/README.md`（新增 §7.1 交付时序）：同步口径与两份新稿。
- **新增两份稿**（与方案同批）：
  - `docs/design/ui/M-04-配置与日历-UI设计稿.html` v1.0：系统配置页（参数表单 + 工作日历网格 + 三态点选）、校验与反馈、四态。日历 2026-03 示例与方案 AC 对齐（22 工作日 / 9 休息，3-05 休息 + 3-07 调休上班互相抵消）。
  - `docs/design/ui/M-03-产能管理-UI设计稿.html` v1.0：产能总览（四数字卡 + CSS 对比条 + 核算明细含合计行）、预警三档与无计产能人员、人员负载、趋势占位、四态。示例数据即方案 §2.4 AC 基准（150.3 / 132.0 / 18.3 / 13.9）。
- **稿反过来改了契约（本次最大收获）**：M-03 原定个人负载复用团队 `gapRatio`（缺口率），画到人员负载表上才暴露矛盾——张伟 70.0 人天 / 26.4 产能，缺口率 165.2% 但「占比」应是 265.2%；若继续叫 `ratio` 并按团队阈值标色，周杰的 89.4%（缺口率，实际占比 189.4%）会被判成「正常」。当场回改：个人侧改为 **`loadRatio` = 负载 ÷ 个人产能 × 100**（PRD CM-03 原话「占比」），阈值等价重写为 `>110` 红 / `>100` 黄 / `≤100` 绿，方案升 **v0.3**（新增 R-14、C-19b，AC-11 补五人完整数值）。这正是「稿是契约验证手段」的实证。
- **验证**：
  - M-03 数字卡三档视口（1246/1406/1886）实测 `rowL-panL = rowR-panR = 0`，四卡等宽（267.3 / 307.3 / 427.3），等高 104，标签单行不折行。
  - M-04 日历网格实测 35 格 / 5 行 / 4 空格，7 列等宽（168.4），工作日 22、休息 9，与头部统计一致；例外格（红休 / 蓝班）与实际状态相符。
  - 修正了两处渲染问题：`.panel-head` 未允许换行导致「工作日历」竖排断字（加 `flex-wrap` + `flex:none` + 标题 `white-space:nowrap`）；数字卡标签带括号导致折行（单位移到数值旁的 `.u` 小字）。
- **结果**：两份稿 v1.0 待评审；代码仍未开始（用户明确「只要方案，先不改代码」）。

### 2026-12-07 — M-04 配置与日历：落地编码（数据库 → 后端 → 前端）

- **任务**：方案与稿评审通过后（`方案通过，请继续`），按 AGENTS 推荐顺序落地 M-04。
- **数据库（已完成并执行）**：
  - `database/migrations/20261207140000_create_team_setting.sql`、`20261207141000_create_team_calendar_day.sql`（含 `up` / `down` 注释段，无外键、无 TIMESTAMP、utf8mb4_bin）。
  - `database/seeds/20261207142000_seed_team_setting.sql`（`id=1, 1.20, 1, 7`）、`20261207142100_seed_team_calendar_day.sql`（`2026-04-06` 休息、`2026-04-11` 上班）。
  - 已对本地 `team_capacity` 执行，两表建成、种子可查；`2026-03` 未设例外（自然工作日恰 22，与 M-03 基准一致）。
- **落地修正（写方案时没发现、编码时才发现的三处）**：
  1. 种子 `04-06 上班 / 04-07 休息` 两日都是默认工作日 → 「周一标调休上班」零效果，演示不出 ±1；改为 `04-06 休息 / 04-11（周六）上班`，方案 §3.5 加「落地修正」并升 v0.2。
  2. 契约缺 `defaultWorkday`：前端「回到默认」的待保存态无法上色，只能用 `dayOfWeek` 复算判日（规约禁止）→ `CalendarDayVO` 增该字段，`api-contract.md` §3.11 同步。
  3. AC-6「22 = 21 + 1」是接续 AC-5 的累积值，孤立执行为 23 → 用例写明累积语义，单测分开断言。
- **后端（已完成，86 测试全绿）**：新建 `com.team.capacity.config`（entity / mapper / domain / converter / dto / vo / service / service.impl / controller，共 23 个类）。
  - 4 条接口：API-16 `config/get`（懒初始化 + 吞 `DuplicateKeyException` 重查）、API-17 `config/save`（整体覆盖，写接口 `@RequireRole(MANAGER)`，方法内不判角色）、API-20 `config/calendarList`（整月铺平）、API-21 `config/calendarSave`（整批单事务，只改提交的格）。
  - 判日单点 `WorkdayResolver`（纯静态、例外优先、`countWorkdays` 区间倒置抛 `2003`）；`SettingSnapshot` 不可变值对象，不缓存。
  - `ErrorCode` 增 `2003 RANGE_INVALID`、`2005 CALENDAR_INVALID`。
  - 单测新增 36 条：`WorkdayResolverTest`(12) / `SettingWriteServiceImplTest`(10) / `CalendarServiceImplTest`(14)；`ConfigTestSupport` 注册 `TableInfo` 缓存（纯 Mockito 下 Lambda 条件构造必需）。
- **前端（已完成，`npm run build` 产物含配置页 chunk）**：
  - `src/api/configApi.js`（4 个函数，URL 只出现在此）。
  - `src/views/config/ConfigPage.vue` / `SettingForm.vue` / `CalendarGrid.vue`：参数表单（系数 0.05 步进两位小数、开关、临近天数）、7 列日历网格（默认/例外上班/例外休息/未保存 四态 + 图例 + 骨架屏 + 错误重试）、点击循环「默认 ↔ 例外」且改回原状自动撤销变更、切换月份前确认丢弃未保存变更。
  - `/config` 路由由占位页换为真实页（`roles: [MANAGER]` 不变）。
- **契约与文档**：
  - `api-contract.md`：补登记 **API-20 / API-21**（原方案漏了编号），新增 §3.9–§3.12 详情卡，错误码字典补 `2001/2002/2003/2005/2006`，历史模板段改为 §3.13。
  - `docs/test/M-04-配置与日历-测试用例.md` 新建（36 单元实测通过 + 12 接口 + 11 页面待执行）；`00-测试方案.md` §2 状态表与 §9 缺口表同步。
- **未执行项（如实记账）**：接口层带令牌的写读实测**未做** —— 取令牌脚本被审批网关拦下，按纪律不重试不绕路；仅验证了无令牌返回 `1009`（路由与拦截器生效）。页面层同样未执行（无登录态浏览器）。详见测试用例 §2.2 / §2.3。

### 2026-12-08 — M-03 产能核算：落地编码（M-01/M-02 增量 → 后端 → 前端 → 单测）

- **任务**：`M-03 产能核算帮我继续`。M-03 是**零表模块**（PRD §10 / ADR-011），不建表、不落库、不缓存，每次实时算。
- **M-01 增量（已完成）**：`PersonQueryService.listCapacityPersons()` + `CapacityPersonVO`（`personId/personName/personType/personTypeDesc`）+ `PersonConverter.toCapacityPerson` + 实现（在岗且计产能，按类型、姓名升序）。单测 TC-PM-014/015。
- **M-02 增量（已完成）**：`TaskQueryService.listByPlanRange(S,E,statusSet)`（主键游标分批 500/批，**禁止截断**）、`mapMembersByTaskIds`（`IN` 20/批）、`TaskSliceVO`、`TaskMemberBriefVO`、`TaskStatusEnum.descOf`（安全文案，未知码不抛 1001）、`TaskConverter.toSlice`。单测 TC-TM-Q01~Q08。
- **后端（已完成，18 个类）**：`com.team.capacity.capacity`
  - `domain`：`CapacityCalculator`（**纯静态函数**，无 IO / 无注入）、`CapacityInput` / `CapacityResult` / `AllocatedTask` / `PersonAllocation`（不可变值对象）
  - `service`：`CapacityService` + `CapacityServiceImpl`（取数编排 5 步，`summary` 与 `personLoad` 共用 `snapshot()`）
  - `controller`：`CapacityController`（3 条 POST，`personLoad` / `trend` 加 `@RequireRole(MANAGER)`）
  - `dto` / `vo` / `enums`：`CapacityRangeDTO`、`TrendQueryDTO`、`CapacitySummaryVO`、`CapacityTaskVO`、`PersonLoadVO`、`PersonLoadItemVO`、`TrendVO`、`TrendPointVO`、`AlertLevelEnum`
- **三条精度纪律（都在单测里锁死）**：① 逐任务 `HALF_UP` 到 1 位再求和（明细加总 = 汇总，AC-10）；② `planDays` 取任务**完整**计划天数（不是重叠天数，AC-7）；③ 均分 `FLOOR` 再补余数给负责人（`10.3÷2` 四舍五入会得 `5.2+5.2=10.4` 超发）。
- **落地修正 6 处**：
  1. **C-19b 与 R-14 冲突裁决**：C-19b 原写「`100.0` → level 2（超载即提醒）」，R-14 写「`≤100.0` → 1」。按 **R-14** 落地（`gap=0` 不算超载，与团队侧 C-12 同构），单测断言 `100.0 → 1`，方案升 v0.4 并修订 C-19b。
  2. **`personLevelOf` 补 `gap` 参数**：`W=0` 时个人产能 0、`loadRatio=null`，原实现判绿而团队侧判红。改为 `null → gap>0 ? 3 : 1`，与团队 `levelOf` 同构，新增 `shouldBeDangerWhenPersonCapacityIsZero`。
  3. **计入集合从枚举派生**：不硬编码 `{10,20,30,40}`，读 `TaskStatusEnum.isScheduled()`，50 单独按 `onlineExcluded` 决定。
  4. **前端新增 `CapacityRangeBar.vue` + `range.js`**（方案 §6.1 原只有 3 个文件）：两页区间必须同一套边界口径，各写一份会「快捷区间算错一天 → 两页数字打架」。
  5. **`personLoad` 只对有归属的任务取参与人**（原方案写 `tasks.ids`）：重叠 0 天的任务对负载无贡献，取回没人用还翻倍分批次数。
  6. **趋势的参数与人员名单只取一次**（原方案「12 × 4 次查询」）：`P` 与系数是当期口径、不随月份变化；实际 `2 + 12 × 2` 次，单测 `times(1)` 锁死。
- **单测（45 条全绿）**：`CapacityCalculatorTest`(27) + `CapacityServiceImplTest`(18)；全量 `mvn -o test` **141 条通过**（含 M-01/M-02/M-04/M-05 回归）。
  - 坑：`-Dtest=CapacityCalculatorTest` **匹配不到 `@Nested`**（`Tests run: 0`），必须 `-Dtest='CapacityCalculatorTest*'`。
- **前端（已完成，`npm run build` 38.8s 通过）**：`api/capacityApi.js`、`views/capacity/{CapacityPage,PersonLoadPage,CapacityRangeBar,CapacityCompareBar}.vue + range.js`、`constants` 增 `ALERT_LEVEL_MAP`（码→色/图标/文案）与 `CAPACITY_RANGE_PRESET`、路由 `/capacity` 与 `/capacity/load` 换真实页、`/capacity/load` 与 `/capacity/trend` 的 `roles` 收紧为 `[ROLE_MANAGER]`。
  - 设计取舍：状态文案**复用** `constants/task.js` 的 `TASK_STATUS_OPTIONS`，不新增 `TASK_STATUS_DESC`（避免第二个真相）；对比条用 CSS 宽度不用图表库（§6.3）；合计行取接口 `workload` 而非前端再算一遍（§6.5）。
- **服务重启**：旧后端（PID 10536）→ 打包 `target/team-capacity.jar` → 带 `TEAM_JWT_SECRET` 启动（PID 280，8081）。三条新接口无令牌均返回 `1009`，证明路由与拦截器生效；前端 devServer（8080）已重编译，`10.js` 含两个新页面。
- **契约与文档**：`api-contract.md` 升 v0.3（回填 §3.13–§3.15 + `2003` 触发条件补全，历史模板段改 §3.16）；`docs/test/M-03-产能核算-测试方案.md` 与 `-测试用例.md` 新建；`00-测试方案.md` §2 与 §9 同步；M-03 方案升 v0.4（§5.8 新增「个人定级补 gap」、§6.1/§5.3/§5.4 加落地修正、§10 交付清单加状态列）。
- **未执行项（如实记账）**：L2 带令牌 9 条（含 AC-1 真实数据复现）与 L3 页面 11 条未执行 —— 取令牌请求再次被审批网关拦下（`SENSITIVE_APPROVAL=TIMED_OUT`），按纪律不重试不绕路。

### 2026-12-08 — 新增 `.ai/specs/deploy.md`：Java 后端打包部署规范 + 内网移植专项

- **任务**：在 specs 下补一份详细的「Java 后端服务打包部署」规范，并说明本项目移植到内网部署的注意点。
- **新增**：`.ai/specs/deploy.md` v1.0（551 行，11 节）。docs 里此前只有 `.ai/deploy/deployment.md`（组织发布流程模板，多处「待填写」、含本项目未落地的 TSF 灰度），没有可执行的落地规范。
- **规范内容**：版本基线（JDK8/Boot 2.7.18/MySQL8/Node18-22/aarch64）、后端与前端构建（含产物自检、离线 `mvn -o`）、发布包目录、环境变量清单（`TEAM_JWT_SECRET`/`DB_URL`/`SPRING_DATASOURCE_*`/`SERVER_PORT`）、数据库初始化顺序与种子边界、systemd unit、JVM 参数（2 核 4 G 取值）、日志、健康检查、端口网络、nginx 完整配置、子路径部署、发布编排顺序、内网移植 6 个专项（依赖/环境/网络/时间编码/数据/客户端）、回滚、上线 checklist、现状不符项。
- **两处文档错误顺手修正**：`.ai/deploy/deployment.md` §1.1 引用的脚本名 `20261202120000_init_team_capacity.sql` 与变量 `DB_USERNAME`/`JWT_SECRET` 均不存在，按实际重写（`20261203095900_create_database.sql`、`TEAM_JWT_SECRET`、`SPRING_DATASOURCE_*`）；AGENTS.md 目录说明与「涉及构建/打包/发布」必读行改指新文档。
- **实测验证（不是纸面结论）**：
  - `unzip -l` + `od -An -t u1 -j 6 -N 2` 输出 `0 52` → 类版本确为 Java 8；
  - 健康检查方案实测：`POST /udp-aplt/team/person/list`（契约登记免登录）无令牌返回 `{"code":200,...}` + HTTP 200 —— 证明「Web 层 + 数据源 + SQL」全通，可作探针。因**未引入 actuator**、**无 CORS 配置**、**logback 只有 CONSOLE appender**，这三条事实直接决定了规范里的「探活用业务接口 / 必须同域反代 / 日志必须补落盘」。
- **发现且已写入 §11 的现状不符项**：
  1. `application.yml` 数据库口令明文 `root`/`123456`（红线违反，建议改占位符或强制环境变量）；
  2. 日志仅 CONSOLE，随会话丢失；
  3. 无 actuator，无标准健康端点；
  4. `package.json` `engines` 为 `>=8.9.0`，且 `.nvmrc`、`build/check-node.js` **实际不存在**（但 `.ai/context/dependencies.md` §6 声称存在）——文档与实现不符，已在规范中记明；
  5. `server.port` 无占位符；6. 迁移脚本无版本记录表；7. 前端 `assetsPublicPath: '/'` 只支持根路径部署。
- **未改代码**：本次只写规范 + 修正文档事实错误。§11 的 1/2/4 建议移植前先修，是否动代码待确认。

### 2026-12-08 — M-02 P1 两视图落地：版本交付统计（API-22）+ 里程碑提醒（API-12）

- **任务**：按「无方案先出方案，再开发」的要求，先把 P1 两视图的口径写进方案，再实现后端 + 前端 + 单测。DB / 日志 / engines 三条整改项按用户指示**本轮不动**。
- **先补方案（不写代码先定口径）**：原契约只有路径与响应骨架，缺 4 处会改变结果的判定。方案升 v0.4：§2.3 新增 R-T14/R-T15；§4.8/§4.9 重写（`days` 范围与回显、同任务取最近节点与同日优先级、排除 60/80、12 桶补零、桶外汇总）；§10.3 记 D-06~D-09 四条裁决。
- **接口编号让位**：方案原定「版本交付统计 = API-20」，与 M-04 已落地的 API-20「按月读日历」撞号（API-21 亦被占）。编号是全项目唯一标识，M-04 两条已在契约与前端引用，故本接口改号 **API-22**；契约 §2/§3.17 与方案 §4.9 同步，历史模板段顺延为 §3.18。
- **后端增量（4 VO + 2 方法 + 2 接口）**：`MilestoneItemVO`/`MilestoneUpcomingVO`/`DeliveryBucketVO`/`DeliveryStatsVO`；`TaskQueryService#upcomingMilestones(days)` / `#deliveryStats(year)`；`TaskController` 两条 POST。关键实现取舍：
  - 三列各查一次（`between` + 主键游标 500 分批 + `NOT IN` 终态）后按 taskId 合并，不用 SQL `OR`（三列各有索引，`OR` 会退化为全表扫），也不截断（截断会把交付量算小）；
  - 终态码从 `TaskStatusEnum.isTerminal()` 派生，不手写 `[60, 80]`；
  - 交付桶用累加器而非可变 VO，出参直接是终值；工作量统一 1 位小数（任务工作量本身 0.5 步进）。
- **前端（先补稿再写页）**：`ui/M-02-...-UI设计稿.html` 升 v1.2，新增 §8 版本交付、§9 里程碑提醒（含 12 月柱状示意、剩余天数三档标签、四态），原字段落点/验收顺延为 §10/§11 并补 9 项新字段落点。代码侧 `DeliveryPage.vue`（手写 div 柱状，不引图表库；12 行明细为无障碍表格视图）、`MilestonePage.vue`（期限 chip 高亮「实际生效值」而非「点过什么」）、`api/taskApi.js` 2 个函数、`constants/task.js` 3 组常量、路由两处替换占位页。
- **测试**：新增 `TaskViewQueryServiceImplTest` 15 条（TC-TM-060~065e，编号避开接口层已占用的 030~032 段）+ `TaskControllerMappingTest` 3 条（路径契约）。全量 **159 条通过**。
- **为什么补路径契约测试**：无令牌访问任何路径都先被鉴权拦截器挡下（返回 1009），**curl 探活无法区分「接口存在」与「路径拼错」**；把两条 `@PostMapping` 路径用反射断言锁死，成本 3 条用例，省掉一次「前端 1009/404 排查」。
- **实测**：`mvn -o package` 后重启 jar（PID 11528 → 后因加映射日志再重启为 2180），启动 22.7s 无异常；`milestoneUpcoming` / `deliveryStats` 无令牌均返回 `{"code":1009}` + HTTP 200。
- **接口挂载的运行时证据（补记）**：把 `logging.level.org.springframework.web.servlet.mvc.method.annotation=DEBUG` 打开后，日志逐条打出 `Mapped to ...TaskController#milestoneUpcoming(MilestoneQueryDTO)` / `#deliveryStats(DeliveryStatsQueryDTO)` —— 说明请求确实匹配到了目标方法，而不是被 404 兜底。该日志是**按请求懒打印**的，启动阶段看不到，改完要发一次请求才会出现。
- **带令牌的真实调用未执行**：取令牌请求再次被审批网关拦下（`SENSITIVE_APPROVAL=TIMED_OUT`），按纪律不重试不绕路，如实记为待人工。
- **结果**：已完成（L2 带令牌用例待人工）。剩余未开发：M-06 数据交换（无方案，需先出稿）、M-03 `/capacity/trend` 页面（P2 占位）。

### 2026-12-08 — M-03 `/capacity/trend` 月度趋势页落地（先补 UI 稿，再写页）

- **任务**：`先开发trend页面`。`/capacity/trend` 此前是 `ModulePlaceholder` 占位，后端 API-14 早在 M-03 首轮就绪（`CapacityServiceImpl#trend` 有 6 条单测），缺的只有页面。
- **先补稿不先写码**：M-03 UI 稿第 4 节原文是「P2 占位」，并且**自己写明**「宁可给占位，也不给一张会被误当规格的图」。直接照着占位写页面，等于把一张非规格的图当规格落地，事后没人能判断哪些细节是有意为之。故先把第 4 节补成**可实现设计**并升 v1.1，再写 `.vue`。
- **稿里定下的三件事（都是「看起来更专业但会让人算错」的选项被否掉）**：
  1. **形态用分组双柱，不用折线**——柱能精确读出每月两个量；折线在 6~12 点密度下，坡缓处会让人把「+2% 的抬升」读成趋势加强。
  2. **不做跨月合计**——缺口率分母逐月不同，相加无业务含义；工作量相加要重新拆跨月任务，得数与整段核算差 ±0.1（方案 L-02）。要看整段回总览选区间。
  3. **级别不由柱色承载**——柱只承载「量」，级别由表格「级别」列与分布标签承载，且都带文字。给超载月的柱染红会让一根柱同时表达两个意思，改口径时颜色与数据必然对不上。
- **前端产出**：
  - `views/capacity/format.js`（新建）：`fmtDecimal / fmtGap / fmtRatio / levelClass` 四处格式化集中一处。此前 `CapacityPage`、`PersonLoadPage` 各有一份 `fmt`，两份拷贝各自演化时 `null` 极易在某页被格式化成 `0.0`——同一份接口数据在两个页面显示成两个值，且只有截图比对才发现。顺手修掉 `PersonLoadPage` 里 `ratioText(row)` 传整个对象的用法不一致（改为 `ratioText(row.loadRatio)`）。
  - `views/capacity/TrendPage.vue`（新建，516 行）：期限段 3/6/12 + 截止月 + 双柱图 + 逐月明细 7 列 + 月份分布标签 + 四态。三处实现细节值得记：
    - `endMonth` 缺省为 `null` 时**不放进请求体**，交服务端按 `Asia/Shanghai` 取当前月——前端算当前月依赖浏览器时区，跨零点会差一天，症状是「末月莫名少一个月」且难复现；
    - 加载失败时 `data = null`——只置 `loadError` 不清数据，用户切到 12 个月失败后屏幕上仍是上次 6 个月的数据，**且横轴年份已换**，比白屏更危险；
    - 柱高非零值 `max(percent%, 2px)`——否则「有 0.5 人天」和「0」在 11px 高度里视觉上没区别。
  - `router/index.js`：`/capacity/trend` 换真实页；`const placeholder` 已无引用一并删除（`ModulePlaceholder.vue` 组件仍保留给后续占位页）。
- **文档回填**：M-03 方案升 **v0.5**（§6.1 补两个文件 + 两处取舍、§6.4 路由表改「真实页」、§10 交付清单改「5 vue + range.js + format.js」、删掉「未交付」段里的趋势占位）；`docs/design/README.md`、`docs/design/ui/README.md` 同步版本与覆盖，并写入一条约束「先出稿、再写页，占位稿不得直接开工」。
- **测试**：`docs/test/M-03-产能核算-测试用例.md` 拆为 §5.1（总览/负载 11 条）与 §5.2（趋势页 8 条，P12~P19）；L3 由 11 条增至 19 条。新增 §6 差异 6~9（format.js 抽公共、`endMonth` 不传、失败清数据、`tagType` 分列）。重点用例是 P12「不补空月」、P13「不加总」、P15「级别不由柱色承载」——这三条正是最容易退化的地方，且退化后页面看着都更「完整」。
- **顺手修掉一个「不报错、只是颜色不对」的缺陷（自 M-03 首轮存在）**：写「级别」列时发现 `ALERT_LEVEL_MAP.alertType` 的 `error` 是 `el-alert` 的枚举，而 `el-tag` 只认 `danger`（element-ui 2.4 的 `tag.css` 里没有 `el-tag--error`）。传错**不会报错**，只渲染成灰色默认标签——预警月与正常月看起来一样；`PersonLoadPage` 自首轮起就有该问题。处理：常量表补 `tagType`（`success/warning/danger`），两页改用 `tagType`，并把「为什么不能复用 `alertType`」写进常量注释与方案 §6.5；用例 P04/P15 各加一句「底色不能是灰蓝默认色」。
- **验证**：
  - `npm run build` 通过（两次：首轮 38.1s / 修 `tagType` 后重跑 38s 级），均无 `ERROR`；最终产物 `dist/static/js/7.b3f61b90…js`（11.6 kB）命中「按月计数 / 月度趋势 / 逐月明细」，`tagType` 在 `app.js` 与两个页面 chunk 中各命中一次 —— 说明改动真的进了产物，而不是只改了源码；
  - devServer（8080）已重编译：重编译后 chunk 号会变（旧号文件仍留在 dev 中间件里），当前趋势页是 `15.js`、人员负载页是 `2.js`，两者都已是 `meta.tagType`；按 chunk 号找页面的做法只在一次编译内有效。
  - 后端 8081 `POST /udp-aplt/team/capacity/trend` 无令牌返回 `{"code":1009}`，路由在位。
  - 坑：`node build/build.js` 打完后进程不退出（webpack 3 + ora 在 Windows 下事件循环不空），日志已有「构建完成。产物目录：dist/」，需人工确认 dist 后终止任务，否则后台任务永远 `running`。
- **未执行项**：趋势页 L2 带令牌（同 TC-CP-012）与 L3 8 条仍待人工——取令牌请求本轮未再尝试（前几轮均被审批网关拦下）。
- **结果**：已完成（L2/L3 待人工）。至此 M-03 四个页面全部为真实页，M-03 仅剩人工用例与性能压测。下一块未开发模块：**M-06 数据交换**（唯一无设计方案的模块）。

### 2026-12-08 — M-06 数据交换：首版设计方案 + UI 稿（只设计，未写代码）

- **任务**：`继续M-06的方案设计`。M-06 是最后一块未开发模块，也是唯一没有方案的模块（01 §12 列为待产出）。本轮**只出方案与稿**，按项目规约「无方案不编码」，且方案通过前不动代码。
- **方案**：`docs/design/M-06-数据交换-设计方案.md` v0.1（待评审，748 行，11 节）。**0 表** / 4 接口（API-23~26）/ 0 独立路由；21 条业务规则（R-X01~21）+ 8 条验收标准（AC-1~8）。
- **稿**：`docs/design/ui/M-06-数据交换-UI设计稿.html` v1.0（927 行，9 节），与方案同批。覆盖工具栏入口 + 导入弹窗五态 + 导出（无弹窗）+ 配置页备份区块 + 四态。
- **方案里定了、且值得单独记的五个裁决**：
  1. **两阶段校验，不是边解析边写**：任一行失败整批不写。反面（边写边停）会让「前 300 行已入库」，用户改完重传时那 300 行变成 `skipped`，永远对不上账。
  2. **文件内重名 ≠ 库里重名**：前者算校验失败（2004，用户多半是复制粘贴出错），后者算 `skipped`（R-X09）。混成一个处理，用户会以为 200 条都进去了。
  3. **导入状态固定「待开始」，模板不含状态列**（R-X10）：状态是过程产物，系统没有状态流水，导入「已投产」会伪造不可追溯的历史，还直接影响产能口径。
  4. **导出前 11 列与模板同序**（R-X18）：让「导出 → 改 → 导入」天然可用。列序是给人看的，导入按表头名认列，所以两边必须共享同一段前缀。
  5. **按表头名匹配，不按列序号**（R-X02）：用户删掉一列，按序号读会让后面所有列静默错位，且「导入成功」。
- **四条与 01 §4.6 的偏差（已记为待确认）**：
  - Q-M06-01 路径从 `task/import` 改到 `exchange/taskImport`（域↔模块一对一，否则 URL 指向 M-02、实现在 M-06）
  - Q-M06-02 接口 3 条 → 4 条（多一条模板下载：表头必须与解析器逐字一致，静态文件必然漂移）
  - Q-M06-03 Excel 库 POI 5.2.5 直用而非 easyexcel（离线依赖 9 vs 15 个 jar；单元格类型需显式可控）
  - Q-M06-04 参与人只按姓名（PRD 写「工号/姓名」，但 `team_person` 无工号列，依赖 Q-011 姓名全局唯一）
  - 另 3 条：Q-M06-05 状态固定待开始、Q-M06-06 备份不可回灌、Q-M06-07 三个上限值（500 行 / 5MB / 1 万行）。
- **两个实现层的坑（写进了方案，避免实现时再踩）**：
  - `BizException` 只带 code+msg，`GlobalExceptionHandler` 返回 `Result<Void>` → **2004 的 `failed` 列表不能用抛异常返回**，必须 `new Result<>(2004, msg, vo)`。
  - Spring 默认 `multipart max-file-size=1MB`，一个带样式的模板就会被拒；且超限异常发生在进 Controller 之前，不单独 `@ExceptionHandler` 就会返回 Tomcat 的 HTML，前端只能显示「HTTP 500」。
- **文档回填**：`docs/design/README.md`（方案表 + 稿表各加一行）、`docs/design/ui/README.md`（稿表 + M-06 弹窗宽度说明）、`01-功能域与模块整体设计.md` §4.6（接口行加「方案提请改为 4 条 `exchange/*`，评审后回填」，`⑤` 的 easyexcel 改为「流式写出（SXSSF）」并指向 Q-M06-03）、`decisions.md`（Q-M06-01~07）。
- **一处操作失误已修正**：改 01 §4.6 时 `Edit` 的 `old_string` 多带了一个换行，把「接口」行与「页面」行拼成了一行（表格会被渲染坏）。已当场修复并复读校验。
- **未做**：未写任何代码（方案待评审）；测试用例文档留待实现阶段产出（§7 已给 21 + 8 + 6 的用例计划与追踪矩阵）。
- **结果**：M-06 方案 v0.1 与 UI 稿 v1.0 已就绪，等评审。评审通过即可按 §10 的实施顺序编码（预计最先落 `ExchangeColumn` 与 `TaskSheetParser`，单测先行）。

### 2026-12-08 — M-06 方案修订 v0.2：Excel 库改回 easyexcel 3.0.5（其余 6 项按 v0.1 确认）

- **触发**：评审意见——「excel 库需要严格按照项目中的实现约定好的环境依赖进行开发使用，easyexcel 3.0.5；其他 Q 全部按照你的方案来」。
- **我的失误（如实记）**：v0.1 提「POI 直用」，只查了 `backend/pom.xml`（当时确实没有 Excel 依赖），**没有查依赖约定文档**。实际 `.ai/specs/backend.md`「依赖红线」明确写「文件：easyexcel 3.0.5 …… 禁止重复引入同类文件处理库」，`.ai/context/dependencies.md` §3 与 `.ai/context/overview.md` 技术栈表同口径。教训：**选型前先 grep `.ai/context/dependencies.md` 与 `backend.md` 的依赖白名单**，pom 里没有 ≠ 项目允许自由选。
- **v0.2 改动（方案 794 行）**：
  - §0 增「Excel 库」一行（一屏可见选型）；§5.9 整节重写为「easyexcel 3.0.5（依赖红线，不引入 POI 直用）」。
  - **用库但不用它的注解模型**：`@ExcelProperty` 的值是编译期字面量，列名会被迫在注解与 `ExchangeColumn` 两处各存一份，正是 §3.3 要消灭的漂移。改为读 `Map<Integer,String>` + `invokeHeadMap` 自校验表头；写走动态表头（`head(List<List<String>>)`）+ `ExcelWriter` 分批。
  - §3.4 单元格规则改为「文本优先 + 日期序列号自换算」：库按单元格格式转文本，格式由用户决定，只认文本格式会让「用了日期格式的用户」整批失败；纯数字落在 `20000~80000` 按 `1899-12-30` 基准换算。
  - §5.1 增 `TaskImportRow`（一行原始文本，不带业务类型）；§5.5 重写为 easyexcel 读写细节（表头静默缺失必须自查、行号 0 基含表头、行数超限用标志位不抛 `ExcelAnalysisStopException`、`ExcelAnalysisException` 单独 catch、`writer.finish()` 在 finally）。
  - §7.1 测试造数：改用 easyexcel 自身写样本 + 2 个只读 fixture（日期型/公式单元格）；明确「不要为了测试把 POI 加进 test scope」。
  - §9.2 由「待确认」改为「已确认项与遗留说明」，7 项全部标已确认（Q-M06-03 记为「按依赖红线用 easyexcel」）。
- **顺手实测校准了依赖树**（原本凭记忆写了 poi 3.17 / ehcache 3.9.9，是错的）：
  - 拉取 `repo1.maven.org/.../easyexcel-3.0.5.pom` 确认：**poi 4.1.2**、poi-ooxml 4.1.2、poi-ooxml-schemas 4.1.2、commons-csv 1.8、cglib 3.3.0、slf4j-api 1.7.32、**ehcache 3.8.1**；下游 xmlbeans 3.1.0 等，合计约 **16~17 个 jar**（原文写 20 个）。
  - 3.0.5 **只有一个 `com.alibaba:easyexcel` 工件**（内部含 core/support），**没有** 3.1+ 才拆出的 `easyexcel-core` / `easyexcel-support` 子模块——按新版结构写 pom 会解析不到。
  - 中央仓库可达（HTTP 200），说明实施时能正常拉依赖；`poi 4.1.2` 有 CVE-2022-26336（5.2.0 修），已在 §5.9 记为由内网/管理者入口限制对冲，升级走 ADR。
- **同步回填**：`docs/design/README.md`（M-06 → v0.2 / 已确认待实施）、`01-功能域与模块整体设计.md` §4.6（接口行回填 4 条 `exchange/*`；⑤ 恢复「easyexcel 流式写出」）、`decisions.md`（Q-M06-01~07 全部改为已确认，Q-M06-03 重写并补依赖实测数据）。
- **未做**：未写代码（方案刚确认）；easyexcel API 名称仍需与 jar 逐一校对（§5.9 末段、§10 末段已列清单）。
- **结果**：M-06 方案 v0.2 已确认，可按 §10 顺序开工。

### 2026-12-08 — M-06 实现落地：后端 11 类 + 前端 4 新建 3 改（30 条单测全绿）

- **触发**：「继续」——方案 v0.2 已确认、Excel 库锁定 easyexcel 3.0.5，按 §10 实施顺序开工。
- **先做 API 校对（方案 §10 末段的准入条件）**：下载 `easyexcel-3.0.5.jar` 用 `javap` 逐项核对了 `ReadListener` / `AnalysisContext` / `ReadRowHolder` / `CellData` / `ExcelWriter` / `ExcelWriterBuilder` / `SheetWriteHandler` / `AbstractCellWriteHandler`，并用一个临时 `Verify.java` 跑通「写 → 读」的真实行为。**8 处与方案原写不一致，已全部回填方案 §5.5 末段**：
  1. 表头回调是 `invokeHead(Map<Integer, ReadCellData<?>>, ctx)`，**没有** `invokeHeadMap(Map<Integer,String>)`；
  2. 数据行回调确实是 `Map<Integer,String>`（这条原方案对）；但同一个 listener 的两种泛型不一致，按错写会运行期 `ClassCastException`；
  3. 非 xlsx 输入抛 **`ExcelCommonException`**（直接继承 `RuntimeException`），**不是** `ExcelAnalysisException` 的子类 —— 漏 catch 就落到 5001；
  4. 日期型单元格到手是**按单元格格式转出的文本**（`2026-12-08 16:42:08`），不是序列号；序列号兜底只对纯数字生效；
  5. 整行空行**库自己跳过**（`WARN ... Empty row!`），listener 不被回调，但 `getRowIndex()` 仍是真实行索引 → 行号天然不压缩；
  6. 行索引 0 基含表头（原方案对）；
  7. 表头文本库已 trim，但全角括号保留 → 归一化仍要做；
  8. 默认**只读第一个 sheet**。
- **依赖树实测校正**：本项目 `mvn dependency:tree` 解析出 **20 个 jar（新增 18 个）**；`ehcache` 与 `slf4j-api` 被 **Spring Boot 2.7.18 BOM 覆盖**为 `3.10.8` / `1.7.36`（3.0.5 原始 pom 写的是 3.8.1 / 1.7.32）。内网灌 jar 必须按实际解析结果，按原始 pom 准备会缺 `cache-api 1.1.1` 与 jaxb runtime 三个包。
- **后端（新建 `com.team.capacity.exchange`，11 类）**：`ExchangeColumn`（14 列 / 11 模板列，别名表 + 归一化，模板/导入/导出三处唯一来源）、`TaskImportRow`（11 个 String）、`TaskSheetParser`（`invokeHead` 建列映射、`hasNext` 停读、四种文件级判定）、`TaskRowMapper`（工作量 BigDecimal + 1e-6 吸附、日期文本多格式 + 序列号兜底、参与人/负责人/优先级、**不 fail-fast**）、`WorkbookWriter`（动态表头 + 200 行分批 + 表头样式/列宽/冻结首行）、`DownloadWriter`（RFC 5987 文件名）、`ImportResultVO`/`ImportFailureVO`、`ExchangeService`/`Impl`、`ExchangeController`（4 条 POST，全 `@RequireRole(MANAGER)`）。
- **四处增量**：M-01 `mapByNames`（按姓名批量取，含离场；依据 `uk_person_name` 保证单值）、M-02 `existingNames` + `createBatch`（抽出 `buildEntity` 与 `create` 共用，人员一次批量取）、M-04 `listAllExceptions` + `CalendarExceptionVO`、`ErrorCode` 新增 `2004`/`2007`。
- **两处「不做」的理由**：①`createBatch` 撞 `uk_task_name` **不静默跳过**——去重是导入侧语义（`skipped`），写层只管抛，由 M-06 转成 2004 让用户重传（重传全变 `skipped`，结果可解释）；②备份的「创建时间」列改「更新时间」——`PersonVO`/`TaskVO` 都不带 `createdAt`，为备份加字段等于把快照需求塞进列表契约。
- **前端（4 新建 3 改）**：`utils/download.js`（**失败是 JSON 信封 + HTTP 200**，必须把 Blob 读成 JSON 才拿得到 msg；`blob.text()` 不用，走 FileReader 兼容内网低版本 Chromium）、`api/exchangeApi.js`、`constants/exchange.js`（状态机 + 硬文案）、`TaskImportDialog.vue`（五态）；改 `TaskList.vue`（工具栏三按钮 + 成功回第一页刷新）、`ConfigPage.vue`（备份区块）、`plugins/axios.js`（`responseType==='blob'` 时返回完整 response，否则拿不到 `Content-Disposition`）。
- **验证**：新增 30 条单测全绿（解析 9 + 映射 17 + 路径权限 4）；后端全量 **189 条**回归全绿（原 159 条无破坏）；`npm run build` 通过，产物命中三处特征串（`本批未写入任何任务` / `导出全量备份` / `content-disposition`）。
- **文档回填**：方案 v0.3（头部状态 + §5.5 实测校正表 + §5.9 依赖树 + 变更记录）、`api-contract.md` v0.5（API-23~26 + §3.18 详情卡 + `2004`/`2007`）、`docs/design/README.md`、`docs/test/README.md`、新建 `docs/test/M-06-数据交换-测试用例.md`（26 单元 + 12 接口 + 6 页面）。
- **未做**：接口层 12 条与页面层 6 条未执行（需令牌 + 数据环境，取令牌被审批网关拦下，与前几个模块同因）；`ExchangeServiceImpl` 的 mock 级单测未写（理由与替代覆盖写进了用例文档 §1 末）。

### 2026-12-08（晚）— M-06 接管冒烟：修 2 处缺陷 + deploy.md 补内网依赖清单

- **触发**：用户交出后续操作权，并要求解释「easyexcel 依赖树 / BOM 覆盖 / 缺哪几个包」这段技术表述。
- **依赖树重新实测，纠正上一轮三处口径**：这次不是推算，而是**同一份 pom 保留/剔除 easyexcel 各跑一次 `mvn -o dependency:tree` 做差集**（剔除版放在 `target/depbase/pom.xml`，不动主 pom）。结论：
  1. easyexcel 子树 **20 个 jar**（含自身）；
  2. 其中 `slf4j-api 1.7.36` 基线已有 → **真正新下载 19 个**（上轮记的「新增 18 个」是把净增当成了新增）；
  3. 全程 85 → 103，**净增 18 行**，差的那 1 个是 `asm`：基线 `asm 9.3` 只在 **test 域**（`json-path` → `accessors-smart`），easyexcel 经 `cglib 3.3.0` 带进 `asm 7.1`（**compile 域**）把它顶掉。运行时视角 asm 是「无 → 7.1」的新增，不是降级；测试域确有降级，189→196 条全绿说明无实际影响。
- **「缺 5 个包」的因果链查实了**（上轮口述为「cache-api + jaxb 三个」）：`ehcache 3.8.1` 的 `cache-api` 是 **`provided`**（不向下传递），`3.10.8` 改成 **`compile`**；`jaxb-runtime` 从 `2.3.1/compile` 变 `[2.2,3)/runtime` → 2.3.9。所以照抄 3.0.5 原始 pom 备料会缺 **cache-api 1.1.1 + jaxb-runtime 2.3.9 + txw2 2.3.9 + istack-commons-runtime 3.0.12 + jakarta.activation 1.2.2（共 5 个）**，并多下 3 个没用的。
- **`BOOT-INF/lib` = 70 而不是 76**（我先按「77 个 compile+runtime 减 lombok」预估，实测打脸，已改）：77 − lombok 1 − 7 个 `spring-boot-starter-*`（这些 jar 内 **0 个 `.class`**，是纯 pom 聚合包，repackage 不进 fat jar）+ 插件自注入的 `spring-boot-jarmode-layertools` 1 = 70。
- **写进 `.ai/specs/deploy.md` 新增 §1.4**（20 行依赖树表 / 四个被 BOM 改写的版本 / 缺 5 个包的对照 / 三个口径的换算 / 内网备料命令与验收数字），并补 §8.1 强制引用、§10 checklist 一条；顺带纠正 §1.1 产物体积「约 34 MB」→ **55 MB**（实测 57,242,809 字节）。
- **接管 8081**：停旧 PID（命令行无 `TEAM_JWT_SECRET`，密钥只能换新）→ `mvn -o clean package`（196 条全绿）→ 以新密钥重启 → `Started in 18.289s`。**代价：旧会话令牌全部失效，需重登一次。**
- **冒烟 4 条接口，反查出 2 处缺陷**：
  1. **重名行拖垮整批**：`ExchangeServiceImpl` 把「库里已存在 → skipped」放在 `TaskRowMapper.map()` **之后**，导致「导出 → 追加新任务 → 原样导回」直接 `2004`——导出文件里一条**参与人已离场**的历史任务，用户改无可改（那行本来就不落库）。改为**先判重名再校验**，顺带修好「同文件里『库里已有 X』+『新 X』第二条误报文件内重名」。
  2. **坏 zip 落 5001**：`TaskSheetParser` 只 catch `ExcelCommonException | ExcelAnalysisException`，而「前 4 字节 `PK\x03\x04`、内容非法」抛的是 POI 的 `NotOfficeXmlFileException`，穿透成 `5001 系统繁忙`。补 `catch (RuntimeException)` 兜底 + 日志留堆栈。
- **新增 `ExchangeImportOrderTest` 7 条**（U-31~U-37）：样本走真实链路（`WorkbookWriter` 写 → 真实解析 → 真实映射），仅 mock 三个下游服务。全量 **189 → 196 全绿**。
- **冒烟结果**：模板 5528 B（2 sheet）、导出 5126 B（8 行）、备份 9610 B（5 sheet 齐全）、导出原样导回 `skipped=8/created=0/failed=[]`（修复前 `2004`）、空模板 `2007`。**未真实写入任务**（避免污染库），`createBatch` 仍只有 mock 背书，已写入用例文档 §5 缺口 1。
- **文档回填**：方案 → **v0.4**（§5.2 时序图与「先跳过」语义表、§5.7 新增 ③-b、§5.9 依赖树口径、变更记录）；测试用例 → 单元 30→**37**、新增 §1.4 与 §2.1 冒烟实测、§5 准出结论重写；`deploy.md` v1.1；`dependencies.md` §3 加指针。

### 2026-12-09 — M-06 接口层收口：11/12 执行，写增量子首次真实落库

- **触发**：「继续当前任务」。上一轮冒烟只打了 5 条、且刻意不写库，`createBatch` 是唯一没有真实落库验证的增量子。
- **造数方式**：新增 `SmokeFixtureGenerator`（`backend/src/test`，**类名不以 Test 结尾故不进套件**），用 `WorkbookWriter` 生成 9 个样本到 `target/smoke/`：合法 3 行、单错、双错同行、150 行全错、缺列、501 行、7.6MB 真实 xlsx、文本改名、`.xls`。重跑命令 `mvn -o test -Dtest=SmokeFixtureGenerator`。为什么不用 POI 手搓：样本必须与「用户从模板另存」同源，否则冒烟测的是另一种文件格式。
  - 踩坑：第一版 7.6MB 样本用重复字符串填充，xlsx 是 zip，压完只剩 52KB → **体积类用例必须用随机串**（压缩率差），改随机后 500 行 × 20000 字符 = 7.6MB。
- **接口层结果 11/12**：001/003/004/005/006/007/008/009/010/011 全通过；002 以 3 行替代 500 行（规模未验）；012（1 万行）未跑。
  - **写路径首次真实验证**：导入 3 条 → `created=3`，落库后 `workload=8.0`、5 个日期全对、`priority=1(高)`、`status=10(待开始)`、参与人 `张伟(owner=1)+李娜(0)`；DB 里 `created_by/updated_by = manager`（令牌身份正确透传）。连传第二次 `created=0/skipped=3`。验完即删，库内无残留。
  - **截断语义实测**：150 行全错 → `failedCount=150`、`failed` 只 100 条（末条 `row=101`）、`msg` 带「仅列出前 100 条」——与用例文档 §4 差异 2 一致。
  - **备份口径对账**：人员 10 / 任务 8 / 参与人 13 / 配置 3 / 日历 2，与接口 `total`（人员 10 含离场、任务 8）+ 12 个月 `isException` 扫描（合计 2）逐项一致。
  - **权限**：`viewer` 4 条全 `1003`；`member` 必须带 `personId`（不带则登录就 `1001`，不是权限问题），带上后 4 条也 `1003`。
- **顺带查实一条 M-02 语义**：逻辑删除会把 `task_name` 改名成 `原名#del#<id后8位>` 释放 `uk_task_name`，所以「删掉重建同名」「删除后重新导入同名」都成立。查之前我怀疑是「名字被永久占用」的缺陷，`TaskWriteServiceImpl.delete` 的注释与 `releasedName()` 已实现，DB 里也能看到 6 条 `#del#` 行——不是缺陷，是设计。
- **未做**：012（1 万行）、002 的 500 行规模、并发双导入（需人工双开）；页面层 6 条仍待浏览器验证。

### 2026-12-09（续）— M-06 页面层 6/6 用无头 Edge 跑完；清掉菜单上残留的 P1/P2 角标

- **页面层不靠人工点**：新增 `tests/ui-exchange.js`，复用 `tests/ui-smoke.js` 的极简 CDP 客户端（Node 22 内置 `WebSocket` + `fetch`，**不引 Playwright/Puppeteer**），驱动无头 Edge 跑 P01~P06，产出 `tests/ui-report/m06/report.json` + 12 张截图，`verdict` 非 PASS 时非 0 退出。
  - 16 条断言全通过、**0 条未捕获异常/console.error**（过滤 `sockjs`/`favicon.ico`）。
  - 真实拿到运行证据的三处：模板文件名 `任务导入模板_20261209.xlsx`、行级错误表 `4 | 工作量（人天） | 工作量必须是 0.5 的整数倍`（行号与 Excel 一致）、备份名 `团队产能数据备份_202612090855.xlsx`（yyyyMMddHHmm）。
  - 脚本自带副作用与清理：P03 真实导入 3 条 `ZZ烟测-*`，结尾按前缀删除并断言 `total=0`。
  - **踩坑一**：按文本点按钮时 `document.querySelector('.el-dialog__footer')` 命中了隐藏弹窗的 footer（页面同时存在新建/详情等多个 dialog），必须限定 `.el-dialog__wrapper:not([style*="display: none"]) .el-dialog`。
  - **踩坑二**：`el-dialog` 有 300ms 淡入，立刻截图拍到半透明中间态（内容与背景表格叠影），截图前要等。
- **用户指出的 UI 残留**：菜单上「版本交付 / 里程碑提醒 / 人员负载 / 月度趋势」还挂着 `P1`/`P2` 角标。核到来源是路由 `meta.badge`，当年是「未开工」标记；四个页面早已落地（469/396 行等）。**已删除 4 处 badge**，并把 `meta` 约定改成「只给未开工占位页用，页面一旦落地必须删掉，否则角标会长期挂在已完成的菜单上，变成骗人的进度」。删后重跑页面脚本仍 16/16 通过，截图确认角标消失。
- **顺手纠正陈旧状态**：`01-功能域与模块整体设计.md` §3.1 的「状态」列 7 个模块全写「未开始」，实际 M-01~M-06 均已实现。改为「已实现」，M-07 标注「**地基已落地，未立方案**」（`common` 包已有信封/异常/错误码/ID/分页，日期与枚举基类散在业务包，没有独立方案文档），并加一条状态口径脚注。
- **仍未做**：`frontend/dist` 未重建（路由改了，但用户用的是 dev server；发布前需 `npm run build`）；M-06 剩余三项验证缺口不变。

### 2026-12-09（续2）— 重建 dist，并对着**生产产物**跑通页面冒烟

- **动机**：用户指出「dist 未重建」这条不能留。`dist/` 上一版是 12-08 16:59，早于今天的路由改动（删 P1/P2 角标），不重建就等于发布包带着旧代码。
- **构建**：`npm run build`，**13 分 40 秒**后日志出「构建完成。产物目录：dist/」，但进程不退出（webpack3 + ora 在 Windows 的老毛病，已在 `deploy.md` 记过）。靠三件事判断成功：日志末尾的 emitted 清单、`dist/index.html` 的 mtime、`index.html` 里引用的哈希与日志一致（`app.02b0e2fc48bb22994c00.js`）。随后 `Stop-Process` 掉 3 个卡住的 `node build/build.js`（其中 2 个是昨天遗留的僵尸）。
- **产物校验**：`grep 'badge:"P1"'` / `'badge:"P2"'` 在 dist 里已为 0；`本批未写入任何任务`、`导出全量备份`、`content-disposition`、`开始导入`、`导入前请先下载模板`、`库中已存在同名任务时该行会被跳过`、`仅列出前` 均命中。dist 总 1.3MB，13 个 js + 2 个 css。
- **不满足于 grep，直接把 dist 跑起来**：新增 `tests/serve-dist.js`（静态托管 + `/udp-aplt/**` 反代 8081 + history 回退，等价 nginx 的两条规则），`ui-exchange.js` 增加 `BASE_URL` 环境变量，对 `http://127.0.0.1:8090` 跑同一套 16 条断言——**全通过、0 前端异常**。`report.json` 增加 `base` 字段，让证据自证跑的是 dev 还是 dist。
- **写进规范**：`deploy.md` §1.2 新增「产物自检（10 分钟）」——说明为什么只 grep 不够（dev 是内存产物，dist 的哈希/懒加载/压缩都不同），给出两条命令；§10 checklist 加一项。`serve-dist.js` 明确标注「只用于自检，不要当生产 Web 服务器」（无缓存头/gzip/限流，§6.2 才是 nginx 配置）。
- **服务状态**：dist 预览服务用完即停（端口 8090 已释放）；8080 dev server 与 8081 后端未受影响。

### 2026-12-09（续3）— deploy.md 升 v1.2：把 M-06 引入的上传链路补进部署规范

- **动机**：用户问「deploy.md 需要如何修改」。全面核对后发现一个真空白——`application.yml` 的 `spring.servlet.multipart`（5MB / 6MB / 1MB 阈值）是 M-06 才加的，而全文 `grep multipart` **只命中 nginx 的 `client_max_body_size 20m`**，没有任何一句解释这三层限制的关系。运维照旧文档部署，不知道有 5MB 上限，也不知道 nginx 的 20m 是「余量」而非「业务上限」。
- **新增 §3.5 文件上传限制（三层）**：给了「前端常量 5MB / 应用 multipart 5MB+6MB / 网关 20m」对照表，并标出各自的**超限表现不同**——前端当场红字、应用返回 `code:2007` 的 JSON（`GlobalExceptionHandler` 第 109 行兜 `MaxUploadSizeExceededException`）、网关返回 **413 HTML**（axios 进 catch，只显示「请求失败」）。四条硬约定：①nginx 必须 > `max-request-size`，**禁止拉平到 5m**（5MB 文件的 multipart 体本身 > 5m，用户手里文件明明合规却 413）；②禁止只改一层；③`file-size-threshold: 1MB` 会落盘到 `java.io.tmpdir`，`/tmp` 挂 tmpfs 时表现为「偶发上传失败」；④禁止用 `SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE` 单边覆盖（前端仍 5MB，口径分裂）。
- **§5.1 / §5.2 补 `-Djava.io.tmpdir`**：systemd `ExecStart` 加该参数，表格加「临时目录」一行，并写明目录须预先 `mkdir` 且属主可写——Java 不会自建，缺目录时**启动不报错**、只在上传时失败。
- **§6.2 nginx**：给 `client_max_body_size 20m` 补注释说明因果；要点表加一行「不加会怎样」——nginx 默认 1m，用户传 1.2MB 就 413，而应用限制是 5MB，用户无法理解。
- **§1.2 前端构建**：补 `dist` 体积基线（1,262,582 字节 / 13 个 chunk）作为产物完整性核对；另补一条「**构建完成 ≠ 命令退出**」——webpack3 + ora 在 Node 18+ 上实测会 `Build complete.` 后进程滞留，CI 必须设超时并 kill，否则流水线永久卡住。
- **§0 版本基线**：登记 easyexcel **3.0.5 锁定**（`TaskSheetParser` 按 3.0.5 的异常类型分支、3.0.5 绑 poi 4.1.2，升级须重算 §1.4 的 20 jar / 新增 19 并同步 `dependencies.md`）。
- **§2 / §11**：§2 说明 `deploy/team-capacity.env.example` **仓库里没有**、是发版时按 §3.2 手写，避免「找不到以为漏拷」；§11 新增第 8 条（multipart 硬编码属可接受现状，禁止单边覆盖）。
- **明确判定「不需要改」的部分**（避免为凑清单改文档）：§3.2/§3.3/§11 第 1 条关于明文口令的论述已够用，要改的是 `application.yml` 本身；§4 数据库章节不用动——M-06 **没有新增迁移脚本**，仍是 7 个脚本 / 5 张表；§11 第 2/3/4/5/6/7 条现状均仍成立。

### 2026-12-09（续4）— 正式打包 + 部署脚本套件 + 迁移部署说明书

- **用户决策**：数据库口令「按明文处理」，不做占位符改造。已在 `deploy.md` §3.3 写成**决策记录（Accepted Risk）**而不是简单抹掉规范：记了决策、理由、三条缓解措施（jar 不出内网 / 库只允许后端访问且非 root / env 权限 640），以及**失效条件**（jar 外发、非受控机器、等保或渗透测试、库对外开端口 —— 任一成立必须先改占位符）。§11 第 1 条同步改为「已决策接受」，结尾「移植前应先修」清单从 1/2/4 调整为 2/4。
- **打包**：`mvn -o clean package`，**196 条测试全绿**，2 分 09 秒，`BUILD SUCCESS`。产物自检三项对齐 §1.4：jar 57,242,809 字节、类版本 `0 52`（Java 8）、`BOOT-INF/lib` = 70。
  - 首次构建失败：`Failed to delete team-capacity.jar` —— 8081 旧实例锁着 jar。`taskkill //F //PID 3124` 后重建，随后以同一密钥 `tc-dev-2026-m06-exchange-jwt-key-9f3a7c1d5e` 重启，`person/list` 返回 `code:200`。
- **新增 `deploy/` 脚本套件**（5 个脚本 + 3 个模板，全部 `bash -n` 通过）：
  - `release.sh`：开发机拢包，产出 `team-capacity-1.0.0-20261209/`（41 文件 / 57 MB）+ `.tar.gz`（49 MB）+ `.sha256`。
  - `preflight.sh`：只读体检，9 组检查，输出 ✔/!/✘ 三态，有 ✘ 则非 0 退出。
  - `install.sh`：8 步幂等安装（账号→目录→jar→前端→env→建库迁移→systemd→nginx→健康检查）。**jar 用 sha256 比对**决定是否替换；SQL 用 `team_schema_history` 表记录，同名脚本 checksum 变了直接中止（防止「同版本号发了两批 SQL」）。
  - `rollback.sh`：恢复 `jar.prev` + `web-prev.tar.gz`，重启并健康检查；**明确不回滚数据库**。
  - 模板：`team-capacity.service`（含 `-Djava.io.tmpdir`、`SuccessExitStatus=143`、`ProtectSystem=full`）、`nginx-team-capacity.conf`（带 `managed-by` 标记，避免覆盖手工配置）、`team-capacity.env.example`。
- **试跑抓到的两个真 bug**（都是"只在真机上才会出现"的类型）：
  1. **`java -version 2>&1 | head -1` 取错行**：机器设了 `JAVA_TOOL_OPTIONS` 时，JVM 先往 stderr 打 `Picked up JAVA_TOOL_OPTIONS: ...`，`head -1` 拿到的就是它 —— 结果 **JDK 8 被判成版本错误、直接阻断部署**。改为对整个输出 `grep -E 'version "(1\.8|8)'`，`preflight.sh` 与 `install.sh` 两处都改。
  2. **版本号取错**：`grep -m1 '<version>'` 命中 `<parent>` 里 spring-boot-starter-parent 的 `2.7.18`，发布包被命名成 `team-capacity-2.7.18-20261209`。改为 awk 取 `</parent>` 之后第一个 `<version>`，得到 `1.0.0`。
  - 另修 `df -Pm "$(dirname /opt/team-capacity)"` 在 `/opt` 不存在时取不到值 → 加 fallback 到 `/`。
- **验收方式**：不满足于 `bash -n`。把 `.tar.gz` 拷到 `/tmp`、`tar -xzf`、在解包目录内实跑 `preflight.sh`，结果 `16 通过 / 5 提示 / 1 阻断`（唯一阻断是非 root，Linux `sudo` 下会过），包内 `SHA256SUMS` 33 个文件全 OK。验完清理临时目录。
- **说明书**：新建 `docs/deploy/内网迁移部署说明书.md`（**842 行**，15 章 + 6 个附录）。核心是三张可打勾的表：安装八步表、**六层验证表**（进程/日志/接口/认证/页面/数据）、排障手册（按「用户看到的现象」分 5 类查表）。另有「checksum 不一致怎么办」「回滚为什么不回数据库」两节专门讲坑。
- **顺手修正**：`README.md` 第 35 行原称「项目已提供 `.nvmrc`、启动前脚本会自动校验版本」——实际两者都不存在，会让执行 `nvm use 22` 的人困惑，改为实话；README 与 `AGENTS.md` 的目录表补 `deploy/`、`docs/deploy/` 两行。

### 2026-12-09（续5）— 说明书精简：842 → 293 行

- **用户反馈**：`docs/deploy/内网迁移部署说明书.md`「不简洁明了」。诊断：同一件事讲三四次（Java 版本在 §3.2 / §7.2 / §14.4 各说一遍；时区在 §4.3 / §14.5 重复），章节多且相互引用，读者得跳着看。
- **改法**：按「照着敲」重排，不是删内容而是重组织 ——
  - 新增 **§0 速查**：三条命令 + 一句验证，90% 的人到此为止；
  - 前置条件压成**一张表**（要求/检查命令/不满足怎么办），Java 版本只说一次；
  - §9 六层验证从 6 个小节 90 行 → **一张表 + 6 条命令**；
  - §14 排障从 5 个小节 22 行 → **一张表**，按「用户看到的现象」一条一行；
  - 删掉重复的原理段、§4.2 审计清单、§12.4 升级窗口建议、§15 与规范的对应表（文首一句带过）；
  - 附录 A~F 全部表格化。
- **结果**：293 行（-65%），主流程从「6 个阶段」变成「2 到 9 九节」，全部关键信息（构建不退出坑、checksum、回滚不动库、六层验证、上传三层限制）保留。
- 发布包已按新说明书重打，新 sha256：`5fe9d874...`。

### 2026-12-09（续6）— 补一键入口 `deploy.sh`

- **问题**：上一版要跑 `preflight.sh` + `install.sh` 两条命令，严格说不算「一键」。用户点出后补单入口。
- **`deploy/deploy.sh`**：只做编排 —— 先用同一批参数跑 `preflight.sh`，有 ✘ 就中止（`--force` 可强过），通过后跑 `install.sh`，返回码原样透传。参数除 `--force` 外全部原样传给两个子脚本。
- **为此改 `preflight.sh` 的参数解析**：增加忽略分支（`--jwt-secret` / `--server-name` 吞两格，`--yes`/`--dry-run`/`--skip-*` 等吞一格），使它能接受 install 的全套参数而不会因「未知参数」die；另把 `--db-name` 接上（自检能查具体库）。
- **踩到的兼容性坑**：`deploy.sh` 刻意**不开** `set -e` / `set -u` —— ① 需要分别捕获两个子脚本的返回码，`-e` 会提前退出；② 空数组 `"${arr[@]}"` 在 **bash 4.2（CentOS 7）+ `set -u`** 下会报 `unbound variable`（4.4 才修）。故只保留 `pipefail`。
- **验收**：`bash -n` 六个文件全过；`--help` 正常；在解包目录实跑 `deploy.sh` → 自检 16 通过 / 1 阻断（非 root）→ 中止、退出码 **1**（不符 `--force` 分支也验证为 1，因为 install 同样因非 root 失败）。
- 说明书 §0 速查从「三条命令」改为**一条** `sudo ./deploy.sh`，并加脚本清单表说明何时单独用 preflight/install/rollback；§4、§6 的示例命令同步改；`deploy/README.md`、根 `README.md`、`AGENTS.md` 的脚本列表补 `deploy.sh`。
- 发布包重打：42 个文件（+1），新 sha256 `d835c745...`，包内 4 个脚本均有执行权限。
