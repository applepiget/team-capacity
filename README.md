# 项目骨架（规约驱动 + AI 协作）

一套「规约驱动 + AI 协作」的项目骨架：先把规范和需求沉淀成文件，再让 AI 基于这些文件生成代码。

**当前状态**：已完成团队开发任务与产能管理系统的前后端实现：后端 Java/Spring Boot 分层代码、数据库迁移与种子数据、前端接入真实 API（2026-12-07 起取消 mock 双模式，见 ADR-010）、单元测试与构建验证均已落地；2026-12-02 已同步最新版 Java 编码规范与环境依赖清单。

**已进入打包部署阶段（2026-12-10）**：`deploy/` 脚本套件整体重写为「九步安装 + 失败自动回退 + 装后一键验证」；发布包 `team-capacity-1.0.0-20261211`（43 文件）已产出并通过全量校验；《内网迁移部署说明书》v2.1 与《打包与部署一致性核查报告》同步定稿。目标机部署只需三条命令，详见 `docs/deploy/内网迁移部署说明书.md`。

## 文件清单

| 路径                            | 内容                                                                                                                                                                 | 状态                                                     |
| ----------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------ |
| `AGENTS.md`                   | AI 统一入口：必读文件、工作约束、项目级红线、五步工作流                                                                                                                                      | ✅ 已按实际规范更新                                             |
| `.ai/context/overview.md`     | 项目总览：技术栈速览、术语表、接口约定速览                                                                                                                                              | ✅ 已填写                                                  |
| `.ai/context/dependencies.md` | 环境依赖与配置清单完整原文                                                                                                                                                      | ✅ 已导入（2026-12-02 同步「(2)」版，新增 §6 运行环境）                  |
| `.ai/context/conventions.md`  | 跨语言通用约定                                                                                                                                                            | ✅ 已按实际规范更新                                             |
| `.ai/specs/backend.md`        | Java 编码规范完整原文 + 项目补充约束与依赖红线                                                                                                                                        | ✅ 已导入（2026-12-02 同步「(2)」版，新增 §0 第 4 条 `/udp-aplt/` 前缀） |
| `.ai/specs/database.md`       | 数据库设计规范完整原文 + 字段速查/迁移脚本/自查清单                                                                                                                                       | ✅ 已导入                                                  |
| `.ai/specs/frontend.md`       | 前端代码开发规范完整原文                                                                                                                                                       | ✅ 已导入                                                  |
| `.ai/requirements/prd.md`     | 团队开发任务与产能管理系统 PRD                                                                                                                                                  | ✅ 已填写（V1.0 草案）                                         |
| `.ai/specs/api-contract.md`   | 接口契约：POST-only、`/udp-aplt/`、信封 code=200、错误码字典                                                                                                                      | ✅ 已按实际规范生成                                             |
| `.ai/deploy/deployment.md`    | 组织级发布流程模板（构建、配置、发布、回滚、checklist）                                                                                                                                   | ✅ 模板；本项目可执行流程见 `.ai/specs/deploy.md` 与说明书              |
| `.ai/prompts/*.md`            | 功能开发 / 代码审查 / 数据库设计提示词模板                                                                                                                                           | ✅ 已按实际技术栈更新                                            |
| `.ai/memory/decisions.md`     | 架构决策记录与开放问题清单                                                                                                                                                      | ✅ 13 条 ADR（ADR-001~013）+ 16 个开放问题（4 个已确认）              |
| `.ai/memory/changelog.md`     | AI 协作日志                                                                                                                                                            | ✅ 持续记录                                                 |
| `.ai/plans/`                  | AI 生成的实施计划                                                                                                                                                         | ✅ 已生成 2 份（全栈实现、认证与人员）                                  |
| `backend/`                    | Spring Boot 后端工程                                                                                                                                                   | ✅ 已实现，含 JUnit5 单测                                      |
| `frontend/team-capacity/`     | Vue2 前端工程                                                                                                                                                          | ✅ 已实现，统一接真实后端（ADR-010）                                 |
| `database/`                   | 迁移脚本与种子数据                                                                                                                                                          | ✅ 已实现（up/down 分离注释）                                    |
| `docs/`                       | 设计方案（`docs/design`）、UI 设计稿与图标库、测试方案与用例（`docs/test`）                                                                                                                | ✅ 已产出                                                  |
| `tests/`                      | 冒烟脚本：`api-smoke.py` / `api-smoke-task.py` / `ui-smoke.js`，辅助 `serve-dist.js` / `ui-exchange.js`                                                                    | ✅ 可重复执行                                                |
| `scripts/`                    | 构建辅助脚本                                                                                                                                                             | ✅ `gen-icons.js`（图标库生成与校验）                             |
| `deploy/`                     | **部署脚本套件**：`deploy.sh`（一键入口）、`release.sh`（打包）、`preflight.sh`（体检/装后验证）、`install.sh`（九步安装）、`rollback.sh`（回滚）+ `lib/common.sh`、`conf/` 模板、`tests/selftest.sh`（52 项自测） | ✅ 幂等可重跑，失败自动回退；用法见 `deploy/README.md`                  |
| `docs/deploy/`                | 《内网迁移部署说明书》v2.1（面向实施人员，含排障手册）、`部署打包一致性核查报告.md`                                                                                                                     | ✅ 已定稿                                                  |
| `dist-release/`               | 发布包产物：`team-capacity-<版本>.tar.gz` + `.sha256`（**交付时只传这两个**）                                                                                                        | ✅ 已产出 20261211 版，43 文件 / 42 项校验全过                      |

## 快速开始

> **前端 Node 版本要求**：仅支持 Node.js 18 / 20 / 22（推荐 22 LTS）。工程锁定 Webpack 3，Node 23+ 会因 `http_parser` 内部模块被移除而启动失败。切换命令：`nvm install 22 && nvm use 22`（**仓库内当前没有 `.nvmrc`**，需手动指定版本）；`dev` / `build` 脚本已内置 `--openssl-legacy-provider`，Node 17+ 无需额外处理。

1. **启动后端**（必做，前端不再有 mock 兜底 —— ADR-010）：
   ```bash
   # 数据库：team_capacity（MySQL 8.0），按 database/migrations 顺序执行建表与种子
   export TEAM_JWT_SECRET="<至少 32 位的密钥>"      # 缺失或过短会启动失败
   mvn -f backend/pom.xml spring-boot:run          # 监听 8081
   ```
2. **启动前端**：`cd frontend/team-capacity && npm run dev`，devServer 把 `/udp-aplt/**` 代理到 `http://localhost:8081`。
   - `npm run dev` 默认带 `--openssl-legacy-provider`（Node ≥17 跑 Webpack 3 必需）；Node 16 及以下用 `npm run dev:legacy`。
3. **验证**：`mvn -f backend/pom.xml test` 与 `npm --prefix frontend/team-capacity run build`。
4. 详细运行说明见 `backend/`（后端源码与 `application.yml`）；**打包与部署**见 `docs/deploy/内网迁移部署说明书.md`（面向实施人员）与 `deploy/README.md`（脚本说明）。
5. 未确认项仍记录在 `.ai/memory/decisions.md`，架构变更须先补 ADR。

### 打包与部署（三条命令） 

```bash
# ① 开发机：构建 → 打包（release.sh 会自检：校验/语法/关键文件，不过不出包）
cd backend && mvn clean package                    # 含全量单测，禁 -DskipTests
cd ../frontend/team-capacity && npm ci && npm run build
cd ../.. && ./deploy/release.sh --tar              # 产出 tar.gz + .sha256

# ② 传输：只传这两个文件
scp dist-release/team-capacity-<版本>.tar.gz* user@<目标机>:/tmp/

# ③ 目标机：校验 → 解包 → 部署 → 验证
sha256sum -c team-capacity-<版本>.tar.gz.sha256
tar -xzf team-capacity-<版本>.tar.gz && cd team-capacity-<版本>
sudo ./deploy.sh --db-pass 'MySQL 口令'            # 自检 → 九步安装 → 健康检查
sudo ./preflight.sh --verify --db-pass 'MySQL 口令' # 六项验证，全过即交付
```

目标机前置：**JDK 1.8**、MySQL 8.0（账号需建库建表权限）、nginx、systemd、时区 `Asia/Shanghai`、80 端口放行。建库建表由脚本自动完成，**不需要手工执行 SQL**。

失败会自动回退到上一版并拉起旧服务，修完直接重跑即可（幂等）。完整前置清单、升级、回滚与排障见 `docs/deploy/内网迁移部署说明书.md`。

### 常见报错：`No such module: http_parser`

Node.js 24（或 23+）下执行 `npm run dev` 会报该错误。原因是 Webpack 3 的 `webpack-dev-server` 依赖 `spdy` → `http-deceiver`，后者调用 Node 内部模块 `http_parser`，而 Node 23+ 已移除它。

处理方式（推荐）：

```bash
nvm use 22        # Windows 用 nvm-windows 同理；或直接使用 Node 22 LTS
npm run dev
```

不建议为规避此问题升级 Webpack 工具链——那会突破 `.ai/specs/frontend.md` 的技术栈锁定红线。

## 关键设计要点

- **规范原文优先**：`.ai/specs/` 保留三份规范的完整原文，AI 只能建议修订，不得擅自删改。
- **冲突显式化**：初版骨架的假设（成功码 0、RESTful 多方法、自增主键、可用 TIMESTAMP）与实际规范冲突，已全部按实际规范修正并记录在 `decisions.md`。
- **红线前置**：数据库禁 JOIN、接口只用 POST、技术栈锁定、发布配置安全等红线写入 `AGENTS.md` 与所有提示词模板，确保 AI 每次任务都能看到。
- **关注点分离**：`specs/` 存开发规范与接口契约，`requirements/` 存需求，`deploy/` 存部署打包规范，`memory/` 存决策记录，各自独立演进。
- **部署零卡点**：迁移执行自动绑定库名（避免 `ERROR 1046`）、升级先停服再换 jar、前端原子切换、参数以现有 env 为准、任何步骤失败自动回退上一版；装后用 `preflight.sh --verify` 六项验收，不依赖操作者记忆。
- **`.ai/` 必须进 Git**：与代码同仓提交，保证上下文与实现同步演进。
