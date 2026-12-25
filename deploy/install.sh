#!/usr/bin/env bash
# =============================================================================
# team-capacity 安装/升级脚本（幂等：首次=安装；重复=升级）
#
# 用法：
#   sudo ./install.sh                       # 交互式，逐项确认
#   sudo ./install.sh --yes                 # 无人值守（CI / 堡垒机 / 批量）
#   sudo ./install.sh --dry-run             # 干跑：只打印将做什么，不改系统
#
# 常用参数（全部可选，默认值见 lib/common.sh）：
#   --port <8081>              后端端口（升级时以现有 env 为准）
#   --db-host/--db-port/--db-user/--db-pass/--db-name
#   --jwt-secret <串>          JWT 密钥，不传则自动生成（48 位）
#   --admin-user <admin>       初始管理员账号，默认 admin（仅 team_user 为空时生效）
#   --admin-pass <口令>        初始管理员口令，不传则自动生成（仅首次安装写入 env）
#   --xmx <1024m>              调整 -Xmx（小内存机器用）
#   --server-name <域名/IP>    nginx server_name，默认 _
#   --skip-db                  跳过数据库初始化（无 mysql 客户端时）
#   --skip-nginx               不配置 nginx（只装后端）
#   --no-start                 只部署文件，不启动服务
#   --force-env                覆盖已存在的 env（会更换 JWT 密钥 → 全员重新登录）
#   --allow-nohup              允许无 systemd 环境（仅演示用）
#
# 九步顺序（为什么这样排，见部署说明书 §4.3）：
#   1 账号与目录 → 2 停服 → 3 后端 jar → 4 前端产物 → 5 环境变量
#   → 6 数据库迁移 → 7 服务托管与启动 → 8 健康检查 → 9 反向代理与运维文件
#   先停服再换 jar：避免运行中的 JVM 持有被就地覆盖的 jar 文件（会偶发类加载失败）
#   失败自动回退：jar 已被替换而后续步骤失败时，自动换回 .prev 并拉起旧版
#
# 退出码：0 成功；非 0 失败（失败时会尝试回退 jar，并打印下一步排查命令）
# =============================================================================
set -euo pipefail

PKG_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib/common.sh
. "$PKG_ROOT/lib/common.sh"

DRY_RUN=0; ASSUME_YES=0; SKIP_DB=0; SKIP_NGINX=0; NO_START=0; FORCE_ENV=0
ALLOW_NOHUP="${ALLOW_NOHUP:-0}"
JWT_SECRET=""; SERVER_NAME="_"; DB_PASS_ARG=""; DB_ARG_GIVEN=0
ADMIN_USER="admin"; ADMIN_PASS_ARG=""
JAR_SWAPPED=0; RECOVERED=0

usage() { sed -n '3,29p' "$0" | sed 's/^# \{0,1\}//'; exit 0; }

while [ $# -gt 0 ]; do
  case "$1" in
    --port)         APP_PORT="${2:?}"; shift 2 ;;
    --db-host)      DB_HOST="${2:?}"; shift 2 ;;
    --db-port)      DB_PORT="${2:?}"; shift 2 ;;
    --db-user)      DB_USER="${2:?}"; shift 2 ;;
    --db-pass)      DB_PASS_ARG="${2:?}"; DB_ARG_GIVEN=1; shift 2 ;;
    --db-name)      DB_NAME="${2:?}"; shift 2 ;;
    --jwt-secret)   JWT_SECRET="${2:?}"; shift 2 ;;
    --admin-user)   ADMIN_USER="${2:?}"; shift 2 ;;
    --admin-pass)   ADMIN_PASS_ARG="${2:?}"; shift 2 ;;
    --xmx)          JVM_OPTS="${JVM_OPTS_DEFAULT/-Xmx1536m/-Xmx${2:?}}"; shift 2 ;;
    --server-name)  SERVER_NAME="${2:?}"; shift 2 ;;
    --skip-db)      SKIP_DB=1; shift ;;
    --skip-nginx)   SKIP_NGINX=1; shift ;;
    --no-start)     NO_START=1; shift ;;
    --force-env)    FORCE_ENV=1; shift ;;
    --allow-nohup)  ALLOW_NOHUP=1; shift ;;
    --dry-run)      DRY_RUN=1; shift ;;
    --yes|-y)       ASSUME_YES=1; shift ;;
    -h|--help)      usage ;;
    *) die "未知参数：$1（--help 查看用法）" ;;
  esac
done
export DRY_RUN ASSUME_YES

VERSION="$(pkg_version)"
EFFECTIVE_PORT="$APP_PORT"

# ---------------------------------------------------------------------------
# 0. 前置校验（失败要「什么都不做」）
# ---------------------------------------------------------------------------
need_root

if ! check_pkg_layout; then
  # 只对「必须」的两项硬阻断，其余缺项交给 preflight 提示
  [ -f "$PKG_ROOT/app/$APP_NAME.jar" ] || die "发布包不完整：缺少 app/$APP_NAME.jar"
  [ -f "$PKG_ROOT/web/index.html" ]     || die "发布包不完整：缺少 web/index.html"
  [ -f "$PKG_ROOT/lib/common.sh" ]      || die "发布包不完整：缺少 lib/common.sh"
fi

command -v java >/dev/null 2>&1 || {
  err "未安装 Java"
  hint "yum install -y java-1.8.0-openjdk-headless"
  exit 1
}
JAVA_VER_RAW="$(java -version 2>&1)"
if ! printf '%s' "$JAVA_VER_RAW" | grep -qE 'version "(1\.8|8)'; then
  die "Java 版本不是 1.8：$(printf '%s\n' "$JAVA_VER_RAW" | grep -E 'version \"' | head -1)。本项目只支持 JDK 8"
fi

if ! have_systemd && [ "$ALLOW_NOHUP" != "1" ]; then
  die "当前环境没有可用的 systemd。生产必须用 systemd 托管（开机自启 + 崩溃重启）；仅演示可加 --allow-nohup"
fi

if [ "$SKIP_DB" = "0" ] && ! command -v "$MYSQL_BIN" >/dev/null 2>&1; then
  warn "未找到 mysql 客户端，自动跳过数据库初始化（需建表请装 mysql-client，或由 DBA 手工执行 db/migrations）"
  SKIP_DB=1
fi

# ---------------------------------------------------------------------------
# 0.1 参数基线：升级场景以「现有 env」为准，避免迁移到 A 库、应用连 B 库
#     （这是现场最常见的坑：装完接口一直 5001，查半天发现库不是同一个）
# ---------------------------------------------------------------------------
if [ -f "$APP_ENV_FILE" ] && [ "$FORCE_ENV" = "0" ]; then
  _env_port="$(env_get SERVER_PORT)"
  if [ -n "$_env_port" ]; then
    if [ "$_env_port" != "$APP_PORT" ] && [ "$APP_PORT" != "8081" ]; then
      warn "参数 --port $APP_PORT 与现有 env（$_env_port）不一致：本次以 env 为准，nginx 将反代到 $_env_port"
      hint "要换端口：改 env 里的 SERVER_PORT 或加 --force-env 重建"
    fi
    EFFECTIVE_PORT="$_env_port"
  fi
  _env_url="$(env_get DB_URL)"
  if [ -n "$_env_url" ]; then
    _parsed="$(parse_db_url "$_env_url")"
    if [ -n "$_parsed" ]; then
      set -- $_parsed
      DB_HOST="$1"; DB_PORT="$2"; DB_NAME="$3"
      info "数据库连接以现有 env 为准：$DB_HOST:$DB_PORT/$DB_NAME"
    fi
  fi
  _env_user="$(env_get SPRING_DATASOURCE_USERNAME)"
  [ -n "$_env_user" ] && DB_USER="$_env_user"
  _env_pass="$(env_get SPRING_DATASOURCE_PASSWORD)"
  # 口令：显式 --db-pass 优先（现场常需临时提权建表），否则沿用 env
  if [ "$DB_ARG_GIVEN" = "0" ] && [ -n "$_env_pass" ]; then DB_PASS="$_env_pass"; fi
fi
[ "$DB_ARG_GIVEN" = "1" ] && DB_PASS="$DB_PASS_ARG"

printf '%s\n' "================================================================"
printf '  %s 部署程序  v%s\n' "$APP_NAME" "$VERSION"
printf '  安装目录：%s\n' "$APP_HOME"
printf '  运行账号：%s      端口：%s\n' "$APP_USER" "$EFFECTIVE_PORT"
printf '  数据库：%s@%s:%s/%s\n' "$DB_USER" "$DB_HOST" "$DB_PORT" "$DB_NAME"
[ "$DRY_RUN" = "1" ] && printf '  %s【干跑模式】只打印动作，不修改系统%s\n' "$C_YEL" "$C_OFF"
printf '%s\n' "================================================================"

if [ "$ASSUME_YES" = "0" ] && [ "$DRY_RUN" = "0" ]; then
  confirm "确认按以上参数部署？" || { info "已取消，未做任何修改"; exit 0; }
fi

# ---------------------------------------------------------------------------
# 失败回退：jar 已替换而后续步骤失败 → 换回 .prev 并拉起旧版
# ---------------------------------------------------------------------------
on_exit() {
  local rc=$?
  [ "$rc" -eq 0 ] && return 0
  [ "$DRY_RUN" = "1" ] && return 0
  [ "$JAR_SWAPPED" = "1" ] || return 0
  [ "$RECOVERED" = "1" ] && return 0
  [ -f "$APP_JAR_PREV" ] || return 0
  RECOVERED=1
  printf '\n' >&2
  warn "安装未完成，正在回退后端到上一版（$APP_NAME.jar.prev）..."
  if install -o "$APP_USER" -g "$APP_USER" -m 644 "$APP_JAR_PREV" "$APP_JAR" 2>/dev/null; then
    if [ "$NO_START" = "0" ] && have_systemd; then
      systemctl start "$APP_NAME" >/dev/null 2>&1 || true
    fi
    ok "已回退 jar 并尝试启动旧版；前端/env 未回退，需要完整回退请执行 ./rollback.sh"
    hint "确认旧版可用后，再按报错修问题、重跑 ./install.sh"
  else
    err "自动回退失败，请手工执行：install -m 644 $APP_JAR_PREV $APP_JAR && systemctl restart $APP_NAME"
  fi
}
trap on_exit EXIT

# ---------------------------------------------------------------------------
# 1/9 运行账号与目录
# ---------------------------------------------------------------------------
step "1/9 运行账号与目录"

if id "$APP_USER" >/dev/null 2>&1; then
  info "账号 $APP_USER 已存在，复用"
else
  if [ "$DRY_RUN" = "1" ]; then
    info "[干跑] 将创建系统账号 $APP_USER（nologin）"
  else
    useradd -r -s /sbin/nologin -d "$APP_HOME" "$APP_USER" 2>/dev/null \
      || useradd -r -s /usr/sbin/nologin -d "$APP_HOME" "$APP_USER" \
      || die "创建账号 $APP_USER 失败"
    ok "已创建系统账号 $APP_USER"
  fi
fi

ensure_dir "$APP_HOME"       "root:root"           755
ensure_dir "$APP_APP_DIR"    "$APP_USER:$APP_USER" 755
ensure_dir "$APP_WEB_DIR"    "root:root"           755
ensure_dir "$APP_LOG_DIR"    "$APP_USER:$APP_USER" 755
ensure_dir "$APP_TMP_DIR"    "$APP_USER:$APP_USER" 750
ensure_dir "$APP_DUMP_DIR"   "$APP_USER:$APP_USER" 750
ensure_dir "$APP_DB_DIR"     "root:root"           755
ensure_dir "$APP_BACKUP_DIR" "root:root"           750
ensure_dir "$APP_PROOF_DIR"  "$APP_USER:$APP_USER" 750
ok "目录结构就绪（app/ web/ logs/ tmp/ dump/ db/ backup/ uploads/line-proof/，共 9 个）"

# ---------------------------------------------------------------------------
# 2/9 停止服务（升级场景；必须在换 jar 之前）
# ---------------------------------------------------------------------------
step "2/9 停止服务"

if [ "$DRY_RUN" = "1" ]; then
  info "[干跑] 若服务在运行将先停止"
elif have_systemd; then
  if systemctl is-active "$APP_NAME" >/dev/null 2>&1; then
    systemctl stop "$APP_NAME" 2>/dev/null || warn "停止服务失败，继续（替换 jar 时可能遇到文件占用）"
    ok "服务已停止（升级场景，安装结束后自动拉起）"
  else
    info "服务未在运行"
  fi
else
  if [ -f "$APP_PID_FILE" ] && kill -0 "$(cat "$APP_PID_FILE")" 2>/dev/null; then
    kill "$(cat "$APP_PID_FILE")" 2>/dev/null || true
    sleep 2
    ok "已停止 nohup 进程"
  else
    info "无 systemd 且无运行中的 pid，跳过"
  fi
fi

# ---------------------------------------------------------------------------
# 3/9 部署后端 jar（旧版留作回滚）
# ---------------------------------------------------------------------------
step "3/9 部署后端产物"

NEW_JAR="$PKG_ROOT/app/$APP_NAME.jar"
if [ -f "$APP_JAR" ] && [ "$(sha256_of "$APP_JAR")" = "$(sha256_of "$NEW_JAR")" ]; then
  info "jar 与现网版本完全一致（sha256 相同），跳过替换"
else
  if [ "$DRY_RUN" = "1" ]; then
    [ -f "$APP_JAR" ] && info "[干跑] 将备份现有 jar → $APP_JAR_PREV"
    info "[干跑] 将原子替换 jar → $APP_JAR"
  else
    if [ -f "$APP_JAR" ]; then
      cp -p "$APP_JAR" "$APP_JAR_PREV" || die "备份旧 jar 失败"
      ok "旧版本已备份：$APP_JAR_PREV（回滚：./rollback.sh）"
    fi
    # 先落到同目录临时名再 mv：mv 是 rename，原子且不会让「正在读 jar 的进程」读到半个文件
    install -o "$APP_USER" -g "$APP_USER" -m 644 "$NEW_JAR" "$APP_JAR.new" || die "拷贝 jar 失败"
    mv -f "$APP_JAR.new" "$APP_JAR" || die "替换 jar 失败"
    JAR_SWAPPED=1
    ok "已部署 $APP_NAME.jar（$(du -h "$APP_JAR" | awk '{print $1}')）"
  fi
fi

# ---------------------------------------------------------------------------
# 4/9 部署前端（原子切换：先铺到临时目录，再 mv 顶替，避免清空期间的空白窗口）
# ---------------------------------------------------------------------------
step "4/9 部署前端产物"

if [ "$DRY_RUN" = "1" ]; then
  info "[干跑] 将把 $PKG_ROOT/web 铺到临时目录，再原子切换到 $APP_WEB_DIR"
else
  NEW_WEB="$APP_HOME/.web.new.$$"
  OLD_WEB="$APP_HOME/.web.old.$$"
  mkdir -p "$NEW_WEB" || die "创建临时前端目录失败"
  cp -a "$PKG_ROOT/web/." "$NEW_WEB/" || { find "$NEW_WEB" -mindepth 1 -delete 2>/dev/null; die "拷贝前端产物失败"; }
  chown -R root:root "$NEW_WEB"
  chmod -R a+rX "$NEW_WEB"

  if [ -d "$APP_WEB_DIR" ] && [ -n "$(ls -A "$APP_WEB_DIR" 2>/dev/null)" ]; then
    tar -czf "$APP_BACKUP_DIR/web-prev.tar.gz" -C "$APP_WEB_DIR" . 2>/dev/null \
      && info "当前前端已打包备份：$APP_BACKUP_DIR/web-prev.tar.gz"
  fi
  # 无论旧目录是否为空都要先挪开：目标已存在时 mv 会把新目录塞进旧目录里
  [ -d "$APP_WEB_DIR" ] && { mv "$APP_WEB_DIR" "$OLD_WEB" || die "切换前端目录失败（旧目录被占用？）"; }

  if ! mv "$NEW_WEB" "$APP_WEB_DIR"; then
    # 顶替失败：把旧目录换回去，保持现场可用
    [ -d "$OLD_WEB" ] && mv "$OLD_WEB" "$APP_WEB_DIR" 2>/dev/null
    die "切换前端目录失败，已还原旧版本"
  fi
  [ -d "$OLD_WEB" ] && { find "$OLD_WEB" -mindepth 1 -delete 2>/dev/null; rmdir "$OLD_WEB" 2>/dev/null; }
  ok "已部署前端（$(find "$APP_WEB_DIR" -type f | wc -l) 个文件，chunk $(ls "$APP_WEB_DIR/static/js" 2>/dev/null | wc -l) 个）"
fi

# SELinux：nginx 读 /opt 下的文件会被拦，表现为 403
if command -v getenforce >/dev/null 2>&1 && [ "$(getenforce 2>/dev/null)" = "Enforcing" ]; then
  warn "SELinux 处于 Enforcing，nginx 读取 $APP_WEB_DIR 可能 403"
  hint "chcon -R -t httpd_sys_content_t $APP_WEB_DIR"
fi

# ---------------------------------------------------------------------------
# 5/9 环境变量文件
# ---------------------------------------------------------------------------
step "5/9 环境变量配置"

ENV_EXISTS=0
[ -f "$APP_ENV_FILE" ] && ENV_EXISTS=1

if [ "$ENV_EXISTS" = "1" ] && [ "$FORCE_ENV" = "0" ]; then
  info "已存在 $APP_ENV_FILE，保持不动（要重建请加 --force-env）"
  # 只校正权限；某些文件系统（CIFS / 容器 overlay）不支持 chmod，不该因此让整个安装失败
  if [ "$DRY_RUN" = "0" ]; then
    chown root:"$APP_USER" "$APP_ENV_FILE" 2>/dev/null || warn "env 属主未改为 root:$APP_USER，请手工确认"
    chmod 640 "$APP_ENV_FILE" 2>/dev/null || warn "env 权限未设为 640，请手工确认"
  fi
  # 早失败：密钥不合格时不必等到健康检查才发现
  _s="$(env_get TEAM_JWT_SECRET)"
  if [ "${#_s}" -lt 32 ]; then
    die "现有 env 的 TEAM_JWT_SECRET 缺失或不足 32 位，应用会启动失败。请编辑 $APP_ENV_FILE 后重跑"
  fi
  # M-05 升级兼容：现有 env 缺初始管理员口令时只追加，不覆盖现网 JWT 密钥
  if [ -z "$(env_get TEAM_ADMIN_PASSWORD)" ]; then
    _admin_pwd="${ADMIN_PASS_ARG:-$(gen_admin_password)}"
    _admin_usr="$(env_get TEAM_ADMIN_USERNAME)"
    [ -n "$_admin_usr" ] || _admin_usr="$ADMIN_USER"
    if [ "$DRY_RUN" = "1" ]; then
      info "[干跑] 将向现有 env 追加 TEAM_ADMIN_USERNAME / TEAM_ADMIN_PASSWORD"
    else
      printf '\nTEAM_ADMIN_USERNAME=%s\nTEAM_ADMIN_PASSWORD=%s\n' "$_admin_usr" "$_admin_pwd" >> "$APP_ENV_FILE"
      ok "已向现有 env 追加初始管理员配置（$_admin_usr，口令见 env 文件）"
    fi
  fi
else
  if [ -z "$JWT_SECRET" ]; then
    JWT_SECRET="$(gen_secret)"
    info "已自动生成 JWT 密钥（48 位随机串，未打印）"
  fi
  if [ "${#JWT_SECRET}" -lt 32 ]; then
    die "JWT 密钥长度不足 32 位（当前 ${#JWT_SECRET}），应用会启动失败"
  fi
  ADMIN_PASS_VAL="${ADMIN_PASS_ARG:-$(gen_admin_password)}"
  if [ "${#ADMIN_PASS_VAL}" -lt 8 ] || [ "${#ADMIN_PASS_VAL}" -gt 32 ] \
     || ! printf '%s' "$ADMIN_PASS_VAL" | grep -qE '[A-Z]' \
     || ! printf '%s' "$ADMIN_PASS_VAL" | grep -qE '[a-z]' \
     || ! printf '%s' "$ADMIN_PASS_VAL" | grep -qE '[0-9]' \
     || ! printf '%s' "$ADMIN_PASS_VAL" | grep -qE '[^A-Za-z0-9]'; then
    die "初始管理员口令不符合强口令策略（8~32 位、须同时包含大写字母、小写字母、数字和特殊字符）"
  fi
  DB_URL_VAL="jdbc:mysql://$DB_HOST:$DB_PORT/$DB_NAME?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"
  if [ "$DRY_RUN" = "1" ]; then
    info "[干跑] 将写入 $APP_ENV_FILE（640 root:$APP_USER）"
  else
    backup_file "$APP_ENV_FILE"
    umask 077
    cat > "$APP_ENV_FILE" <<EOF
# $APP_NAME 运行环境变量 —— 由 install.sh 生成于 $(date '+%F %T')
# 权限 640，属主 root:$APP_USER。修改后需 systemctl restart $APP_NAME 生效。
TEAM_JWT_SECRET=$JWT_SECRET
SPRING_DATASOURCE_USERNAME=$DB_USER
SPRING_DATASOURCE_PASSWORD=$DB_PASS
DB_URL=$DB_URL_VAL
SERVER_PORT=$EFFECTIVE_PORT
TEAM_ADMIN_USERNAME=$ADMIN_USER
TEAM_ADMIN_PASSWORD=$ADMIN_PASS_VAL
TEAM_LINE_PROOF_DIR=$APP_PROOF_DIR
EOF
    umask 022
    chown root:"$APP_USER" "$APP_ENV_FILE" 2>/dev/null || warn "env 属主未改为 root:$APP_USER，请手工确认"
    chmod 640 "$APP_ENV_FILE" 2>/dev/null || warn "env 权限未设为 640，请手工确认"
    ok "已写入 $APP_ENV_FILE（640 root:$APP_USER）"
    if [ -n "$ADMIN_PASS_ARG" ]; then
      info "初始管理员账号 $ADMIN_USER（口令由 --admin-pass 指定，首次登录强制改密）"
    else
      info "初始管理员账号 $ADMIN_USER（随机口令已写入 env，首次登录强制改密，请私下分发）"
    fi
  fi
fi

# ---------------------------------------------------------------------------
# 6/9 数据库迁移（幂等：schema_history 记录已执行脚本 + checksum）
# ---------------------------------------------------------------------------
step "6/9 数据库初始化"

if [ "$SKIP_DB" = "1" ]; then
  warn "已跳过数据库初始化（需建表：手工执行 db/migrations 下脚本，务必带库名）"
elif [ "$DRY_RUN" = "1" ]; then
  info "[干跑] 将建库 $DB_NAME（若无）+ 建 schema_history + 按序执行 $(ls "$PKG_ROOT"/db/migrations/*.sql 2>/dev/null | wc -l) 个脚本"
else
  db_reachable || {
    err "数据库连不上（$DB_USER@$DB_HOST:$DB_PORT）"
    hint "排查：口令错误 / 防火墙 3306 / MySQL 未启动 / 远程库需 allowPublicKeyRetrieval=true"
    hint "无 mysql 客户端或不想装：加 --skip-db，由 DBA 执行 db/migrations"
    exit 1
  }

  mysql_exec_sql "CREATE DATABASE IF NOT EXISTS \`$DB_NAME\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin" \
    || die "创建数据库 $DB_NAME 失败（账号是否具备 CREATE 权限？）"

  mysql_exec_sql "CREATE TABLE IF NOT EXISTS \`$DB_NAME\`.\`team_schema_history\` (
    script_name  VARCHAR(200) NOT NULL COMMENT '脚本文件名（含时间戳前缀）',
    checksum     CHAR(64)     NOT NULL COMMENT 'sha256，用于发现同版本脚本被改动',
    applied_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    success      TINYINT      NOT NULL DEFAULT 1,
    PRIMARY KEY (script_name)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='迁移执行记录（部署辅助表，非业务表）'" \
    || die "创建 team_schema_history 失败"

  APPLIED=0; SKIPPED=0
  for f in "$PKG_ROOT"/db/migrations/*.sql; do
    [ -f "$f" ] || continue
    name="$(basename "$f")"
    sum="$(sha256_of "$f")"
    # 注意：这里必须连到目标库查，否则 schema_history 落在别的库、每次重跑都重放全部脚本
    rec="$(mysql_exec_sql_db "SELECT checksum FROM team_schema_history WHERE script_name='$name'" 2>/dev/null | head -1 || true)"

    if [ -n "$rec" ]; then
      if [ "$rec" != "$sum" ]; then
        err "脚本 $name 已执行过，但内容与记录不符（记录 ${rec:0:8}… 当前 ${sum:0:8}…）"
        err "这通常意味着「同一版本号下发过两批不同的 SQL」，属严重问题。"
        err "请人工确认后二选一：①回滚该脚本（db/migrations 末尾有 down 注释段）②用新时间戳另起脚本"
        hint "不要直接删 team_schema_history 记录后重跑，会重复建表"
        exit 1
      fi
      SKIPPED=$((SKIPPED+1))
      continue
    fi

    info "执行 $name"
    if ! mysql_exec_file "$f"; then
      mysql_exec_sql_db "INSERT INTO team_schema_history(script_name,checksum,success) VALUES('$name','$sum',0)" >/dev/null 2>&1 || true
      die "执行 $name 失败，已中止。修复后用相同文件名重跑本脚本（已成功的脚本不会重复执行）"
    fi
    mysql_exec_sql_db "INSERT INTO team_schema_history(script_name,checksum) VALUES('$name','$sum')" >/dev/null \
      || die "记录 $name 执行结果失败"
    APPLIED=$((APPLIED+1))
  done
  ok "数据库就绪：新执行 $APPLIED 个脚本，跳过 $SKIPPED 个（已执行过）"

  TBLS="$(mysql_exec_sql_db "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$DB_NAME' AND table_name LIKE 'team_%' AND table_name NOT LIKE 'team_schema_%'" 2>/dev/null || echo '?')"
  info "库内业务表数量：$TBLS（含人员/任务/需求项/配置/账号权限/条线，期望 ≥15）"
fi

# ---------------------------------------------------------------------------
# 7/9 服务托管与启动
# ---------------------------------------------------------------------------
step "7/9 服务托管"

if have_systemd; then
  if [ "$DRY_RUN" = "1" ]; then
    info "[干跑] 将写入 $SERVICE_FILE 并 systemctl enable"
  else
    backup_file "$SERVICE_FILE"
    install -m 644 "$PKG_ROOT/conf/$APP_NAME.service" "$SERVICE_FILE" || die "写入 unit 文件失败"
    JAVA_BIN="$(command -v java)"
    # 占位符替换：@JVM_OPTS@ 里含空格与 -，用 # 作分隔符不会有问题
    sed -i "s#@APP_HOME@#$APP_HOME#g; s#@APP_USER@#$APP_USER#g; s#@APP_PORT@#$EFFECTIVE_PORT#g; s#@JAVA_BIN@#$JAVA_BIN#g; s#@JVM_OPTS@#$JVM_OPTS#g" "$SERVICE_FILE"
    systemctl daemon-reload || die "systemctl daemon-reload 失败"
    systemctl enable "$APP_NAME" >/dev/null 2>&1 || warn "设置开机自启失败（不影响本次启动）"
    ok "已注册 systemd 服务 $APP_NAME（端口 $EFFECTIVE_PORT）"
  fi
else
  warn "无 systemd（--allow-nohup）：进程不会开机自启/崩溃自恢复，仅限演示"
fi

if [ "$NO_START" = "1" ]; then
  warn "已指定 --no-start，不启动服务"
elif [ "$DRY_RUN" = "1" ]; then
  info "[干跑] 将启动服务并等待健康检查通过"
else
  if have_systemd; then
    systemctl restart "$APP_NAME" || {
      err "启动失败"
      hint "journalctl -u $APP_NAME -n 60 --no-pager"
      exit 1
    }
  else
    if [ -f "$APP_PID_FILE" ] && kill -0 "$(cat "$APP_PID_FILE")" 2>/dev/null; then
      kill "$(cat "$APP_PID_FILE")" 2>/dev/null || true
      sleep 2
    fi
    # 环境变量从 env 文件读入，不写进命令行（注意：这里是 shell 解析，值含空格/特殊字符需谨慎）
    set -a; . "$APP_ENV_FILE"; set +a
    su -s /bin/bash "$APP_USER" -c "cd $APP_HOME && nohup java $JVM_OPTS -jar $APP_JAR >> $APP_LOG_DIR/app.out 2>&1 & echo \$! > $APP_PID_FILE"
    ok "已启动（pid $(cat "$APP_PID_FILE" 2>/dev/null)），日志：$APP_LOG_DIR/app.out"
  fi
fi

# ---------------------------------------------------------------------------
# 8/9 健康检查（证明 Web 层 + 数据源 + SQL 都通）
# ---------------------------------------------------------------------------
step "8/9 健康检查"

if [ "$NO_START" = "1" ] || [ "$DRY_RUN" = "1" ]; then
  info "跳过（未启动或干跑）"
else
  info "等待服务就绪（最多 90 秒）…"
  if wait_healthy 90; then
    ok "健康检查通过：POST $HEALTH_PATH → code:200"
  else
    err "健康检查未通过。最近响应：${HEALTH_LAST_BODY:0:200}"
    hint "①journalctl -u $APP_NAME -n 60 --no-pager  ②env 里 TEAM_JWT_SECRET 是否 ≥32 位  ③DB_URL 是否可达"
    hint "接口 5001 = 数据库不可用；8081 未监听 = 启动失败（看日志）"
    exit 1
  fi
fi

# ---------------------------------------------------------------------------
# 9/9 反向代理与运维文件
# ---------------------------------------------------------------------------
step "9/9 反向代理与运维文件"

if [ "$SKIP_NGINX" = "1" ]; then
  warn "已跳过 nginx 配置。前端与接口必须同域（deploy.md §6.1），请自行保证"
elif ! command -v nginx >/dev/null 2>&1; then
  warn "未安装 nginx，跳过。前端需另找同域反代方式，否则浏览器会拦下跨域请求"
else
  NGINX_CONF_DIR=""
  for d in ${NGINX_CONF_DIRS:-/etc/nginx/conf.d /etc/nginx/sites-enabled /etc/nginx/vhost}; do
    [ -d "$d" ] && { NGINX_CONF_DIR="$d"; break; }
  done
  if [ -z "$NGINX_CONF_DIR" ]; then
    warn "未找到 nginx 配置目录，跳过"
    hint "手工把 conf/nginx-$APP_NAME.conf 里的 @WEB_ROOT@/@APP_PORT@ 换成本机值"
  else
    DST="$NGINX_CONF_DIR/$APP_NAME.conf"
    if [ -f "$DST" ] && ! grep -q "managed-by: $APP_NAME-install" "$DST" 2>/dev/null; then
      warn "$DST 已存在且非本脚本生成，不覆盖。请手工比对 conf/nginx-$APP_NAME.conf"
    else
      if [ "$DRY_RUN" = "1" ]; then
        info "[干跑] 将写入 $DST 并 reload nginx"
      else
        backup_file "$DST"
        sed -e "s#@WEB_ROOT@#$APP_WEB_DIR#g" \
            -e "s#@APP_PORT@#$EFFECTIVE_PORT#g" \
            -e "s#@SERVER_NAME@#$SERVER_NAME#g" \
            "$PKG_ROOT/conf/nginx-$APP_NAME.conf" > "$DST"
        if nginx -t 2>/dev/null; then
          nginx -s reload 2>/dev/null || systemctl reload nginx 2>/dev/null || warn "reload 失败，请手工执行 nginx -s reload"
          ok "nginx 已配置并 reload（$DST → 127.0.0.1:$EFFECTIVE_PORT）"
        else
          err "nginx -t 校验失败，已删除本次写入的配置"
          rm -f "$DST"
          hint "nginx -t 查看具体行号；常见原因：80 端口被其它 default_server 占用"
        fi
      fi
    fi
  fi
fi

# 运维文件铺放：让现场能自查「执行到哪个版本」，并让 systemd 的 Documentation 指向真实文件
if [ "$DRY_RUN" = "0" ]; then
  if [ -d "$PKG_ROOT/db/migrations" ]; then
    mkdir -p "$APP_DB_DIR/migrations"
    cp -a "$PKG_ROOT"/db/migrations/. "$APP_DB_DIR/migrations/" 2>/dev/null \
      && ok "SQL 副本已铺放：$APP_DB_DIR/migrations（$(ls "$APP_DB_DIR/migrations"/*.sql 2>/dev/null | wc -l) 个）"
  fi
  if [ -f "$PKG_ROOT/部署说明书.md" ]; then
    install -m 644 "$PKG_ROOT/部署说明书.md" "$APP_DOC" 2>/dev/null \
      && ok "部署说明书已铺放：$APP_DOC"
  fi
fi

# ---------------------------------------------------------------------------
# 完成
# ---------------------------------------------------------------------------
printf '\n%s\n' "================================================================"
if [ "$DRY_RUN" = "1" ]; then
  printf '  %s干跑结束：以上动作均未执行%s\n' "$C_YEL" "$C_OFF"
  printf '  确认无误后去掉 --dry-run 正式执行\n'
else
  printf '  %s部署完成%s  v%s\n' "$C_GRN" "$C_OFF" "$VERSION"
  printf '%s\n' "================================================================"
  printf '  访问地址  ：http://<本机IP>/            （经 nginx）\n'
  printf '  后端直连  ：http://127.0.0.1:%s%s\n' "$EFFECTIVE_PORT" "$API_PREFIX"
  printf '  查询日志  ：journalctl -u %s -f\n' "$APP_NAME"
  printf '  编辑配置  ：vi %s  &&  systemctl restart %s\n' "$APP_ENV_FILE" "$APP_NAME"
  printf '  首次登录  ：管理员账号见 env 中 TEAM_ADMIN_USERNAME / TEAM_ADMIN_PASSWORD（首次登录强制改密）\n'
  printf '  装后验证  ：sudo ./preflight.sh --verify --db-pass "***"\n'
  printf '  回滚上一版：sudo ./rollback.sh\n'
  printf '\n  %s浏览器报「请求失败」时先查：80 端口/防火墙、nginx 是否与后端同域%s\n' "$C_DIM" "$C_OFF"
fi
printf '%s\n' "================================================================"
