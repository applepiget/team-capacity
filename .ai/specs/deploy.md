# 打包与部署规范（Java 后端 + 静态前端）

> **硬约束**：涉及构建、打包、部署、环境切换、内网移植的任务必须遵守本文件。
> 上游依据：`.ai/specs/backend.md`（§3.1 配置、§6.1 字符集、§6.3 时区、§1.1 第 16 条 jar 名长度）、`.ai/specs/database.md`（迁移与安全）、`.ai/specs/frontend.md`（§1 Node 版本）、`ADR-010`（前端只接真实后端）、`ADR-011`（产能零表）。
> 与组织级流程的关系：`.ai/deploy/deployment.md` 是**组织发布流程模板**（含 TSF 灰度、`userMode` 等本项目未落地项，多处「待填写」）；**本文件是可执行的落地规范**，描述当前代码的真实形态。两者冲突时，构建与运行细节以本文件为准，发布审批与灰度策略以组织模板为准。
> 标签说明：【强制】必须遵守；【禁止】不得出现；【约定】团队惯例，建议遵守。
> 版本：v1.2　日期：2026-12-09　适用范围：`backend/`（Spring Boot 单体 jar）+ `frontend/team-capacity/`（Webpack 3 静态产物）+ `database/`（脚本）
> v1.1 变更：新增 §1.4「新增依赖的传递树（easyexcel 3.0.5 实测）」，补 §8.1 / §10 对应引用与验收项。
> v1.2 变更（M-06 收尾补齐）：①新增 §3.5「文件上传限制（三层）」——`spring.servlet.multipart` 从未写入本文件，运维照旧文档部署会不知道有 5MB 上限；②§5.2 补 `java.io.tmpdir` 要求（>1MB 上传会落盘到该目录）；③§6.2 的 `client_max_body_size 20m` 补因果说明，明确它与应用 6MB 的关系；④§1.2 补 dist 体积参考与「构建完成 ≠ 命令退出」的 CI 陷阱；⑤§0 登记 easyexcel 3.0.5 为锁定基线；⑥§10 checklist 补两条；⑦§3.3 / §11 第 1 条记录「明文口令」的接受决策与失效条件（2026-12-09）；⑧新增 `deploy/` 脚本套件（`release.sh` / `preflight.sh` / `install.sh` / `rollback.sh`），落地流程见 `docs/deploy/内网迁移部署说明书.md`。

---

## 0. 版本基线（不得自行变更）

| 组件 | 基线 | 说明 |
|---|---|---|
| JDK | **1.8**（构建与运行一致） | `pom.xml` `java.version=1.8`；构建机与目标机大版本必须相同，8u 小版本允许差异 |
| Maven | 3.6+ | 本项目**无 `mvnw`**，依赖构建机自带 Maven |
| Spring Boot | 2.7.18 | jar 内已内嵌 Tomcat 9.0.83 |
| easyexcel | **3.0.5**（锁定） | M-06 数据交换的 Excel 读写实现，`pom.xml` 直接声明。**禁止升级**：`TaskSheetParser` 按 3.0.5 的 `ExcelCommonException` / `ExcelAnalysisException` 做分支，且 3.0.5 绑定 `poi 4.1.2`；升级会连带改 POI，须重算 §1.4 的传递树（20 jar / 新增 19）并同步 `dependencies.md`。升级前先走 ADR |
| MySQL | **8.0** | 驱动为 `com.mysql:mysql-connector-j`（BOM 管理）；字符集 `utf8mb4`，排序规则 `utf8mb4_bin` |
| Node.js | **18 / 20 / 22**（推荐 22 LTS） | 见 §1.2 的硬性禁止项 |
| npm | 10+ | |
| 服务端架构 | Kunpeng-920（**aarch64**），2 核 4 GB | jar 为纯 Java 产物，**架构无关**，x86 构建可直接在 aarch64 运行 |

【强制】上述版本为技术栈基线，升级须先走 ADR（`.ai/memory/decisions.md`），不得因「顺手升一下」而变更。

---

## 1. 构建规范

### 1.1 后端构建

```bash
cd backend
mvn clean package                 # 含完整单测，发布包必须走这条
```

| 项 | 规定 |
|---|---|
| 强制前置 | 【强制】发布包**必须**跑通全量测试后产出；【禁止】生产发布使用 `-DskipTests`。仅本地/内网调试可短期跳过，且需在交接记录中写明 |
| 产物 | `backend/target/team-capacity.jar`（`finalName=team-capacity`，可执行 fat jar，约 55 MB） |
| 命名 | 【禁止】产物文件名超过 64 字符（`.ai/specs/backend.md` §1.1 第 16 条）；归档名建议 `team-capacity-1.0.0-<git短号>.jar`，**运行时的固定名保持 `team-capacity.jar`**，便于 systemd/启动脚本不随版本改动 |
| 编码 | `pom.xml` 已固定 `project.build.sourceEncoding=UTF-8`、`reporting.outputEncoding=UTF-8`；【禁止】在命令行临时改编码 |
| Lombok | `spring-boot-maven-plugin` 已 `exclude` lombok，运行期不需要、也不应出现 Lombok 类 |
| 依赖 | 【禁止】依赖「传递依赖偶然可用」；新增依赖须在 `pom.xml` 显式声明并同步 `.ai/context/dependencies.md` |

【约定】产物自检（打包后必做，1 分钟）：

```bash
# 1) 结构性检查：应是可执行 jar，且含 BOOT-INF
unzip -l target/team-capacity.jar | head -5
# 2) 类版本检查：输出形如「0 52」（minor=0, major=52）。52 = Java 8；
#    若是 55（Java 11）/ 61（Java 17），说明构建机 JDK 用错了，内网 JDK 8 会报 UnsupportedClassVersionError
unzip -p target/team-capacity.jar BOOT-INF/classes/com/team/capacity/TeamCapacityApplication.class \
  | od -An -t u1 -j 6 -N 2
# 3) 依赖清单快照（归档用，便于内网排查「运行包与源码是否同版」）
mvn -o dependency:list -DincludeScope=runtime > target/runtime-deps.txt
```

### 1.2 前端构建

```bash
cd frontend/team-capacity
npm ci                            # 有 package-lock.json，禁止 npm install 漂移版本
npm run build                     # 已内置 cross-env NODE_OPTIONS=--openssl-legacy-provider
```

| 项 | 规定 |
|---|---|
| Node 版本 | 【强制】仅 18 / 20 / 22（推荐 22 LTS）。**禁止 23 及以上**：Webpack 3 的间接依赖 `http-deceiver` 调用已移除的 `process.binding('http_parser')`，`npm run dev` 直接报 `No such module: http_parser` |
| Node 17+ | 【强制】必须带 `NODE_OPTIONS=--openssl-legacy-provider`（已写入 `package.json` 的 `dev` / `build` 脚本，**不要绕过脚本直接调 webpack**） |
| 产物 | `frontend/team-capacity/dist/`（`index.html` + `static/js|css|fonts`） |
| 产物完整性 | 【禁止】手工修改 `dist/` 内文件；【强制】产物与源码同版本归档（打 tag 或记录 commit） |
| 产物体积 | 本轮实测 `dist/` 约 **1.2 MB**（1,262,582 字节），`static/js/` 下 **13 个 chunk**。同步到内网后先核这两个数：chunk 数量少了说明懒加载产物没拷全（表现为点某个菜单白屏 + 控制台 404），整个目录小了说明拷的是 dev 中间产物 |
| 体积参考 | `app`/`vendor` + 按路由懒加载的 `static/js/<id>.<hash>.js`；本轮实测全量构建约 39 s |
| gzip | `config/index.js` 中 `productionGzip: false`，**不产出 `.gz` 文件**；压缩交给 Web 服务器动态 gzip（见 §6.2），因此【禁止】在 nginx 上启用 `gzip_static on`（无文件可命中） |

【约定】构建完成 ≠ 命令退出（CI 必读）：webpack 3 + `ora` 在新版 Node 上实测会出现「`Build complete.` 已打印、产物已落盘，但 `node build/build.js` 进程挂着不退」的情况（本次实测进程滞留十几分钟，且会与上一次残留的僵尸进程叠加）。**不要以命令返回作为成功依据**，也不要在这期间重复执行构建（后一次会覆盖前一次的产物）。用下面三件事一起判定：

```bash
ls -l frontend/team-capacity/dist/index.html          # mtime 是刚刚
ls frontend/team-capacity/dist/static/js/ | wc -l     # 应为 13
grep -o 'app\.[0-9a-f]*\.js' frontend/team-capacity/dist/index.html   # 与 emitted 清单里的 hash 一致
```

Jenkins / 内网流水线【强制】给 `npm run build` 设超时（建议 10 分钟）并在超时后显式 kill，否则整条流水线会永久卡在这一步。Windows 交互环境下残留进程用 `tasklist | grep node` 确认后 `taskkill //F //PID <pid>` 清掉再重跑。

【约定】产物自检（打包后必做，10 分钟）：

dev server 跑的是 webpack 内存产物，和 `dist/` 是两条链路（chunk 哈希、懒加载路径、压缩都不同），**只 grep 特征串证明不了「页面能跑」**。用仓库自带的两个脚本对着真产物跑一遍：

```bash
# 1) 起「静态 + 反代」小服务（等价 nginx 的 root + location /udp-aplt/），默认 8090
node tests/serve-dist.js &

# 2) 用无头 Edge 跑页面冒烟；BASE_URL 指向 dist 预览服务
BASE_URL=http://127.0.0.1:8090 node tests/ui-exchange.js
# 期望输出 16 条 [PASS]、verdict=PASS、report 里 base=http://127.0.0.1:8090
# 证据在 tests/ui-report/m06/（截图 + report.json）
```

这一步能抓到「dev 能跑、dist 白屏」这类只在生产产物上出现的故障（哈希引用错、懒加载 chunk 404、压缩后语法错）。`serve-dist.js` 只用于自检，**不要**拿它当生产 Web 服务器（没有缓存头、gzip、限流，见 §6.2 的 nginx 配置）。

### 1.3 离网（内网）构建

内网构建机通常无外网，Maven 与 npm 都会卡在拉取依赖。三种做法，按推荐度排序：

| 方案 | 做法 | 适用 |
|---|---|---|
| A. 内网私服（推荐） | 搭 Nexus（Maven proxy + npm proxy），构建机 `~/.m2/settings.xml` 配 `<mirror>`，npm 配 `.npmrc` `registry=http://nexus.local/repository/npm-group/` | 长期、多项目 |
| B. 预热本地仓库随包带走 | 外网机执行一次 `mvn dependency:go-offline` + `npm ci`，把 `~/.m2/repository` 与 `node_modules` 一起拷入内网，构建时 `mvn -o` / 直接 `npm run build` | 一次性移植、演示环境 |
| C. 只带产物 | 外网机完成 `mvn package` 与 `npm run build`，内网**只部署 jar 与 dist**，不在内网构建 | 内网禁止安装构建工具链时 |

【强制】用方案 B 时，`mvn` 必须加 `-o`（离线模式），否则会因连不上中央仓库而报错或长时间超时重试：

```bash
mvn -o clean package              # 离线构建；仓库缺包会立即失败，不会静默降级
```

### 1.4 新增依赖的传递树（以 easyexcel 3.0.5 为例）

M-06 数据交换在 `pom.xml` 里只加了 **1 行**依赖，解析后运行时 classpath 多出 **19 个 jar**（全树 85 → 103 行，净增 18）。内网按 §1.3 方案 B 预热仓库时，下面这张树就是「必须带进去的东西」清单。

本节数字来自 2026-12-08 实测：同一份 pom 保留 / 剔除 easyexcel 各跑一次 `mvn -o dependency:tree` 做差集，不是按第三方 pom 推算。

#### 1.4.1 实测依赖树（20 个 jar）

| # | 依赖 | 版本 | scope | 由谁带入 / 备注 |
|---|---|---|---|---|
| 1 | `com.alibaba:easyexcel` | 3.0.5 | compile | 项目直接声明（唯一一行） |
| 2 | `org.apache.poi:poi` | 4.1.2 | compile | easyexcel |
| 3 | `org.apache.poi:poi-ooxml` | 4.1.2 | compile | easyexcel |
| 4 | `org.apache.poi:poi-ooxml-schemas` | 4.1.2 | compile | easyexcel |
| 5 | `org.apache.commons:commons-csv` | 1.8 | compile | easyexcel |
| 6 | `cglib:cglib` | 3.3.0 | compile | easyexcel |
| 7 | `org.slf4j:slf4j-api` | **1.7.36** | compile | easyexcel 声明 1.7.32，被 BOM 改；**基线已有** |
| 8 | `org.ehcache:ehcache` | **3.10.8** | compile | easyexcel 声明 3.8.1，被 BOM 改 |
| 9 | `org.apache.commons:commons-collections4` | 4.4 | compile | poi |
| 10 | `org.apache.commons:commons-math3` | 3.6.1 | compile | poi |
| 11 | `com.zaxxer:SparseBitSet` | 1.2 | compile | poi |
| 12 | `org.apache.commons:commons-compress` | 1.19 | compile | poi-ooxml |
| 13 | `com.github.virtuald:curvesapi` | 1.06 | compile | poi-ooxml |
| 14 | `org.apache.xmlbeans:xmlbeans` | 3.1.0 | compile | poi-ooxml-schemas |
| 15 | `org.ow2.asm:asm` | 7.1 | compile | cglib；**顶掉基线 test 域的 asm 9.3**（见 §1.4.4） |
| 16 | `javax.cache:cache-api` | **1.1.1** | compile | ehcache 声明 1.1.0，被 BOM 改 |
| 17 | `org.glassfish.jaxb:jaxb-runtime` | 2.3.9 | runtime | ehcache（范围 `[2.2,3)` 取最高） |
| 18 | `org.glassfish.jaxb:txw2` | 2.3.9 | runtime | jaxb-runtime |
| 19 | `com.sun.istack:istack-commons-runtime` | 3.0.12 | runtime | jaxb-runtime |
| 20 | `com.sun.activation:jakarta.activation` | 1.2.2 | runtime | jaxb-runtime |

#### 1.4.2 四个版本不是「原始 pom 写的」

| 依赖 | 上游原始声明 | 实际解析 | 覆盖者 |
|---|---|---|---|
| `org.ehcache:ehcache` | 3.8.1（easyexcel 3.0.5 的 pom） | **3.10.8** | `spring-boot-dependencies:2.7.18` 的 `ehcache3.version` |
| `org.slf4j:slf4j-api` | 1.7.32（easyexcel 的 pom） | **1.7.36** | 同上 `slf4j.version` |
| `javax.cache:cache-api` | 1.1.0（ehcache 的 pom） | **1.1.1** | 同上 `javax-cache.version` |
| `org.glassfish.jaxb:jaxb-runtime` | `[2.2,3)`（ehcache 的 pom） | **2.3.9** | Maven 取范围内可用最高版 |

原理一句话：`pom.xml` 的父级 `spring-boot-starter-parent` 导入了 `spring-boot-dependencies` 这个 **BOM**，BOM 的 `<dependencyManagement>` 对所有传递依赖有**版本管辖权**，优先级高于第三方 pom 自己写的 `<version>`。所以「easyexcel 说 ehcache 用 3.8.1」并不能决定最终版本——**这是 BOM 覆盖，不是本项目手改的**。

#### 1.4.3 按原始 pom 手抄清单，会缺 5 个包

如果内网备料是照着 easyexcel 3.0.5 的 pom 逐层往下抄（ehcache → 3.8.1 → 再抄它的 pom），会得到一套「看起来对、实际缺件」的仓库：

| 差异项 | ehcache 3.8.1（照抄 pom 得到的） | ehcache 3.10.8（实际运行的） | 后果 |
|---|---|---|---|
| `cache-api` 的 scope | `provided` | `compile` | provided **不向下传递** → cache-api 根本不会被下载 |
| `jaxb-runtime` | 2.3.1 / `compile` | 2.3.9 / `runtime` | 版本对不上，连带 txw2 / istack / activation 全部对不上 |

【必带但照抄会漏】5 个：

1. `javax.cache:cache-api:1.1.1`
2. `org.glassfish.jaxb:jaxb-runtime:2.3.9`
3. `org.glassfish.jaxb:txw2:2.3.9`
4. `com.sun.istack:istack-commons-runtime:3.0.12`
5. `com.sun.activation:jakarta.activation:1.2.2`

【会多带但没用】3 个：`org.ehcache:ehcache:3.8.1`、`org.glassfish.jaxb:jaxb-runtime:2.3.1`、`org.slf4j:slf4j-api:1.7.32`。

内网表现分两种，**第二种更危险**：

- 加了 `-o`：立即报 `Could not resolve dependencies ... cache-api:jar:1.1.1`，当场发现，损失可控；
- 图快去掉 `-o` 让它联网补：Maven 会把 3.8.1 那套拉进来，**编译能过、启动能过、跑到 Excel 解析才抛 `NoClassDefFoundError`**。

#### 1.4.4 总量核对：三个数字都对，别看错

| 口径 | 数字 | 怎么算的 |
|---|---|---|
| easyexcel 子树 jar 数 | **20** | §1.4.1 整张表，含 easyexcel 自身 |
| 真正新下载的 jar | **19** | 20 − `slf4j-api 1.7.36`（基线已有，只是换了条路径） |
| 依赖树行数净增 | **+18** | 85 → 103；因为 `asm 7.1` 顶掉了基线的 `asm 9.3` |

`asm` 这条要单独说清，容易被误读成「降级事故」：

- 基线里的 `asm 9.3` 是 **test 域**（`spring-boot-starter-test` → `json-path` → `accessors-smart`），**运行时不在包里**；
- easyexcel 经 `cglib 3.3.0` 带进 `asm 7.1`（**compile 域**，真正进 jar）。

所以：运行时 asm 从「无」到「7.1」，是**新增**不是降级；测试域 9.3 被 7.1 顶掉，是真实降级，但 `json-path` 只在 JSONPath 场景触碰 asm，本项目 189 条单测全通过，风险可接受。**若后续引入依赖 asm 9.x 新特性的库，需重新评估**（届时在 `pom.xml` 显式声明 `asm` 并登记 `.ai/context/dependencies.md`）。

#### 1.4.5 内网落地做法

【强制】不按第三方 pom 手抄，按本项目 `mvn dependency:tree` 的**实际结果**整包灌仓库：

```bash
# 外网机
cd backend
mvn clean package                                              # 触发全量下载
mvn -o dependency:list -DincludeScope=runtime > runtime-deps.txt  # 归档证据
mvn -o dependency:tree > target/dep-tree.txt                   # 留档，便于内网比对
grep -c ':jar:' target/dep-tree.txt                            # 应为 103（本 pom 当前形态）
tar czf m2-deps.tgz -C ~ .m2/repository                        # 整包拷，不要挑着拷
```

【强制】内网侧验收两项都过，才算仓库备齐：

1. `mvn -o clean package` 成功且测试全绿——离线模式下缺任何一个包都会立即失败，不会静默降级；
2. `unzip -l target/team-capacity.jar | grep -c 'BOOT-INF/lib/.*\.jar'` **= 70**（本 pom 当前形态实测值）。

第 2 项的口径要说清，否则数不对会误判成「仓库缺包」：

| 口径 | 数字 | 说明 |
|---|---|---|
| 依赖树 `compile`+`runtime` 条目 | 77 | `mvn dependency:tree` 可数 |
| 减 lombok | −1 | 插件 `<excludes>` 显式排除 |
| 减 7 个 `spring-boot-starter-*` | −7 | 这些 jar 内 **0 个 `.class`**（纯 pom 聚合包），repackage 不会打进 fat jar |
| 加 `spring-boot-jarmode-layertools` | +1 | 插件自己注入，不在项目依赖树里 |
| **`BOOT-INF/lib` 实际** | **70** | 77 − 8 + 1 |

**pom 增删依赖后必须按本节三步重算，不要直接沿用 70 这个数字**；数字变了就回头同步本表。

【禁止】把「按某个第三方库的 pom 手抄依赖清单」当作内网备料方案：版本会被 BOM 改写，scope 变化会改变传递性，手抄必然错。

## 2. 产物与目录结构

```text
发布包/                                  # 一次发布的最小集合，与版本号同归档
├── team-capacity.jar                    # 后端（§1.1）
├── runtime-deps.txt                     # 依赖清单快照（排查用）
├── dist/                                # 前端静态产物（§1.2），整目录同步到 Web 根
├── db/
│   ├── migrations/                      # 按文件名时间戳升序执行（§4）
│   └── seeds/                           # 种子数据，生产默认不执行
├── nginx/team-capacity.conf             # 反向代理与回退规则（§6.2）
└── deploy/
    ├── team-capacity.service            # systemd unit（§5.1）
    └── team-capacity.env.example        # 环境变量模板，**不含真实密钥**
```

【禁止】把 `application.yml` 改好的副本放进发布包——配置只能通过环境变量注入（§3），否则「包内配置」与「机器上的配置」会打架，且改一次要重打包。

【约定】`deploy/team-capacity.env.example` **仓库里没有现成文件**，是发版时按 §3.2 的变量清单手写一份放进发布包（只列变量名与说明，值留空）。别去仓库里找它——找不到不等于漏拷。

## 3. 配置规范

### 3.1 配置分层与优先级

Spring Boot 的优先级由低到高：`application.yml` < 环境变量 < 命令行参数。本项目**只通过环境变量与命令行覆盖**，不新增 `application-{env}.yml`（除非先改 ADR：本项目的差异点全部可由环境变量表达，多一套 profile 只会多一处「改漏了」）。

【禁止】修改 `src/main/resources/application.yml` 中的默认值后直接发布——那是源码变更，要走构建；运维侧调整一律用环境变量。

### 3.2 环境变量清单

| 变量 | 必填 | 默认值（yml 内） | 说明 |
|---|---|---|---|
| `TEAM_JWT_SECRET` | **是** | 空 | 【强制】≥32 字符。缺失或过短时应用**启动即失败**（`team.auth.secret` 强校验，`IllegalStateException: TEAM_JWT_SECRET 未配置或长度不足 32 位`）。这是刻意 fail-fast：不带病运行 |
| `DB_URL` | 否 | `jdbc:mysql://127.0.0.1:3306/team_capacity?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true` | 内网改库地址时**必须保留** `serverTimezone=Asia/Shanghai` 与 `characterEncoding=utf8`；MySQL 8 的 `caching_sha2_password` 在 `useSSL=false` 时需 `allowPublicKeyRetrieval=true` |
| `SPRING_DATASOURCE_USERNAME` | 是（生产） | `root` | 覆盖 yml 里的明文默认值，见 §3.3 |
| `SPRING_DATASOURCE_PASSWORD` | 是（生产） | `123456` | 同上 |
| `SERVER_PORT` | 否 | `8081` | Spring 的 relaxed binding，环境变量可覆盖 yml 的 `server.port` |
| `JAVA_TOOL_OPTIONS` | 否 | — | 统一 JVM 参数入口（§5.2）；本机若已设置，会与启动脚本参数**叠加**，需注意重复 |

【约定】变量命名遵循 Spring 的 relaxed binding：yml 里的 `spring.datasource.username` 对应环境变量 `SPRING_DATASOURCE_USERNAME`（全大写、点换下划线）。不要发明新前缀。

### 3.3 敏感信息红线与现状不符项

【强制】密钥、口令**禁止**明文写入配置文件或镜像，只能来自环境变量 / 配置中心 / 密钥管理（`.ai/deploy/deployment.md` §2）。

**当前代码存在一处不符合，已于 2026-12-09 决策「接受」**：`backend/src/main/resources/application.yml` 中数据库账号口令写死为 `root` / `123456`：

```yaml
    username: root
    password: 123456
```

> **决策记录（Accepted Risk）**
> - **决策**：不改为占位符，保持 yml 默认值；部署时由 `team-capacity.env` 注入真实账号口令（`deploy/install.sh` 已自动写入）。
> - **理由**：本系统只在内网单实例部署，jar 不对外分发；改动需重新构建 + 全量回归，当前阶段收益不抵成本。
> - **缓解措施（必须同时成立，否则本决策作废）**：① jar 不出内网、不上传公网仓库/网盘/即时通讯；② 数据库只允许后端机器访问 3306，且生产账号不是 `root`；③ `team-capacity.env` 权限 640、属主 `root:teamapp`，不进 Git。
> - **重新评估的触发条件**：需要把 jar 交给第三方 / 部署到非受控机器 / 接入等保或渗透测试 / 数据库对外开放端口 —— 任一条成立，先按下方方案 2 改完再打包。

若日后要消除该风险，三种处理方式：

1. **不改代码**（当前采用的方案）：部署时用 `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` 覆盖。明文仍在 jar 内，仅靠物理隔离兜底。
2. **改为占位符**（彻底方案，需一次构建）：`username: ${DB_USERNAME:root}`、`password: ${DB_PASSWORD:}`，让「不给口令就起不来」，与 `TEAM_JWT_SECRET` 的 fail-fast 口径一致。
3. **配置中心**：由 TSF/配置中心下发，jar 内不留任何连接信息。

【禁止】把生产口令写进 `team-capacity.env.example`、systemd unit 文件、Jenkins 参数明文、Git。

### 3.4 时区与编码

| 项 | 规定 |
|---|---|
| JVM | 【强制】`-Dfile.encoding=UTF-8 -Duser.timezone=GMT+8`（`.ai/specs/backend.md` §6.1 / §6.3） |
| HTTP | `server.servlet.encoding` 已强制 UTF-8，不需额外配置 |
| JDBC | 【强制】URL 带 `serverTimezone=Asia/Shanghai`，否则 MySQL 与 JVM 时区不一致时，`DATE` 字段会整体偏移一天 |
| 系统 | 【约定】宿主时区设为 `Asia/Shanghai`。即使 JVM 参数已指定，`logback` 与 `date` 命令仍需系统时区一致才好对日志 |

【禁止】在容器镜像或新机器上依赖默认 `UTC`——产能核算按「自然日」切区间，差一天就是整月数字错位，且不会报错。

### 3.5 文件上传限制（M-06 引入，三层各管一段）

M-06 数据交换新增了 Excel 上传，`application.yml` 因此多了 `spring.servlet.multipart` 段。**这一段 nginx 管不到**：三层限制彼此独立生效，任何一层没对齐，用户看到的报错就说不清。

| 层 | 位置 | 现值 | 超限时的实际表现 |
|---|---|---|---|
| 前端 | `src/constants/exchange.js` 的 `EXCHANGE_LIMITS.MAX_FILE_MB` | `5` | 选文件那一刻就红字提示「文件超过 5MB，请拆分后分批导入」，**不发请求**（省一次往返） |
| 应用 | `application.yml` → `spring.servlet.multipart` | `max-file-size: 5MB`、`max-request-size: 6MB`、`file-size-threshold: 1MB` | 抛 `MaxUploadSizeExceededException`，由 `GlobalExceptionHandler`（第 109 行）兜成 `code:2007` 的 **JSON**，前端能给出可读文案 |
| 网关 | nginx `client_max_body_size`（§6.2） | `20m` | HTTP **413**，body 是 nginx 的 HTML 错误页、**不是 JSON**；前端 axios 进 catch，用户只看到「请求失败」 |

三条硬约定：

1. 【强制】nginx 的 `client_max_body_size` **必须大于**应用的 `max-request-size`（现 20m > 6MB，余量充足）。**禁止**把 nginx 拉平到 `5m`：multipart 的请求体 = 文件本体 + boundary + 各段头，一个 5 MB 的文件其请求体本身就 > 5m，会在网关被 413 挡下——而用户手里那个文件明明是合规的，改无可改。
2. 【禁止】只改一层。三层代表三种口径（提前拦截 / 可读报错 / 网关兜底），只动其中一处必然出现「前端说 5MB、网关 1MB 就 413」这类分裂。
3. 【注意】`file-size-threshold: 1MB` 的含义是「超过 1MB 就写磁盘临时文件」。Tomcat 的临时目录取 `java.io.tmpdir`（默认 `/tmp`）。内网若把 `/tmp` 挂成小容量 tmpfs、或挂载带 `noexec`/`ro`，上传会失败且异常信息与「文件有问题」高度相似，极易误判成用户文件错。要求 `/tmp` 可写且留 ≥200MB 余量，或按 §5.2 用 `-Djava.io.tmpdir=` 指到应用自己的目录（推荐后者，磁盘配额可控）。
4. 【禁止】用环境变量绕过这三层。Spring 的 relaxed binding 允许 `SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE=20MB` 覆盖 yml，但前端 `MAX_FILE_MB` 仍是 5 —— 结果是「大文件能传到后端、却在前端就被拦」，或反过来「前端放行、后端 2007」，两边口径分裂且没人知道以谁为准。5 MB 是业务约定（PRD R-X05），不是运维调参项，要改就是一次涉及前端 + 后端 + nginx 的构建变更（见 §11 第 8 条）。

## 4. 数据库初始化与变更

### 4.1 首次初始化顺序

【强制】严格按下列顺序，脚本**按文件名时间戳升序**执行，不得跳序：

```text
1. database/migrations/20261203095900_create_database.sql     # 建库（含字符集）
2. database/migrations/20261203100000_create_team_person.sql
3. database/migrations/20261204140000_create_team_task.sql
4. database/migrations/20261204150000_add_task_is_deleted.sql
5. database/migrations/20261207100000_add_task_no.sql
6. database/migrations/20261207140000_create_team_setting.sql
7. database/migrations/20261207141000_create_team_calendar_day.sql
8. database/seeds/…（可选，见 §4.3）
```

执行示例（内网库地址按实际替换）：

```bash
mysql -h 10.0.0.11 -u deploy -p < database/migrations/20261203095900_create_database.sql
for f in database/migrations/2026120[3-7]*.sql; do
  case "$f" in *create_database*) continue;; esac
  echo "== $f"; mysql -h 10.0.0.11 -u deploy -p team_capacity < "$f" || break
done
```

【强制】执行后自检表数量与引擎/字符集：

```sql
SELECT table_name, engine, table_collation FROM information_schema.tables
 WHERE table_schema='team_capacity' ORDER BY table_name;
```

期望 5 张业务表：`team_person`、`team_task`、`team_task_member`、`team_setting`、`team_calendar_day`，全部 `InnoDB` / `utf8mb4_bin`。

> `team_setting` 若为空不必手工插：`config/get` 首次访问会按默认值（1.20 / 1 / 7）**懒初始化**并回写。手工插只在需要「非默认初始系数」时才做。

### 4.2 变更发布顺序

1. 【强制】先执行 `migrations`（up），确认成功；
2. 再发布应用（应用需兼容新旧表结构）；
3. 回滚时**先回滚应用**，再评估是否执行 down；
4. 【禁止】破坏性变更（删表 / 删字段 / 改类型）未经审批直接执行；
5. 【禁止】大表变更未评估锁表影响直接执行。

【约定】本项目迁移脚本自带 `up` / `down` 注释段，**没有版本表**（无 Flyway/Liquibase）。因此「哪些脚本已执行过」只能靠人记，内网部署建议建一张 `schema_history` 记录表或用发布单逐条勾选——否则第二次发布时会重复执行而报错。

### 4.3 种子数据的使用边界

| 环境 | seeds |
|---|---|
| 本地 / 演示 | 可全量执行（人员、任务、配置、日历） |
| 内网试用 | 只执行 `team_setting` 与 `team_calendar_day`，人员与任务由业务录入 |
| 生产 | 【禁止】执行人员与任务种子（会插入假数据并污染统计）；`team_setting` 可让懒初始化代劳 |

## 5. 运行时部署

### 5.1 启动方式

**Linux（推荐 systemd）**——开机自启、崩溃重启、日志可管：

```ini
# /etc/systemd/system/team-capacity.service
[Unit]
Description=Team Capacity Backend
After=network.target mysql.service

[Service]
Type=simple
# 【强制】专用账号运行，禁止 root
User=teamapp
# 【强制】工作目录固定，避免日志与相对路径落错位置
WorkingDirectory=/opt/team-capacity
# 【强制】密钥只在此处注入，文件权限 600、属主 teamapp
EnvironmentFile=/opt/team-capacity/team-capacity.env
ExecStart=/usr/bin/java \
  -Xms512m -Xmx1536m -XX:+UseSerialGC \
  -Dfile.encoding=UTF-8 -Duser.timezone=GMT+8 \
  -Djava.io.tmpdir=/opt/team-capacity/tmp \
  -jar /opt/team-capacity/team-capacity.jar
StandardOutput=journal
StandardError=journal
Restart=on-failure
RestartSec=10
LimitNOFILE=65535

[Install]
WantedBy=multi-user.target
```

```bash
# /opt/team-capacity/team-capacity.env   （chmod 600, chown teamapp）
TEAM_JWT_SECRET=<32 位以上随机串，用 openssl rand -base64 48 生成>
SPRING_DATASOURCE_USERNAME=team_app
SPRING_DATASOURCE_PASSWORD=<库口令>
DB_URL=jdbc:mysql://10.0.0.11:3306/team_capacity?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
```

【禁止】在 `ExecStart` 里直接写密钥（`ps -ef` 可见）；【禁止】`java -jar` 前不切工作目录导致相对路径（日志、上传）落错地方。

【强制】`-Djava.io.tmpdir` 指向的目录必须**预先存在且属主可写**（`mkdir -p /opt/team-capacity/tmp && chown teamapp:teamapp /opt/team-capacity/tmp`）。Java 不会自己创建该目录，缺目录时上传类请求会在运行时才失败（启动无报错），排查成本很高；也可用 systemd 的 `RuntimeDirectory=team-capacity/tmp` 代管（注意其生命周期随服务启停）。

**前台调试**（排查期使用，不用于常驻）：

```bash
cd /opt/team-capacity
TEAM_JWT_SECRET="local-dev-only-secret-key-0123456789abcdef" \
java -Dfile.encoding=UTF-8 -Duser.timezone=GMT+8 -jar team-capacity.jar
```

**Windows Server**：`nssm install team-capacity "C:\Java\bin\java.exe" ...`，或在「任务计划程序」建「开机启动 + 失败重启」任务；环境变量用系统级变量或 `nssm set AppEnvironmentExtra`。

【禁止】用 `nohup ... &` 或双击 bat 当常驻方案——会话结束即失管，进程被回收后无人知晓（本项目调试期已踩过：`nohup` 启动后进程消失、日志为空）。

### 5.2 JVM 参数基线

| 项 | 规定 |
|---|---|
| 必带 | `-Dfile.encoding=UTF-8 -Duser.timezone=GMT+8` |
| 堆 | 2 核 4 GB 机器：`-Xms512m -Xmx1536m`；【禁止】`-Xmx` 超过物理内存 50%（要与 MySQL、nginx 共存） |
| GC | 【约定】小内存用 `-XX:+UseSerialGC`（默认 ParallelGC 在小堆与少核场景收益不明显，SerialGC 内存开销更小） |
| OOM | 【约定】加 `-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/opt/team-capacity/dump`，并**预留磁盘**（一次 dump 约等于堆大小） |
| 临时目录 | 【约定】加 `-Djava.io.tmpdir=/opt/team-capacity/tmp`。M-06 的 Excel 上传超过 1MB 会落盘到该目录（§3.5 第 3 条）；不指定就走 `/tmp`，而 `/tmp` 常被挂成 tmpfs 或定时清空，表现为「偶发上传失败」 |
| 时区二次确认 | 启动日志与 `date` 对比，差 8 小时即参数未生效 |

### 5.3 日志

**现状（必须知道）**：`logback-spring.xml` **只有 `CONSOLE` appender**，没有文件 appender。后果：

- systemd 下日志进 journald（`journalctl -u team-capacity` 可查，但默认会轮转/截断）；
- 前台或 `nohup` 下，日志只落在重定向的那个文件里，重启即被覆盖（本项目调试时就出现过日志为空）。

【强制】生产部署必须补齐下列之一：

| 方案 | 做法 | 评价 |
|---|---|---|
| A. 文件 appender（推荐） | 在 `logback-spring.xml` 加 `RollingFileAppender`（按天 + 单文件 100 MB 上限，保留 30 天，路径 `/opt/team-capacity/logs`） | 日志归应用管，与 systemd 解耦；需一次构建 |
| B. 重定向 + logrotate | `ExecStart` 不改，systemd 加 `StandardOutput=append:/opt/team-capacity/logs/app.log`，另配 logrotate | 零构建，但无法按 logger 分级落盘 |
| C. 集中式 | 由 Filebeat/Fluentd 采 journald | 需内网已有日志平台 |

【禁止】日志写进 `dist/`、jar 所在目录根部或 `/tmp`（`/tmp` 会被清理，日志随之消失）。

### 5.4 健康检查

**现状**：未引入 `spring-boot-starter-actuator`，**没有 `/actuator/health`**。因此不能照抄「curl health」的通用做法。

【强制】用业务接口做探活，且必须能证明「Web 层 + 数据源 + SQL」三者都通：

```bash
# API-02 person/list：契约登记为「无需登录」（登录页下拉白名单），会真实查库
curl -s -o /dev/null -w '%{http_code}' -X POST \
  http://127.0.0.1:8081/udp-aplt/team/person/list \
  -H 'Content-Type: application/json' -d '{}'
# 期望 200（HTTP 层面）；
curl -s -X POST http://127.0.0.1:8081/udp-aplt/team/person/list \
  -H 'Content-Type: application/json' -d '{}' | head -c 120
# 期望信封 {"code":200,...}；若为 5001 说明库连不上，为 1009 说明探活接口选错了
```

判定口径（下表已按 2026-12-08 实测校正：`person/list` 无令牌返回 `{"code":200,"data":{"list":[...]}}`，HTTP 200）：

| 现象 | 含义 | 处置 |
|---|---|---|
| 连接拒绝 | 进程未起 / 端口不对 | 查 `systemctl status` 与 `journalctl -u team-capacity -n 100` |
| HTTP 200 + `code:200` | 就绪 | 可切流量 |
| HTTP 200 + `code:5001` | 进程活着但**数据库不可用** | 不要切流量，查 `DB_URL` / 库权限 / `allowPublicKeyRetrieval` |
| HTTP 200 + `code:1009` | 探活接口选错（选了需登录的接口） | 改用 `person/list` |

【约定】探活**不要**打 `/capacity/**`：产能是实时计算，探活会把「业务慢」误判成「服务挂」。

### 5.5 端口与网络

| 项 | 规定 |
|---|---|
| 后端端口 | 默认 `8081`；改端口用 `SERVER_PORT`，**不要改 yml 后重打包** |
| 对外暴露 | 【强制】后端端口**只对内网/本机开放**，公网与办公网统一经 nginx 80/443 反代（`/udp-aplt/**`） |
| 出站 | 后端只需访问 MySQL（3306）；无外网依赖。若内网审批严格，可完全不给出站 |
| 防火墙 | 只放行 nginx → 8081、backend → MySQL；不要放行 8081 到办公网段 |

## 6. 前端部署

### 6.1 必须同域反代（无 CORS）

`src/plugins/axios.js` 的 `baseURL` 是 `'/'`，请求路径以 `/udp-aplt/` 开头；后端**没有任何 CORS 配置**（`@CrossOrigin` / `CorsFilter` / `addCorsMappings` 均不存在）。

【强制】前端静态文件与 `/udp-aplt/**` 必须在**同一个 scheme + host + port** 下提供，即由同一台 nginx 同时承担「静态站点」与「接口反代」。

【禁止】把前端放到 `http://web.local`、后端放到 `http://api.local:8081`——浏览器会直接拦下跨域请求，且因为请求带了自定义头（`token` / `userId` / `role`），还会先触发 preflight `OPTIONS`，而本项目**只允许 POST**、无 OPTIONS 处理，preflight 必败。

> 令牌头是 `token`、`userId`、`role` 三个自定义头（**不是** `Authorization`）。任何网关/WAF 若剥离自定义头，会表现为「登录成功但所有接口 1009」。

### 6.2 nginx 配置（可直接用）

```nginx
server {
  listen       80;
  server_name  capacity.local;

  root  /opt/team-capacity/web;      # dist/ 的内容整目录同步到这里
  index index.html;

  charset utf-8;

  # 与前端 axios 的 15 分钟超时对齐；nginx 默认 60s，长接口会在网关先 504
  proxy_connect_timeout 10s;
  proxy_send_timeout    900s;
  proxy_read_timeout    900s;

  # 接口反代：路径原样透传，禁止改写 /udp-aplt 前缀
  location /udp-aplt/ {
    proxy_pass http://127.0.0.1:8081;
    proxy_http_version 1.1;
    proxy_set_header Host              $host;
    proxy_set_header X-Real-IP         $remote_addr;
    proxy_set_header X-Forwarded-For   $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    # 关键：自定义头默认会透传，但若前面还有一层网关，需显式声明
    proxy_pass_request_headers on;
    # Excel 上传（M-06）：这里必须 > 应用侧 multipart.max-request-size(6MB)，留余量到 20m。
    # 不要拉平到 5m——5MB 文件的 multipart 请求体 > 5m，会在网关 413（返回 HTML 而非 JSON）。详见 §3.5
    client_max_body_size 20m;
  }

  # 带 hash 的静态资源：长缓存
  location /static/ {
    expires 1y;
    add_header Cache-Control "public, immutable";
    access_log off;
  }

  # history 模式回退：未匹配的路径一律回 index.html
  location / {
    try_files $uri $uri/ /index.html;
  }

  # index.html 不缓存，否则发版后用户仍加载旧的 hash 引用
  location = /index.html {
    add_header Cache-Control "no-store";
  }

  gzip on;
  gzip_min_length 1k;
  gzip_comp_level 5;
  gzip_types text/plain text/css application/javascript application/json image/svg+xml;
  # 本项目不产出 .gz 文件，故不得启用 gzip_static
}
```

要点解释（每条都对应一个真实故障）：

| 配置 | 不加会怎样 |
|---|---|
| `try_files … /index.html` | 刷新 `/capacity/load` 直接 404（history 模式无对应文件） |
| `proxy_read_timeout 900s` | 前端等 15 分钟，nginx 60 秒先返回 504，用户看到「请求失败（HTTP 504）」 |
| `client_max_body_size 20m` | nginx 默认 **1m**：用户传一个 1.2MB 的 Excel，网关直接 413 返回 HTML 页，axios 进 catch，页面只显示「请求失败」——而应用侧的限制是 5MB，用户完全无法理解为什么 1.2MB 也不行 |
| `location /static/` 长缓存 | 每次访问重下 800 KB 的 vendor 包 |
| `index.html` 不缓存 | 发版后用户仍引用旧 hash，白屏或功能异常 |
| `location /udp-aplt/` 前缀不改写 | 后端只认 `/udp-aplt/` 前缀，改了就是 404 |

### 6.3 子路径部署（如 `http://intranet/team-capacity/`）

`config/index.js` 的 `build.assetsPublicPath` 当前为 `'/'`，产物里的资源引用是 `/static/js/...`。**放到子路径会全站 404**。

【强制】若必须部署到子路径，需改 `build.assetsPublicPath` 为 `'/team-capacity/'`、同时设置 Vue Router 的 `base`（`src/router/index.js` 的 `new Router({ base: ... })`），**重新构建**，nginx 改为：

```nginx
location /team-capacity/ {
  alias /opt/team-capacity/web/;
  try_files $uri $uri/ /team-capacity/index.html;
}
```

【约定】默认按**根路径**部署。子路径需要同时改构建配置、路由 base、nginx 三处，漏一处就是白屏，因此列为「非必要不做」。

### 6.4 浏览器基线

【约定】桌面端 1280px 以上（`body { min-width: 1280px }`），目标为 Chrome / Edge 近三年版本及 Chromium 内核的国产浏览器。IE 与 1366×768 以下分辨率不在支持范围（`ui.md` §6.1）。

## 7. 一次完整发布的编排顺序

```text
0. 产物齐备：jar + dist + db 脚本 + nginx 配置（§2）
1. 备份：mysqldump 当前库；备份上一版 jar 与 dist（回滚用）
2. 数据库：执行 migrations（up），自检表结构与字符集（§4.1）
3. 后端：停旧 → 放新 jar → 确认 env 文件存在且 600 → systemctl start
4. 健康检查：person/list 返回 code 200（§5.4）——不通就停在这里，不进下一步
5. 前端：dist 同步到 web 根（先传 static/，最后传 index.html，避免半成品被访问）
6. 冒烟：登录 → 人员列表 → 任务列表 → 产能总览（数字非空）→ 人员负载 → 配置读取 → 区间切「上月」
7. 观察：错误日志 10 分钟无新增 ERROR；库连接数正常
```

【强制】第 5 步的**顺序**不能反：先传 `index.html` 会出现「页面引用的 hash 文件还没到」，用户看到白屏。

## 8. 内网（离网）移植专项

按「会真的卡住」的顺序排列。

### 8.1 依赖获取

> 【强制】备料前先看 **§1.4**：本项目的 `easyexcel` 一行声明会带出 20 个 jar、其中 4 个版本被 Spring Boot BOM 改写、按第三方 pom 手抄会缺 5 个包。**一律按 `mvn dependency:tree` 的实际结果整包备料**。

| 风险 | 表现 | 处置 |
|---|---|---|
| Maven 连不上中央仓库 | `mvn package` 卡在 Downloading 或报 `Could not resolve dependencies` | 用 §1.3 方案 A/B，构建时加 `-o` |
| npm 连不上 registry | `npm ci` 报 `ETIMEDOUT` / `ENOTFOUND` | 内网 registry 或整包拷 `node_modules` |
| `node_modules` 跨平台拷贝 | 含可选二进制（如 `fsevents`）在 Linux 上报错 | 本项目**无 native 编译依赖**（无 node-sass），跨平台拷贝通常可用；但不建议作为长期方案 |
| 内网禁止 root 装包 | 无法 `apt install` JDK/Node | 用 tar 包解压到 `/opt`，不需要 systemd 以外的系统写权限 |

### 8.2 运行环境差异

| 项 | 注意 |
|---|---|
| **aarch64** | jar 与 `dist` 都是架构无关产物，可直接运行。但 JDK 与 MySQL 必须装 **aarch64 版**（x86 包在 Kunpeng 上会报「无法执行二进制文件」） |
| JDK 8 小版本 | 构建/运行都用 8u，不要一边 8u202 一边 8u442——`java-jwt`、`druid`、`mysql-connector-j` 在极端小版本上行为一致，但**类文件版本必须都是 52**（§1.1 自检第 2 条） |
| Node 版本 | 内网构建机若只有 Node 16/23，前端构建会失败（§1.2）。`package.json` 的 `engines` 只写了 `>=8.9.0`，**约束偏松且无 `.nvmrc`**（`.ai/context/dependencies.md` §6 声称有 `.nvmrc` 与 `build/check-node.js`，实际两者都不存在）——移植时只能靠人确认，建议本次一并收紧 `engines` 或补 `.nvmrc` |
| MySQL 8 认证插件 | 老客户端/老驱动遇 `caching_sha2_password` 会连不上；本项目驱动已适配，URL 保留 `allowPublicKeyRetrieval=true` |
| 系统时区 | 见 §3.4，差 8 小时会让产能区间整体错位 |

### 8.3 网络与安全

| 项 | 要求 |
|---|---|
| 端口暴露 | 只暴露 nginx 的 80/443；8081 与 3306 仅本机/内网可达（§5.5） |
| 密钥 | `TEAM_JWT_SECRET` 随环境注入，长度 ≥32；内网也**不得**复用外网/测试的密钥（同一个密钥意味着令牌可跨环境通用） |
| 数据库账号 | 【强制】不用 `root` 跑应用；建 `team_app`，只给 `SELECT/INSERT/UPDATE/DELETE` 与迁移所需的 DDL 权限（迁移可另用 `deploy` 账号） |
| 令牌无有效期 | JWT **不设 `exp`**（`ADR` 已定），意味着泄露即长期有效。内网相对可控，但**离职/换机时必须换密钥并重启**（一次重启使全部令牌失效） |
| 审计 | nginx 保留 `access_log`，记录 `X-Real-IP`；应用日志保留 30 天 |
| HTTPS | 内网若用自签/内部 CA 证书，需把 CA 链导入客户端信任区，否则浏览器直接拦；后端不参与 TLS 终结（由 nginx 做） |

### 8.4 时间、编码与证书

- 【强制】nginx `charset utf-8`、后端 `-Dfile.encoding=UTF-8`、库 `utf8mb4_bin` 三者齐全；缺 nginx 的一项表现为「接口返回 JSON 里中文变问号」，缺库的一项表现为「写入即报 `Incorrect string value`」。
- 【强制】NTP 同步。产能按「今天/本月」取区间，客户端与服务端时间差超过一天会让「本月」算成「上月」。
- 【约定】内网若通过 IP 访问（无域名），`server_name` 写 `_`，但要注意**不要**开 `add_header Strict-Transport-Security`（IP 场景下 HSTS 会让后续访问无法降级）。

### 8.5 数据迁移与备份

- 【强制】移植前 `mysqldump --single-transaction --routines --triggers` 全量备份；**先验证备份能恢复**再动手。
- 【强制】导出的 SQL 显式带字符集：`mysqldump --default-character-set=utf8mb4`，否则中文会以 latin1 解释而乱码。
- 【约定】跨库版本差异（如源 8.0.32 → 目标 8.0.18）时，避免使用新版本才支持的语法；本项目脚本只用基础 DDL，风险低。
- 【约定】迁移后核对行数：`team_person` / `team_task` / `team_task_member` 三表 count 与原库一致，避免「只导了结构忘了数据」。

### 8.6 客户端与展示

- 【约定】内网若有代理/网关做内容压缩或改写，需确认不会剥掉 `token` 等自定义头（§6.1 末段）。
- 【约定】内网机器若无中文字体，页面字体回退到系统默认，可能行列宽度变化；本项目未内嵌字体文件（`element-icons` 除外，已在 `dist/static/fonts` 内），属可接受降级。
- 【禁止】依赖任何外网 CDN——当前 `index.html` 无外部引用，此约束需在后续改动中保持。

## 9. 回滚

| 场景 | 步骤 |
|---|---|
| 应用启动失败 / 健康检查不过 | 停新 → 换回上一版 jar → 启动 → 复验 `person/list`。**不动数据库** |
| 功能缺陷但不涉及表结构 | 回滚应用即可；前端同步回滚 `dist`（先传 `static/`，最后 `index.html`） |
| 本次发布含 DDL 且必须回退 | 先停应用 → 执行对应 `down` 段 → 换回上一版 jar → 启动。**禁止**在应用运行中执行 down |
| 数据被写坏 | 停应用 → 从备份恢复 → 启动；恢复前记录故障时间窗，便于补录 |

【强制】回滚后必须重新走 §5.4 健康检查与 §7 第 6 步冒烟，不得只看「进程起来了」。

## 10. 上线 checklist

构建
- [ ] `mvn clean package` 跑通全量测试（未用 `-DskipTests`）
- [ ] 类文件版本 52、jar 名 ≤64 字符、`runtime-deps.txt` 已归档
- [ ] 依赖树与 §1.4 对齐：`grep -c ':jar:'` 为 103、`BOOT-INF/lib` 为 70（数字不符说明依赖动过，需按 §1.4.5 重算并同步）
- [ ] `npm ci && npm run build` 成功，产物与源码同 commit 归档
- [ ] `dist` 自检：`BASE_URL=http://127.0.0.1:8090 node tests/ui-exchange.js` 全 [PASS]（见 §1.2）

配置
- [ ] `TEAM_JWT_SECRET` 已注入且 ≥32 位，未出现在任何文件/命令行/镜像层
- [ ] 数据库账号非 `root`，口令经环境变量注入（`SPRING_DATASOURCE_USERNAME/PASSWORD`）
- [ ] `DB_URL` 含 `serverTimezone=Asia/Shanghai`、`characterEncoding=utf8`、`allowPublicKeyRetrieval=true`
- [ ] 上传三层已对齐（§3.5）：应用 `multipart` 为 5MB/6MB，nginx `client_max_body_size` > 6MB（当前 20m），前端 `EXCHANGE_LIMITS.MAX_FILE_MB` 同为 5
- [ ] `java.io.tmpdir` 指向应用自有目录且可写、有余量（>1MB 上传会落盘，§5.2）
- [ ] JVM 含 `-Dfile.encoding=UTF-8 -Duser.timezone=GMT+8`，且 `date` 与启动日志时区一致

数据
- [ ] migrations 按序执行完毕，5 张表 `InnoDB` / `utf8mb4_bin`
- [ ] 生产未执行人员/任务种子
- [ ] 发布前备份可恢复（演练过）

运行
- [ ] 服务由 systemd 托管（非 `nohup`/双击），专用账号运行
- [ ] 日志落盘且轮转（不是只有 CONSOLE）
- [ ] 健康检查 `person/list` 返回 `code:200`
- [ ] nginx：`try_files` 回退、`proxy_read_timeout 900s`、`client_max_body_size 20m`、`/static/` 长缓存、`index.html` 不缓存、gzip 开且未开 `gzip_static`

安全
- [ ] 8081/3306 未对办公网暴露；WAF/网关未剥离 `token` / `userId` / `role` 头
- [ ] 内网密钥与测试环境不同

## 11. 现状与规范不符项（移植前需决策）

| 序 | 现状 | 风险 | 建议 |
|---|---|---|---|
| 1 | `application.yml` 数据库账号口令明文（`root` / `123456`） | 违反配置红线；jar 分发即泄露 | **2026-12-09 决策接受**：内网单实例、jar 不外发，由 env 覆盖真实口令。缓解措施与失效条件见 §3.3；jar 一旦需要外发，先改占位符再打包 |
| 2 | `logback-spring.xml` 只有 `CONSOLE` | 日志随会话丢失，事故无法回溯 | 加 `RollingFileAppender`（§5.3 方案 A） |
| 3 | 无 `spring-boot-starter-actuator` | 无标准健康检查端点 | 短期用 `person/list` 探活（§5.4）；如需标准端点再引入 actuator（属新依赖，需登记 `dependencies.md`） |
| 4 | `package.json` `engines` 为 `>= 8.9.0`；`.nvmrc`、`build/check-node.js` **实际不存在**（但 `.ai/context/dependencies.md` §6 声称存在） | 内网构建机装 Node 16/23 时构建失败且无前置提示 | 收紧 `engines` 为 `>=18 <23`，补 `.nvmrc`，并修正 `dependencies.md` §6 的表述 |
| 5 | `server.port: 8081` 无占位符 | 改端口只能靠环境变量（可用但不直观） | 可改为 `${SERVER_PORT:8081}`，纯可读性收益 |
| 6 | 迁移脚本无版本记录表 | 第二次发布可能重复执行 | 接受（内网单实例），用发布单逐条勾选；多实例时再引入 Flyway |
| 7 | 前端 `assetsPublicPath: '/'` | 只能根路径部署 | 保持；若必须子路径，按 §6.3 三处同改 |
| 8 | `spring.servlet.multipart` 为 yml 硬编码 5MB/6MB（M-06 引入），前端 `MAX_FILE_MB` 同为 5 | 若某环境确需更大文件，只能改 yml + 前端常量后**重新构建**，无法靠环境变量单边放宽 | **保持现状并接受**：5 MB 是 PRD R-X05 的业务约定，不是运维参数。**禁止**用 `SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE` 单边覆盖（会造成前后端口径分裂，详见 §3.5 第 4 条） |

以上 **2 / 4** 属于「移植前应先修」；**1（已决策接受）、3、5、6、7、8** 属可接受现状，已在规范内给出对应做法。
