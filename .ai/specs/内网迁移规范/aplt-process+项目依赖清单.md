# aplt-process 项目依赖清单

本文档根据 `aplt-process/pom.xml` 文件整理，列出了项目中引用的所有主要依赖项。

## 依赖详情

| GroupId                   | ArtifactId                             | Version                                | 描述                                |
| :------------------------ | :------------------------------------- | :------------------------------------- | :---------------------------------- |
| **父项目与核心管理**      |                                        |                                        |                                     |
| com.tencent.tsf           | spring-cloud-tsf-dependencies          | 1.46.20-SpringCloud2021-RELEASE        | (Parent) TSF 微服务依赖管理         |
| com.bocsoft.dbsp          | central-level-dependencies             | ${dbsp.version} (3.7.7.6-RELEASE)      | (BOM) DBSP 平台核心依赖管理         |
| com.amazonaws             | aws-java-sdk-bom                       | 1.12.261                               | (BOM) AWS SDK 依赖管理              |
| **核心框架与Web**         |                                        |                                        |                                     |
| org.springframework.boot  | spring-boot-starter-test               | (由父POM管理)                          | Spring Boot 测试启动器              |
| org.mybatis.spring.boot   | mybatis-spring-boot-starter            | 2.2.2                                  | MyBatis Spring Boot 启动器          |
| com.baomidou              | mybatis-plus-boot-starter              | 3.4.1                                  | MyBatis-Plus 启动器                 |
| com.baomidou              | dynamic-datasource-spring-boot-starter | 3.2.0                                  | 动态数据源启动器                    |
| **数据库与持久层**        |                                        |                                        |                                     |
| mysql                     | mysql-connector-java                   | 8.0.33                                 | MySQL 数据库驱动                    |
| com.gbase.jdbc            | gbase-connector-java                   | 8.3.81.53-build55.5.5-bin              | GBase 数据库驱动                    |
| com.alibaba               | druid                                  | 1.2.28                                 | Druid 数据库连接池                  |
| org.mybatis               | mybatis                                | 3.5.6                                  | (强制版本) MyBatis 核心包           |
| org.mybatis.generator     | mybatis-generator-core                 | 1.3.6                                  | MyBatis 代码生成器核心              |
| com.baomidou              | mybatis-plus-generator                 | 3.4.1                                  | MyBatis-Plus 代码生成器             |
| javax.persistence         | persistence-api                        | 1.0                                    | JPA 持久化 API                      |
| **大数据与云服务**        |                                        |                                        |                                     |
| org.apache.hive           | hive-jdbc                              | ${hive.version} (3.1.3-TBDS-5.3.1.2)   | Hive JDBC 驱动                      |
| org.apache.hadoop         | hadoop-client                          | ${hadoop.version} (3.2.2-TBDS-5.3.1.2) | Hadoop 客户端                       |
| com.amazonaws             | aws-java-sdk-s3                        | ${awsjavasdk.version} (1.12.261)       | AWS S3 SDK                          |
| com.tcecloudapi           | tcecloud-sdk-java                      | 3.1.6-patch03                          | 腾讯云 TCE SDK                      |
| **分布式与协调**          |                                        |                                        |                                     |
| org.apache.curator        | curator-recipes                        | 5.1.0                                  | Curator 高级封装 (如分布式锁)       |
| org.apache.curator        | curator-framework                      | 5.1.0                                  | Curator 核心框架                    |
| org.apache.curator        | curator-client                         | 5.1.0                                  | Curator 客户端                      |
| com.bocsoft.berc          | berc-registry-sofa-tsf-support         | 3.7.5.4-RELEASE                        | SOFA/TSF 注册中心支持               |
| **工具类库**              |                                        |                                        |                                     |
| cn.hutool                 | hutool-all                             | 5.8.22                                 | Hutool Java 工具集                  |
| com.alibaba               | fastjson                               | 1.2.83                                 | Fastjson JSON 解析器                |
| joda-time                 | joda-time                              | 2.10                                   | Joda-Time 日期时间库                |
| commons-lang              | commons-lang                           | 2.6                                    | Apache Commons Lang 工具库          |
| commons-io                | commons-io                             | 2.14.0                                 | Apache Commons IO 工具库            |
| org.apache.commons        | commons-compress                       | 1.26.0                                 | Apache Commons Compress 压缩解压库  |
| commons-net               | commons-net                            | 3.9.0                                  | Apache Commons Net 网络工具 (FTP等) |
| org.apache.httpcomponents | httpcore                               | 4.4.1                                  | Apache HTTP Core                    |
| com.jcraft                | jsch                                   | 0.1.55                                 | JSch SSH 客户端                     |
| jaxen                     | jaxen                                  | 1.2.0                                  | XPath/XSLT 引擎                     |
| org.apache.velocity       | velocity-engine-core                   | 2.3                                    | Velocity 模板引擎                   |
| **文档与报告**            |                                        |                                        |                                     |
| com.itextpdf              | itextpdf                               | 5.5.13.3                               | iText PDF 生成库                    |
| com.alibaba               | easyexcel                              | 3.0.5                                  | EasyExcel Excel 处理库              |
| **安全与加密**            |                                        |                                        |                                     |
| org.bouncycastle          | bcprov-jdk15to18                       | 1.78.1                                 | Bouncy Castle 加密 provider         |
| com.auth0                 | java-jwt                               | 3.8.3                                  | JWT (JSON Web Token) 库             |
| com.bocsoft.security      | keyManager                             | 1.0                                    | 密钥管理组件                        |
| com.bocsoft.security      | BocLib                                 | 1.1.6                                  | 银行安全库                          |
| **DBSP 平台组件**         |                                        |                                        |                                     |
| com.bocsoft.dbsp          | dbsp-base-msg-app                      | (由BOM管理)                            | DBSP 消息应用基础包                 |
| com.bocsoft.dbsp          | dbsp-transaction-forward-core          | (由BOM管理)                            | DBSP 交易转发核心包                 |
| com.bocsoft.dbsp          | dbsp-property-decipher-starter         | (由BOM管理)                            | DBSP 属性解密启动器                 |
| com.bocsoft.dbsp          | dbsp-base-log4j2                       | (由BOM管理)                            | DBSP Log4j2 日志基础包              |
| **开发辅助**              |                                        |                                        |                                     |
| org.projectlombok         | lombok                                 | (由父POM管理)                          | Lombok 代码简化工具                 |
| com.newstrength.bi        | bi-util                                | 8.3.81.53-build55.5.5-bin              | BI 工具类库                         |
| **测试相关**              |                                        |                                        |                                     |
| org.junit.jupiter         | junit-jupiter-api                      | 5.9.1                                  | JUnit 5 API                         |
| org.junit.vintage         | junit-vintage-engine                   | 5.8.1                                  | JUnit 5 兼容旧版本引擎              |
| org.mockito               | mockito-core                           | 4.0.0                                  | Mockito 核心库                      |
| org.mockito               | mockito-junit-jupiter                  | 4.0.0                                  | Mockito JUnit 5 集成                |
| net.bytebuddy             | byte-buddy                             | 1.11.22                                | Byte Buddy 字节码操作库             |
| org.easymock              | easymock                               | 3.4                                    | EasyMock 模拟测试库                 |