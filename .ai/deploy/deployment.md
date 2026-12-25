# 部署与打包规范

> **硬约束**：涉及构建、打包、发布、配置变更、环境切换的任务必须遵守本文件。
> **落地细则请看 `.ai/specs/deploy.md`**（2026-12-08 新增）：本文件是**组织级发布流程模板**（含 TSF 灰度、`userMode`、CI 流水线等本项目尚未落地的项，故多处「待填写」）；`.ai/specs/deploy.md` 是**当前代码真实形态的可执行规范**（构建命令、环境变量清单、systemd unit、nginx 配置、健康检查口径、内网移植专项）。两者分工：**构建与运行细节以 `specs/deploy.md` 为准，发布审批与灰度策略以本文件为准**；如两处冲突，先按 `specs/deploy.md` 执行并回写本文件。
> 本文件为模板框架：已根据项目技术栈（Spring Cloud TSF / Java 1.8 / Vue 2.5）填入确定项，标注「待填写」处需按团队实际部署流程补充，补充后须经人工确认并回写本文件。

## 1. 构建规范

| 项 | 要求 | 备注 |
|---|---|---|
| 后端构建 | Maven + Java 1.8，`mvn clean package` | 发布前必须先通过单元测试（JUnit 5 + Mockito），禁止 `-DskipTests` 直发生产 |
| 后端产物 | 可执行 jar（Spring Boot 2.7.18） | jar 包名称不超过 64 个字符（依据 `.ai/specs/backend.md` §1.1 第 16 条） |
| 前端构建 | `npm run build`（Webpack 3.x） | Node 版本须与构建机兼容，注意 Webpack 3 对高版本 Node 的兼容问题（依据 `.ai/specs/frontend.md` §1） |
| 前端产物 | `dist/` 静态资源 | 产物须与源码同版本归档，禁止手工修改产物 |
| 依赖完整性 | 构建前确认依赖已声明 | 禁止依赖传递依赖偶然可用（依据 `.ai/specs/frontend.md` §10） |
| 版本号规则 | `待填写（如 Maven version 与 Git tag 对应）` | |

### 1.1 本地开发部署（已落地）

> 2026-12-08 校正：以下四条按当前代码实际形态重写（原条目引用了不存在的脚本名 `20261202120000_init_team_capacity.sql` 与不存在的环境变量 `DB_USERNAME`/`JWT_SECRET`）。完整清单见 `.ai/specs/deploy.md` §4.1 / §3.2。

1. 按 `database/migrations/` 的**文件名时间戳升序**执行（首个是 `20261203095900_create_database.sql` 建库），再按需执行 `database/seeds/`。
2. 设置 `TEAM_JWT_SECRET`（≥32 位，缺失则启动失败）与数据库口令（`SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD`，用于覆盖 yml 中的明文默认值）；禁止把口令写入 `application.yml` 后发布（见 `specs/deploy.md` §3.3）。
3. `mvn -f backend/pom.xml clean package`，使用 `-Dfile.encoding=UTF-8 -Duser.timezone=GMT+8` 启动 jar。
4. 前端只接真实后端（ADR-010，无 mock 兜底）：先起后端（8081），再 `npm --prefix frontend/team-capacity run dev`，devServer 代理 `/udp-aplt/**` 到 8081。
5. 冒烟顺序：登录 → 人员列表 → 任务列表 → 产能总览 → 人员负载 → 配置读取。

## 2. 环境与配置

| 环境 | 用途 | 配置来源 | 备注 |
|---|---|---|---|
| dev | 开发联调 | `待填写` | 对应 `userMode`：`d`/`b` |
| sandbox | 沙箱 | `待填写` | 对应 `userMode`：`s` |
| gray | 灰度 | `待填写` | 对应 `userMode`：`t` |
| prod | 生产 | `待填写` | 对应 `userMode`：`p` |

运行环境基线：Kunpeng-920（aarch64），2 核 4 GB，Java 8（来源：`.ai/context/dependencies.md` §6）。

配置红线（依据 `.ai/specs/backend.md` §3.1、`.ai/specs/database.md`「安全设计原则」）：

- 【强制】敏感信息（密码、密钥等）**禁止明文写入配置文件**，须通过加密配置或配置中心下发。
- 【强制】测试、演练、生产环境的数据库用户权限设置保持一致；权限按最小分配原则。
- 【强制】JVM 统一启动参数：`-Dfile.encoding=UTF-8`、`-Duser.timezone=GMT+8`（依据 `.ai/specs/backend.md` §6.1 / §6.3）。
- 【禁止】跨环境混用配置文件；配置文件按环境拆分（如 `application-{env}.yml`）。

## 3. 数据库变更发布顺序

1. **先执行** `database/migrations/` 迁移脚本（up 部分），确认执行成功。
2. **再发布**应用（应用兼容新旧表结构）。
3. 回滚时**先回滚应用**，再评估是否执行 down 迁移脚本。
4. 【禁止】破坏性变更（删表、删字段、改类型）未经人工审批直接发布（依据 `.ai/specs/database.md`「迁移脚本规范」）。
5. 【禁止】大表变更未评估锁表影响直接执行。

## 4. 前端部署要点

- 【强制】路由为 `history` 模式，服务器必须配置回退规则（所有未匹配路径指向 `index.html`）。
- 【强制】接口路径 `/udp-aplt/` 的反向代理转发规则须与后端网关一致，禁止带前导/尾随空格。
- nginx 回退配置示例：

```nginx
location / {
  try_files $uri $uri/ /index.html;
}
```

- `待填写`：静态资源 CDN / 缓存策略、gzip 配置等。

## 5. 发布流程

1. **构建**：按 §1 执行，产物归档。
2. **部署**：`待填写（Spring Cloud TSF 1.46.20 的发布方式：控制台发布 / CI 流水线）`。
3. **健康检查**：`待填写（健康检查接口与判定标准）`。
4. **灰度**：`待填写`（前端运行态由 `userMode` 控制：`t`=灰度态，见 `.ai/specs/frontend.md` §8）。
5. **全量发布**：确认灰度指标正常后全量。

## 6. 回滚预案

- 回滚触发条件：`待填写（如健康检查失败、核心接口错误率阈值）`。
- 回滚步骤：`待填写（应用回滚 → 配置回滚 → 数据库 down 迁移评估）`。
- 回滚时限：`待填写`。

## 7. 发布 checklist

发布前逐项自查：

- [ ] 单元测试与集成测试全部通过
- [ ] 新增依赖已声明（`pom.xml` / `package.json`）并更新 `.ai/context/dependencies.md`
- [ ] 数据库迁移脚本（up）已在目标环境执行成功，down 脚本可回滚
- [ ] 敏感配置走加密配置 / 配置中心，无明文
- [ ] JVM 启动参数符合 §2 规定
- [ ] 前端 history 回退与 `/udp-aplt/` 代理规则已配置
- [ ] 健康检查通过后才切流量
- [ ] 回滚预案已确认，可执行
- [ ] 版本号与 Git tag 对应，产物已归档
