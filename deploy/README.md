# deploy/ —— 打包与部署脚本

面向内网 Linux 服务器的部署工具。目标：**把发布包拷到新机器，一条命令装完，全程不卡**。
目标机不需要装 Maven / Node，也不需要操作者懂这个项目。

## 谁用哪个脚本

| 脚本 | 在哪跑 | 作用 |
|---|---|---|
| `release.sh` | 开发机（Windows/macOS，Git Bash） | 把 jar + dist + SQL + 脚本拢成发布包，附全量 `SHA256SUMS`，并**自检后才出包** |
| **`deploy.sh`** | 目标机（root） | **默认入口**：自检 → 安装 → 健康检查，一条命令 |
| `preflight.sh` | 目标机 | 只读环境体检（约 20 项）；加 `--verify` 变装后验证（6 项） |
| `install.sh` | 目标机（root） | 九步安装/升级：账号目录 → 停服 → jar → 前端 → env → 迁移 → 托管 → 健康检查 → 反代 |
| `rollback.sh` | 目标机（root） | 回滚到上一版 jar 与前端产物（**不回滚数据库**） |
| `tests/selftest.sh` | 开发机 | 用 stub 把九步跑在假根目录里，回归脚本改动 |

## 最短路径

```bash
# ① 开发机：构建 → 打包（release.sh 会自检，不通过不出包）
cd backend && mvn clean package
cd ../frontend/team-capacity && npm ci && npm run build
cd ../.. && ./deploy/release.sh --tar

# ② 传到目标机（两个文件都要）
scp dist-release/team-capacity-<版本>.tar.gz* user@10.0.0.11:/tmp/

# ③ 目标机：校验 → 解包 → 一条命令部署 → 装后验证
cd /tmp && sha256sum -c team-capacity-<版本>.tar.gz.sha256
tar -xzf team-capacity-<版本>.tar.gz && cd team-capacity-<版本>
sudo ./deploy.sh --db-pass '数据库口令'                # 首次安装可加 --admin-pass '初始口令'
sudo ./preflight.sh --verify --db-pass '数据库口令'
```

详细步骤、迁移前置清单、排障：**`部署说明书.md`**（发布包内；源文件 `docs/deploy/内网迁移部署说明书.md`）。

## 幂等与可重跑（重要）

`install.sh` 可以**重复执行**，不会重复建库、不会重复执行 SQL：

- jar 用 sha256 比对，一致就跳过；不一致则把旧版存为 `team-capacity.jar.prev` 再替换
- SQL 按文件名升序执行，已执行的记录在 `team_schema_history`；**同名脚本内容变了会直接报错中止**
- 已存在的 `team-capacity.env` **默认不覆盖**（避免冲掉现网 JWT 密钥导致全员掉线），要重建加 `--force-env`；若升级后 env 缺少 `TEAM_ADMIN_PASSWORD`，脚本会**只追加**这两行，不重建密钥
- 装失败时若 jar 已替换，**自动回退上一版并拉起旧服务**，修完重跑即可

## 常用参数

对 `deploy.sh` 与 `install.sh` 通用（`deploy.sh` 原样透传）：

```bash
sudo ./deploy.sh --dry-run                    # 干跑，只打印将做什么
sudo ./deploy.sh --yes                        # 无人值守（CI/堡垒机/批量）
sudo ./deploy.sh --db-pass 'xxx'              # 数据库口令
sudo ./deploy.sh --port 8082                  # 换后端端口（nginx 同步；升级时以 env 为准）
sudo ./deploy.sh --xmx 1024m                  # 2GB 内存机器调堆
sudo ./deploy.sh --skip-db --skip-nginx       # 只铺后端文件
sudo ./deploy.sh --no-start                   # 只铺文件，不启动
sudo ./deploy.sh --allow-nohup                # 无 systemd（仅演示）
sudo ./deploy.sh --force                      # 自检有阻断也继续装（不建议）
sudo ./deploy.sh --admin-user admin            # 初始管理员账号（仅 team_user 为空时生效）
sudo ./deploy.sh --admin-pass 'Init@Pass123'   # 初始管理员口令（不传则自动生成并写入 env）
```

## 装后验证

```bash
sudo ./preflight.sh --verify --db-pass '***'
```

覆盖服务状态、`/health` 接口（免鉴权真实查库）、前端 chunk 数、首页 200、库内 ≥15 张业务表、JWT 密钥、初始管理员口令与 env 权限。全过即交付。

## 脚本自测（改脚本必跑）

```bash
bash deploy/tests/selftest.sh          # 52 项断言，stub 掉 systemctl/mysql/useradd 等，不碰真机
XT=-x bash deploy/tests/selftest.sh    # 排查静默退出时打开 xtrace
```

## 部署后位置

```
/opt/team-capacity/
├── app/team-capacity.jar(.prev) # 当前 / 上一版
├── web/                         # dist 内容，nginx 的 root（原子切换）
├── db/migrations/               # SQL 副本（现场核查执行到哪个版本）
├── logs/  tmp/  dump/  backup/  # 日志 / 上传临时 / OOM 转储 / 前端备份
├── uploads/line-proof/         # 条线加减分证明图片（teamapp 可写）
├── 部署说明书.md                 # systemd Documentation 指向它
├── VERSION  BUILD-INFO.txt
└── team-capacity.env            # 640 root:teamapp
```

## 已知取舍

- **数据库口令在 `application.yml` 里是明文默认值**（`root/123456`）。当前决策是「按明文处理、靠内网隔离兜底」，安装脚本会用 env 覆盖它，但 jar 内确实带着这两个字符串。若日后要做离网外分发，先按 `deploy.md` §3.3 方案 2 改成占位符再打包。
- **`rollback.sh` 不回滚数据库**。SQL 回滚 = 删数据，必须人工按各脚本的 `down` 注释段决策。
- **无 systemd 只能用 `--allow-nohup`**：进程不会开机自启/崩溃自恢复，仅限演示或临时验证。
- **日志目前只进 journald**（logback 只有 CONSOLE）。长期运行需按 `deploy.md` §5.3 方案 A 加文件 appender，或配 logrotate。
- **发布包无 Git 提交号**（仓库尚未 `git init`），`BUILD-INFO.txt` 的 `git-commit` 为 `not-a-git-repo`；版本号 = pom 版本 + 构建日期。

## 相关文档

- 操作步骤、验证清单、排障手册：`部署说明书.md`（源：`docs/deploy/内网迁移部署说明书.md`）
- 规范依据：`.ai/specs/deploy.md`
