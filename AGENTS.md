# 项目 AI 协作指南

> 本文件是 AI 助手的**统一入口**。每次任务开始前，AI 必须先读取本文件，并按下方指引加载必要的上下文与规范。
> 使用其他工具时，可将本文件内容复制到其专用入口文件（如 `CLAUDE.md`、`.cursor/rules/`、`copilot-instructions.md`），保持指向同一份 `.ai/` 资产。

## 一、项目结构

```text
.ai/context/       项目上下文（overview 总览、dependencies 依赖清单、conventions 通用约定）
.ai/specs/         开发规范（backend / frontend / database / deploy）、接口契约（api-contract）、
                   界面设计语言（ui）、设计方法（solution-design，S1–S8）—— 硬约束，规范完整原文
.ai/requirements/  需求文档（PRD）—— 需求单一来源
.ai/deploy/        组织级发布流程模板（deployment）—— 构建、配置、发布、回滚
.ai/prompts/       可复用提示词模板
.ai/plans/         AI 生成的任务拆解与实施计划
.ai/memory/        架构决策记录与协作日志
frontend/          前端工程
backend/           后端工程
database/          数据库迁移与种子数据
tests/             跨端测试
scripts/           构建辅助脚本（gen-icons.js：图标库生成与同步校验）
deploy/            部署脚本套件（deploy.sh 一键入口；release/preflight/install/rollback + systemd、nginx 模板）
docs/deploy/       内网迁移部署说明书（面向实施人员）
docs/design/       项目总纲（00-总体设计方案：边界、模块切分、判据）与模块设计方案
docs/design/ui/    静态 UI 设计稿（单文件 HTML，编码前的视觉基线）、稿骨架模板与图标库总览页（icons.html）
docs/test/         测试方案与测试用例
docs/              其余人类可读文档
```

## 二、必读文件（按顺序）

每次任务开始，先判断任务类型，再依次读取：

| 任务类型 | 必读文件 |
|---|---|
| 所有任务 | `.ai/context/overview.md`、`.ai/context/conventions.md` |
| **新功能 / 新模块 / 新系统设计与实现** | `docs/design/00-总体设计方案.md`（项目总纲与判据）、**`.ai/specs/solution-design.md`**（按 S1–S8 产出方案，方案定稿后才能编码） |
| 涉及前端 / 界面 | `.ai/specs/frontend.md`、**`.ai/specs/ui.md`**、`.ai/specs/api-contract.md`；设计阶段另需 `docs/design/ui/README.md` |
| 涉及后端 | `.ai/specs/backend.md`、`.ai/specs/api-contract.md` |
| 涉及数据库 | `.ai/specs/database.md` |
| 涉及功能实现 | `.ai/requirements/prd.md`、`.ai/specs/api-contract.md`、相关 `specs/` |
| 涉及新增依赖 | `.ai/context/dependencies.md` |
| 涉及构建/打包/发布/配置/内网移植 | **`.ai/specs/deploy.md`**（可执行的落地规范：构建、环境变量、systemd、nginx、健康检查、内网移植）、`.ai/deploy/deployment.md`（组织发布流程模板） |

> **规范原文优先**：`.ai/specs/` 下为原规范完整原文（含【强制】/【禁止】标签），各文件「附：」章节为项目补充约束，二者同等强制力。AI 只能建议修订，不得擅自删改。

## 三、工作约束（必须遵守）

1. 严格遵循 `.ai/specs/` 与 `.ai/deploy/` 下的规范，**不得自行引入未声明的技术栈、依赖或设计模式**。
2. **方案先行**：新功能必须先按 `.ai/specs/solution-design.md` 产出《设计方案》（需求解析 → 数据库 → 接口 → 界面 → 后端 → 前端 → 测试方案 → 测试用例），写入 `docs/design/`，经人工确认后才可写代码。
3. 生成代码前，先用 3-5 句话说明实现思路与涉及文件，**等待人工确认后再写代码**。
4. 一次只实现一个功能模块，推荐顺序：**数据库 → 后端接口 → 界面规格与静态设计稿 → 后端代码 → 前端页面 → 测试**。
5. **无稿不编码，且稿与方案同批**：涉及页面的模块，静态 HTML 设计稿（`docs/design/ui/<模块>-UI设计稿.html`，四态齐备、只用 token、字段名与契约一致）**必须与模块设计方案同批产出、同批送审**，不允许「方案先过关、稿后补」；稿缺即视为方案未完成，不进编码。理由见 `.ai/specs/solution-design.md` §4.4——稿是契约的可视化验证手段，晚一批就失去验证作用。
6. 涉及数据库变更时，必须同步输出迁移脚本（up / down）。
7. 不确定或存在歧义之处，写入 `.ai/memory/decisions.md` 的「待确认」区，**不要臆测**。
8. 架构级决策先记录到 `.ai/memory/decisions.md`，再动手实现。

### 项目级红线（来自规范，优先级最高）

9. **数据库**：禁止 JOIN / 连表查询，禁止外键，禁止数据库端函数运算（md5、sha 等），禁止存储过程/函数/触发器/视图/游标/事件；禁大事务与高频聚合查询；单表/分区参考线 2000 万行；查询返回不超过 1000 行。
10. **接口**：只用 **POST**（JSON body，禁止查询串拼参）；接口 URL 统一添加 `/udp-aplt/` 前缀且无多余空格（依据 `.ai/specs/backend.md` §0 第 4 条）；统一信封 `{code, msg, data}`，**成功码 200**；前端每个调用处显式判断 `code`。
11. **技术栈锁定**：后端 Java 1.8 + Spring Boot 2.7.18 + MyBatis-Plus；前端 Vue 2.5 + Webpack 3 + JavaScript（无 TS）；UI 全站仅 element-ui。升级或替换必须走 ADR。
12. **依赖**：新增依赖须写入 `package.json` / `pom.xml` 并更新 `.ai/context/dependencies.md`；禁止引入功能重复的库；禁止使用未声明的传递依赖。
13. **部署配置**：敏感信息（密码、密钥）禁止明文写入配置文件，须走加密配置或配置中心；发布前先执行数据库迁移脚本、通过测试；JVM 统一 `-Dfile.encoding=UTF-8 -Duser.timezone=GMT+8`。
14. **界面**：颜色、字号、间距、圆角、动效只取 `.ai/specs/ui.md` 的 token，**禁止自造样式值**；交互元素须具备六态、异步动作须有进行中/成功/失败三态；状态不得仅用颜色表达（须叠加图标或文案）；全站只允许 element-ui 一套组件库。页面实现与 `docs/design/ui/` 设计稿不一致时，改代码或先改稿，不允许默默偏离。**图标**一律取自 `frontend/team-capacity/src/assets/icons/icons.json`，用 `<app-icon name="…">` 渲染；不得新增 `el-icon-*` 业务图标（element 组件内部图标除外），缺图标先改 json 再跑 `node scripts/gen-icons.js`，不要就地手画 SVG。

## 四、输出规范

- 代码注释使用中文；标识符命名遵循对应语言规范（Java 见 `.ai/specs/backend.md` §1.1，前端见 `.ai/specs/frontend.md` §3）。
- Java 源文件无 BOM UTF-8、Unix 换行、4 空格缩进；前端 2 空格缩进、单引号、语句末尾分号。
- Git 提交信息遵循 Conventional Commits（`feat:` / `fix:` / `docs:` / `refactor:` 等）。
- 每个功能实现后，补充或更新对应测试用例（后端 JUnit 5 + Mockito）。
- 界面相关改动提交前，对照 `.ai/specs/ui.md` §16「设计验收清单」逐项自查；不得引入规范外的颜色、字号、间距与非 element-ui 组件。
- 回复中如引用规范条款，注明来源文件（如「依据 .ai/specs/backend.md §1.6 第 4 条」）。

## 五、五步工作流

1. **注入上下文** → 读取本文件与对应规范。
2. **需求对齐** → 从 PRD 定位功能点，复述需求待确认。
3. **方案拆解** → 按 `.ai/specs/solution-design.md` 的 S1–S8 编写《设计方案》到 `docs/design/`，再由其派生任务清单到 `.ai/plans/`。
4. **增量实现** → 方案定稿后逐阶段实现：数据库 → 后端接口 → 界面规格与设计稿 → 后端代码 → 前端页面 → 测试方案与用例。
5. **评审沉淀** → 人工 Review 后，把修正点回写到 `specs/`、`deploy/`、`docs/design/` 与 `memory/`；方案与代码不一致时以方案为准，或回写方案并说明原因。
