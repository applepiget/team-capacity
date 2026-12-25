# 内网迁移适配（TSF / 内网平台依赖对齐）

本目录放**内网专用**的构建与配置文件，`backend/pom.xml` 与 `backend/src/main/resources/application.yml`
**原样保留、未做任何修改**。

| 文件 | 作用 |
|---|---|
| `pom-intranet.xml` | 内网构建版 POM，parent = `com.tencent.tsf:spring-cloud-tsf-dependencies:1.46.20-SpringCloud2021-RELEASE`，含 `<repositories>` / `<pluginRepositories>` 段 |
| `application-intranet.yml` | 内网 profile 配置（`spring.profiles.active=intranet` 时生效） |
| `settings-intranet.xml` | 内网 Maven settings 模板（私服地址 + 账号 + mirror），**内含 CHANGE-ME 占位，填完不要提交** |
| `README.md` | 本文件：用法、映射关系、待确认清单 |

依据：`.ai/specs/内网迁移规范/`（`pom.xml`、`application-dev.yml`、`application.yml`，来自内网 `aplt-process`）。

---

## 一、为什么另放一份，而不是直接替换本地 POM

本地 `backend/pom.xml` 用 `spring-boot-starter-parent:2.7.18`，开发机本地仓库可直接构建、跑测试。
内网 POM 的 parent 是 `com.tencent.tsf:spring-cloud-tsf-dependencies`，依赖 `com.bocsoft.dbsp` 等**私服坐标**——
本机 `~/.m2/repository` 里没有 `com/tencent`、`com/bocsoft`、`com/bes`，也没有 mirror，直接替换会导致：

- `mvn clean package` / `mvn test` 全部失败（父 POM 解析不到）
- `deploy/release.sh` 的打包链路中断

所以采用「双轨」：本地不动，内网另用本目录两份文件。

---

## 二、内网依赖与本项目的对应关系

| 内网 aplt-process | 本项目内网版 | 说明 |
|---|---|---|
| parent `spring-cloud-tsf-dependencies:1.46.20-SpringCloud2021-RELEASE` | 同（照搬） | 实测内网平台运行 Spring Boot **2.7.18**，与本项目本地一致 |
| BOM `central-level-dependencies:3.7.7.6-RELEASE` | 同（照搬，排除 redis autoconfigure/starter） | DBSP 平台依赖管理 |
| `org.mybatis:mybatis` 强制 3.5.6 | 同 | 照搬 |
| `mysql:mysql-connector-java:8.0.33` | 同 | 内网坐标；本地用的 `com.mysql:mysql-connector-j` 是同一驱动 |
| `druid:1.2.28` / `mybatis-plus:3.4.1` / `hutool:5.8.22` / `fastjson:1.2.83` / `java-jwt:3.8.3` / `easyexcel:3.0.5` | 同 | 版本全部对齐 |
| `dbsp-property-decipher-starter` | 引入 | 口令写成 `BENC(...)` 时由 HSM 解密；默认未启用 |
| `berc-registry-sofa-tsf-support:3.7.5.4-RELEASE` | 引入 | SOFA/TSF 注册中心适配 |
| `gbase` / `hive` / `hadoop` / `aws-s3` / `tcecloud` / `curator` / `itextpdf` / `jsch` / `keyManager` / `BocLib` / `bi-util` / `dynamic-datasource` / `dbsp-base-msg-app` / `dbsp-transaction-forward-core` | **不引** | 均为平台自身业务依赖，本项目不使用 |
| `spring.datasource.druid.tdsql.*`（dynamic-datasource 多数据源） | 映射为 `spring.datasource.*` | 本项目 `DataSourceConfig` 读标准结构，单数据源 |
| `server.port: 18081` | 保持 `8081` | 部署脚本与 nginx 反代按 8081；平台占 18081 不冲突 |
| `spring.cloud.sofa.*` | 照搬环境级参数（instanceid / acvip / ldc / registry），`register-enabled: false`、`subscribe-enabled: true` | 与平台一致：不注册到 TSF |
| HSM / DBSP 解密段 | 以**注释**形式提供 | 启用需运维发放凭证，见待确认第 5 条 |
| `log4j2`（`dbsp-base-log4j2`） | **未引入**，保留 logback（`logback-spring.xml`） | 见待确认第 7 条 |

---

## 三、构建内网包

前提：**能访问内网 Maven 私服**（或已把私服依赖同步到本地仓库）。
私服地址与账号两处填法，任选其一：

**方式 A（推荐，账号不落 pom）**：编辑 `settings-intranet.xml` 两处 `CHANGE-ME`
（`<servers>/<server>` 的账号、`<mirrors>/<mirror>` 的地址），然后带 `-s`：

```bash
cd <仓库根>
mvn -s deploy/intranet/settings-intranet.xml \
    -f deploy/intranet/pom-intranet.xml clean package
# 产物：backend/target-intranet/team-capacity.jar
```

**方式 B**：直接改 `pom-intranet.xml` 里的 `<intranet.repo.url>` 为私服地址
（账号仍需通过 `~/.m2/settings.xml` 的 `<server>` 提供，id 用 `intranet-repo`）：

```bash
mvn -f deploy/intranet/pom-intranet.xml clean package
```

说明：
- mirrorOf=`*` 会把中央仓库和 pom 里的 `intranet-repo` 都转给私服，所以方式 A 下 pom 的占位 URL 无需改
- 用 `-s` 时不再读 `~/.m2/settings.xml`，如私服需本地仓库路径/代理，把对应段合并进 `settings-intranet.xml`
- 若需在内网侧构建，把整个仓库（或 `backend/` + `deploy/intranet/`）拷过去执行同一条命令
- **`settings-intranet.xml` 含账号密码，填完不要提交**；可在 `.gitignore` 加一行，或构建后删除

---

## 四、在内网启用

```bash
# 1) 用内网构建的 jar 替换部署目录中的 jar
cp backend/target-intranet/team-capacity.jar /opt/team-capacity/app/team-capacity.jar

# 2) 给 env 追加 profile（EnvironmentFile 会加载所有变量）
echo 'SPRING_PROFILES_ACTIVE=intranet' >> /opt/team-capacity/team-capacity.env

# 3) 重启并验证
systemctl restart team-capacity
journalctl -u team-capacity -n 60 --no-pager
sudo ./preflight.sh --verify --db-pass '口令'
```

注意：`install.sh --force-env` 重建 env 时会**丢掉**手工追加的 `SPRING_PROFILES_ACTIVE`，重建后要补回。

---

## 五、待确认与遗漏（必须逐条落地）

1. **内网 Maven 依赖来源（最关键）**：本机无 `com.tencent.tsf` / `com.bocsoft` / `com.bes` 任何制品，也没有 `~/.m2/settings.xml` mirror。`pom-intranet.xml` 已含 `<repositories>`/`<pluginRepositories>` 段（占位 `${intranet.repo.url}`），`settings-intranet.xml` 已备好 mirror 与账号位；**仍需你提供私服地址 + 账号（或离线仓库路径）**，填两处 `CHANGE-ME` 即可构建。无此信息本方案无法落地。
2. **TSF 应用标识**：`E34403000001` 是平台自己的应用编号，`team-capacity` 需向 TSF 运维申请自己的应用名/编号，替换 `spring.application.name`。
3. **是否强制接入 TSF 注册**：当前配置与平台一致为「不注册、只订阅」（`register-enabled: false`）。若内网要求所有应用注册纳管（控制台可见、可被网关路由），需改 `true`，并确认服务名/分组/路由/网关登记。
4. **BES 容器**：日志显示平台运行在 BES（`bes-lite-spring-boot-2.x-starter`），但内网 `pom.xml` 未显式声明，推测由 TSF 父 POM 或启动脚本注入。需确认 `team-capacity` 是否也必须换 BES 容器（若是：需排除内嵌 Tomcat、加 BES starter，启动方式也要改）。
5. **HSM 证书与凭证**：aplt-process 此前正是因加密机证书不受信任（`PKIX path building failed`）启动失败。若启用加密配置，需先修证书链，并向运维申请 `team-capacity` 专用的 `secretId` / `secretKey` / `rootCert`，不能沿用 `UDP-APLT` 的。
6. **数据库**：内网 TDSQL 上需新建 `team_capacity` 库与账号（`aplt_dev` 是平台的库，不能连）。表结构仍由 `db/migrations` 7 个脚本创建，口令由 DBA 提供。
7. **日志实现**：平台用 log4j2（`dbsp-base-log4j2`，且在 `mybatis-spring-boot-starter` 中排除了 `logback-classic`），本项目用 logback。当前保留 logback；若内网**强制统一 log4j2**，需引入 `dbsp-base-log4j2`、排除 `spring-boot-starter-logging` 的 logback，并把 `logback-spring.xml` 改写为 `log4j2.xml`。
8. **配置中心覆盖**：TSF Consul 远程配置（`config/application/<应用名>/...`）会覆盖本地同名 key。需确认远程没有冲突配置，或按内网规范把 `application-intranet.yml` 托管到配置中心。
9. **启动方式 / agent**：TSF 常有 `-javaagent` 或特定 JVM 参数要求，需运维提供启动模板，再决定是否改写 `deploy/conf/team-capacity.service`。
10. **端口与网关**：平台占 18081，本项目 8081 不冲突；80 反代或统一网关（若有）需登记路由。
11. **JDK**：内网为 `1.8.0_242`，本项目要求 1.8，兼容。无需改动。
12. **测试**：本地缺内网依赖，`mvn test` 需在内网环境（或私服可达时）执行；本地回归仍用原 `backend/pom.xml`。
13. **方案前提**：本方案假设内网接受「独立部署的 Spring Boot 应用」，只在依赖与配置上对齐。若内网强制要求改造为 TSF 微服务（注册、配置中心、网关、BES 容器全套），那是架构变更，需另立方案与 ADR，不能只靠这两份文件解决。
