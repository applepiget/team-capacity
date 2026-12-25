# 项目上下文总览

> 本文件提供项目全局背景，是 AI 每次任务的必读文件。完整依赖清单见 `.ai/context/dependencies.md`，规范细节见 `.ai/specs/`。

## 项目定位

- **项目名称**：`udp_aplt_web`（前端）/ 配套的 Java 后端服务
- **一句话描述**：基于 Spring Boot + Vue 2 的企业内部 Web 应用，前后端通过统一响应信封交互，数据库采用 TDSQL（MySQL 兼容）
- **目标用户**：`待填写（按 PRD 补充）`
- **项目边界**：
  - 仅面向桌面宽屏，不做移动端适配
  - 不做国际化，全部中文文案硬编码
  - 前端不使用 TypeScript，与既有工程保持一致
  - 数据库只做 ACID 关系数据持久化，不承担计算

## 技术栈

> 以下版本为规范与依赖清单的当前快照。**升级框架属跨团队决策，必须走 ADR**，不得在业务迭代中擅自升级。

### 后端

| 项 | 选型 | 版本 | 备注 |
|---|---|---|---|
| 语言 | Java | 1.8（JDK） | |
| 基础框架 | Spring Boot | 2.7.18 | |
| 微服务框架 | Spring Cloud TSF | 1.46.20-SpringCloud2021-RELEASE | 腾讯微服务框架 |
| ORM | MyBatis-Plus | 3.4.1 | 含 generator 3.4.1 |
| 连接池 | Druid | 1.2.28 | |
| 多数据源 | dynamic-datasource-spring-boot-starter | 3.2.0 | |
| JSON | FastJSON | 1.2.83 | 已规避 ≤1.2.59 漏洞 |
| 工具包 | Hutool | 5.8.22 | 另有 commons-lang 2.6 / commons-io 2.14.0 / joda-time 2.10 |
| 代码简化 | Lombok | 1.18.30 | |
| 认证 | java-jwt | 3.8.3 | |
| 文件处理 | easyexcel 3.0.5 / itextpdf 5.5.13.3 / jsch 0.1.55 / commons-compress 1.26.0 | | |
| 模板引擎 | velocity-engine-core | 2.3 | 代码生成器用 |

### 数据库

| 项 | 选型 | 备注 |
|---|---|---|
| 数据库 | MySQL 8.0.33-v24-txsql-22.6.0-20240417（TDSQL） | OLTP 场景 |
| 存储引擎 | InnoDB（显式指定） | |
| 字符集 / 排序规则 | `utf8mb4` / `utf8mb4_bin`（显式指定） | |
| 隔离级别 | `READ-COMMITTED`，`AUTOCOMMIT=1` | |
| 驱动 | mysql-connector-java 8.0.33 | |
| **关键约束** | 禁 JOIN、禁外键、禁数据库端函数运算、禁存储过程/视图/触发器 | 详见 `.ai/specs/database.md` |

### 前端

| 项 | 选型 | 版本 | 备注 |
|---|---|---|---|
| 框架 | Vue（SPA） | 2.5.x | |
| 路由 | vue-router | 3.x，`mode: 'history'` | 服务端需配合 history 回退 |
| 状态管理 | Vuex | 3.x | 全局登录态、用户信息、运行态 |
| UI 组件库 | element-ui | 2.4.x | 全站唯一 UI 库，禁止引入第二套 |
| HTTP | axios | 统一封装在 `src/plugins/axios.js` | 全站唯一请求出口 |
| 构建 | Webpack 3.x + vue-loader 13.x（vue-cli 2 模板） | 别名 `@` → `src` | |
| 语言 | JavaScript（ES6+） | 不使用 TypeScript | |
| 国际化 | 无 | 中文文案硬编码 | |
| 运行环境 | Node >= 6 | 注意 Webpack 3 对高版本 Node 的兼容 | |

### 测试

| 项 | 选型 | 版本 |
|---|---|---|
| 单元测试 | JUnit Jupiter | 5.9.1 |
| Mock | Mockito | 4.0.0 |
| Spring 测试 | spring-boot-starter-test | 由 BOM 管理 |
| 其他 | junit-vintage-engine 5.8.1 / byte-buddy 1.11.22 / easymock 3.4 | 存量 |

### 运行环境基线

> 来源：`.ai/context/dependencies.md` §6「运行环境」，2026-12-02 同步。

| 项 | 值 |
|---|---|
| CPU 架构 | Kunpeng-920（aarch64） |
| 资源规格 | 2 核 4 GB |
| Java | 8 |

### 接口约定（速览）

| 项 | 约定 |
|---|---|
| 请求方法 | **仅 POST**（文件上传除外，少数历史 GET 场景见规范） |
| 路径前缀 | `/udp-aplt/{域}/{方法}` |
| 参数 | JSON body，禁止拼查询串 |
| 统一信封 | `{ "code": 200, "msg": "操作成功！", "data": {} }` |
| 成功码 | **200** |
| 关键错误码 | 1009 登录失效 / 1014 角色冲突 / 1001 参数非法 / 5001 系统错误 |
| 超时 | 统一 900000ms（15 分钟） |

## 术语表（Glossary）

| 术语 | 定义 |
|---|---|
| TSF | 腾讯微服务框架（Spring Cloud TSF） |
| TDSQL | 腾讯分布式数据库，MySQL 兼容，面向 OLTP |
| udp-aplt | 接口路径统一前缀；前端工程名 `udp_aplt_web` |
| userMode | 运行态：`s`=沙箱态、`d`/`b`=开发态、`t`=灰度态、`p`=运行态 |
| ADR-0003 | 统一响应信封决策（`code`/`msg`/`data`） |
| DO / BO / DTO / VO | Java 领域模型后缀：数据对象 / 业务对象 / 传输对象 / 视图对象 |
| POJO | DO / DTO / BO / VO 的统称，禁止命名为 `xxxPOJO` |

## 当前状态

- **阶段**：M1 + M2 主体功能已实现，M3 的 Excel 导入导出待后续迭代
- **规范状态**：前端规范 V1.0「待评审」；Java 规范为精简版（强制条目完整，软性建议已合并）；数据库规范已整合
- **已完成模块**：人员管理、任务管理、产能看板/预警/趋势、人员负载、配置管理、登录与权限校验、数据库迁移与种子数据；前端统一接真实后端（ADR-010，2026-12-07 取消 mock 双模式）
- **进行中模块**：Excel 批量导入导出（P1）、部署规范中 TSF 发布与健康检查细节待补充
