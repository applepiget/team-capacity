# 项目开发环境依赖与配置清单

## 核心框架版本

| 组件             | 版本                             | 说明           |
| ---------------- | -------------------------------- | -------------- |
| Java             | 1.8                              | JDK 版本       |
| Spring Boot      | 2.7.18                           | 基础框架       |
| MySQL            | 8.0.33-v24-txsql-22.6.0-20240417 | 数据库         |
| Spring Cloud TSF | 1.46.20-SpringCloud2021-RELEASE  | 腾讯微服务框架 |
| MyBatis-Plus     | 3.4.1                            | ORM 增强       |
| Druid            | 1.2.28                           | 数据库连接池   |
| FastJSON         | 1.2.83                           | JSON 处理      |
| Hutool           | 5.8.22                           | 工具包         |
| Lombok           | 1.18.30                          | 代码简化       |
| JUnit Jupiter    | 5.9.1                            | 单元测试       |
| Mockito          | 4.0.0                            | Mock 框架      |



---

## 全部依赖清单

### 1. 基础工具类

| 依赖            | 版本            | 说明                 |
| --------------- | --------------- | -------------------- |
| hutool-all      | 5.8.22          | 通用工具包           |
| fastjson        | 1.2.83          | JSON 序列化/反序列化 |
| lombok          | -               | 代码简化             |
| joda-time       | 2.10            | 日期时间处理         |
| commons-lang    | 2.6             | Apache Commons Lang  |
| commons-io      | 2.14.0          | Apache Commons IO    |
| commons-net     | 3.8.0-a / 3.9.0 | FTP 客户端           |
| jaxen           | 1.2.0           | XPath 处理           |
| httpcore        | 4.4.1           | HTTP Core            |
| okhttp          | 2.5.0           | HTTP 客户端          |
| okio            | 2.5.0           | OkHttp 依赖          |
| persistence-api | 1.0             | JPA API              |

### 2.数据库相关

| 依赖                                   | 版本   | 说明                    |
| -------------------------------------- | ------ | ----------------------- |
| mysql-connector-java                   | 8.0.33 | MySQL 驱动              |
| druid                                  | 1.2.28 | 数据库连接池            |
| mybatis-spring-boot-starter            | 2.2.2  | MyBatis 集成            |
| mybatis-plus-boot-starter              | 3.4.1  | MyBatis-Plus            |
| mybatis-plus-generator                 | 3.4.1  | MyBatis-Plus 代码生成器 |
| mybatis-generator-core                 | 1.3.6  | MyBatis 代码生成器      |
| dynamic-datasource-spring-boot-starter | 3.2.0  | 多数据源支持            |
| velocity-engine-core                   | 2.3    | 模板引擎                |

### 3.文件处理

| 依赖              | 版本     | 说明            |
| ----------------- | -------- | --------------- |
| itextpdf          | 5.5.13.3 | PDF 生成        |
| easyexcel         | 3.0.5    | Excel 处理（M-06；传递带入 20 个 jar，明细与内网备料见 `.ai/specs/deploy.md` §1.4） |
| commons-compress  | 1.26.0   | 压缩工具        |
| jsch              | 0.1.55   | SSH/SFTP 客户端 |
| file-transfer-sdk | 3.3.13   | 文件传输 SDK    |

> 本表只登记**直接声明**的依赖。`easyexcel` 的传递树里 `ehcache` / `slf4j-api` / `cache-api` 三个版本被 Spring Boot BOM 改写，`jaxb-runtime` 由范围取值——这些不写在本表，写在上行指向的 `deploy.md` §1.4（按 `mvn dependency:tree` 实测维护）。

### 4.安全认证

| 依赖     | 版本  | 说明     |
| -------- | ----- | -------- |
| java-jwt | 3.8.3 | JWT 处理 |

### 5.测试框架

| 依赖                       | 版本    | 说明             |
| -------------------------- | ------- | ---------------- |
| junit-jupiter-api          | 5.9.1   | JUnit 5          |
| junit-vintage-engine       | 5.8.1   | JUnit 4 兼容     |
| mockito-core/junit-jupiter | 4.0.0   | Mock 框架        |
| byte-buddy                 | 1.11.22 | Bytecode 操作    |
| easymock                   | 3.4     | EasyMock         |
| spring-boot-starter-test   | -       | Spring Boot 测试 |

### 6.运行环境

服务端运行环境：Kunpeng-920（aarch64），2 核 4 GB，Java8

前端构建/开发环境：Node.js 18 / 20 / 22（推荐 22 LTS），npm 10+。
- 工程锁定 Webpack 3.12.0 + webpack-dev-server 2.11.5，间接依赖 `http-deceiver` 使用已废弃的 `process.binding('http_parser')`。
- Node.js 23 及以上版本已移除该内部模块，执行 `npm run dev` 会报 `No such module: http_parser`；Node 17+ 还需 `NODE_OPTIONS=--openssl-legacy-provider`（已在 npm scripts 中配置）。
- 版本约束同时固化在 `frontend/team-capacity/package.json` 的 `engines`、`.nvmrc` 与 `build/check-node.js` 启动前校验中。