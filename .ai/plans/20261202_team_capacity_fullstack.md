# 实施计划：团队开发任务与产能管理系统前后端补齐

日期：2026-12-02　|　状态：已完成（待人工 Review）

## 目标

按 PRD V1.0 与三份规范补齐后端 Java 工程、数据库脚本，并将前端从纯 mock 接入真实后端，同时保留本地无后端演示能力。

## 范围

- 后端：Maven/Spring Boot 骨架、统一信封、全局异常、JWT 认证、权限校验、人员/任务/产能/配置/重置接口。
- 数据库：初始化迁移（up/down）、演示种子数据，遵循禁 JOIN/外键/DB 端计算。
- 前端：axios mock/api 双模式、请求头注入、配置接口改 POST、按钮权限收敛、code 判断补强。
- 验证：JUnit5 + Mockito 单测、`mvn package`、`npm run build`。

## 实施顺序

1. 后端工程骨架：`pom.xml`、`application.yml`、启动类，敏感配置环境变量化。
2. 数据库：`20261202120000_init_team_capacity.sql`、`V1__seed_team_capacity.sql`。
3. 后端分层：常量/工具 → 实体/Mapper → DTO/VO → Service → Controller → 拦截器/全局异常。
4. 前端：环境与代理配置 → axios 拦截器 → API 函数 → 页面权限与 code 判断。
5. 测试与文档：单元测试、构建验证、README/契约/ADR/日志回写。

## 验证结果

- `mvn test`：通过（CapacityCalculatorTest、PersonServiceImplTest、TaskServiceImplTest）。
- `mvn package`：通过，产物 `backend/target/aplt-team-capacity.jar`。
- `npm run build`：通过，产物 `frontend/team-capacity/dist/`。
- 未做真实 MySQL 联调（本机未确认数据库账号），需按 backend/README.md 配置后人工冒烟。

## 已知限制

- TSF 启动器因缺少可用私服坐标未集成；上 TSF 前需走 ADR。
- Excel 批量导入导出（TM-08，P1）本次未实现。
- PRD 开放问题 Q1（工作量区间归属）按 mock 口径实现：任务计划区间与统计区间重叠即整体计入。
