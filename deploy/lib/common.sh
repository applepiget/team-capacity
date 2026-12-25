#!/usr/bin/env bash
# =============================================================================
# 公共函数库：被 preflight.sh / install.sh / rollback.sh / deploy.sh source
#
# 约定：
#   1. 只定义函数与常量，不产生副作用（不建目录、不改权限）
#   2. 所有路径以 PKG_ROOT（脚本所在发布包根目录）为基准，不依赖调用者的 cwd
#   3. 任何函数失败都应「返回非 0」或「die」，不要只打印错误继续往下跑
#   4. 兼容 bash 4.2（CentOS 7）：不使用关联数组、${var,,}、mapfile 等 4.3+ 语法
# =============================================================================

PKG_ROOT="${PKG_ROOT:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"

# ---- 部署布局（改这里就够，install/rollback/preflight 全部跟随）-------------
APP_NAME="team-capacity"
APP_USER="${APP_USER:-teamapp}"
APP_HOME="${APP_HOME:-/opt/team-capacity}"
APP_APP_DIR="$APP_HOME/app"
APP_WEB_DIR="$APP_HOME/web"
APP_LOG_DIR="$APP_HOME/logs"
APP_TMP_DIR="$APP_HOME/tmp"
APP_DUMP_DIR="$APP_HOME/dump"
APP_DB_DIR="$APP_HOME/db"
APP_BACKUP_DIR="$APP_HOME/backup"
APP_PROOF_DIR="$APP_HOME/uploads/line-proof"
APP_ENV_FILE="$APP_HOME/$APP_NAME.env"
APP_JAR="$APP_APP_DIR/$APP_NAME.jar"
APP_JAR_PREV="$APP_APP_DIR/$APP_NAME.jar.prev"
APP_PID_FILE="$APP_HOME/$APP_NAME.pid"
APP_DOC="$APP_HOME/部署说明书.md"
# 可被环境变量覆盖：便于自测把 /etc 重定向到临时目录（生产不设置即为默认值）
SERVICE_FILE="${SERVICE_FILE:-/etc/systemd/system/$APP_NAME.service}"

# 后端端口与接口前缀（前缀写在各 Controller 上，不是 context-path）
APP_PORT="${APP_PORT:-8081}"
API_PREFIX="/udp-aplt/team"
HEALTH_PATH="$API_PREFIX/health"
LOGIN_PATH="$API_PREFIX/auth/login"

# 数据库默认值（可被 --db-* 参数或 env 覆盖）
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-team_capacity}"
DB_USER="${DB_USER:-root}"
DB_PASS="${DB_PASS:-}"

# JVM 参数：systemd ExecStart 与无 systemd 的 nohup 分支共用同一份，避免两套行为
JVM_OPTS_DEFAULT="-Xms512m -Xmx1536m -XX:+UseSerialGC -Dfile.encoding=UTF-8 -Duser.timezone=GMT+8 -Djava.io.tmpdir=$APP_TMP_DIR -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=$APP_DUMP_DIR"
JVM_OPTS="${JVM_OPTS:-$JVM_OPTS_DEFAULT}"

# ---- 输出 -------------------------------------------------------------------
if [ -t 1 ] && [ -z "${NO_COLOR:-}" ]; then
  C_RED=$'\033[31m'; C_GRN=$'\033[32m'; C_YEL=$'\033[33m'; C_BLU=$'\033[36m'; C_DIM=$'\033[2m'; C_OFF=$'\033[0m'
else
  C_RED=''; C_GRN=''; C_YEL=''; C_BLU=''; C_DIM=''; C_OFF=''
fi

log()  { printf '%s\n' "$*"; }
info() { printf '%s[信息]%s %s\n' "$C_BLU" "$C_OFF" "$*"; }
ok()   { printf '%s[成功]%s %s\n' "$C_GRN" "$C_OFF" "$*"; }
warn() { printf '%s[注意]%s %s\n' "$C_YEL" "$C_OFF" "$*" >&2; }
err()  { printf '%s[错误]%s %s\n' "$C_RED" "$C_OFF" "$*" >&2; }
step() { printf '\n%s==> %s%s\n' "$C_BLU" "$*" "$C_OFF"; }
# hint：给人看的「下一步执行什么」，统一缩进，便于现场照抄
hint() { printf '        %s↳ %s%s\n' "$C_DIM" "$*" "$C_OFF"; }
die()  { err "$*"; exit 1; }

# ---- 前提检查 ---------------------------------------------------------------
need_root() {
  [ "$(id -u)" -eq 0 ] || die "需要 root 权限：请用 sudo 执行本脚本"
}

need_cmd() {
  command -v "$1" >/dev/null 2>&1 || die "缺少命令：$1（$2）"
}

# systemd 是否可真正托管服务。
# SYSTEMD_AVAILABLE=1/0 可强制指定（自测用）；auto 时按「有 systemctl 且 /run/systemd/system 存在」判定
have_systemd() {
  case "${SYSTEMD_AVAILABLE:-auto}" in
    1) return 0 ;;
    0) return 1 ;;
  esac
  command -v systemctl >/dev/null 2>&1 && [ -d /run/systemd/system ]
}

# 目录是否可写（不创建）
dir_writable() { [ -d "$1" ] && [ -w "$1" ]; }

# ---- 幂等动作 ---------------------------------------------------------------
ensure_dir() {
  local d="$1" owner="${2:-root:root}" mode="${3:-755}"
  [ -d "$d" ] && return 0
  if [ "${DRY_RUN:-0}" = "1" ]; then
    info "[干跑] 将创建目录 $d（$owner $mode）"
    return 0
  fi
  mkdir -p "$d" || die "创建目录失败：$d"
  chown "$owner" "$d" 2>/dev/null || true
  chmod "$mode" "$d" 2>/dev/null || true
}

# 备份一个文件为 .bak.<时间戳>，只保留最近 3 份
backup_file() {
  local f="$1"
  [ -f "$f" ] || return 0
  if [ "${DRY_RUN:-0}" = "1" ]; then
    info "[干跑] 将备份 $f"
    return 0
  fi
  local ts; ts="$(date +%Y%m%d%H%M%S)"
  cp -p "$f" "$f.bak.$ts" || { warn "备份失败：$f"; return 1; }
  ls -1t "$f".bak.* 2>/dev/null | tail -n +4 | while read -r old; do rm -f "$old"; done
  info "已备份 $f → $f.bak.$ts"
}

# ---- 网络与进程 -------------------------------------------------------------
port_in_use() {
  local p="$1"
  if command -v ss >/dev/null 2>&1; then
    ss -ltn 2>/dev/null | awk '{print $4}' | grep -qE "[:.]$p\$"
  elif command -v netstat >/dev/null 2>&1; then
    netstat -ltn 2>/dev/null | awk '{print $4}' | grep -qE "[:.]$p\$"
  else
    return 1
  fi
}

# 端口被哪个进程占用（尽力而为，失败给空串）
port_owner() {
  local p="$1" out=""
  out="$( (ss -ltnp 2>/dev/null || netstat -ltnp 2>/dev/null) | grep -E "[:.]$p[[:space:]]" | head -1 )"
  printf '%s' "$out"
}

# 服务健康检查：期望 HTTP 200 且信封 code=200
# 用 /health 的原因：M-05 后 person/list 等全部业务接口需登录，健康检查改为免鉴权白名单接口，
# 仅执行 SELECT 1 验证数据源（不读业务数据、不受管理员首次改密影响）
check_health() {
  local port="${1:-${EFFECTIVE_PORT:-$APP_PORT}}" body
  if command -v curl >/dev/null 2>&1; then
    body="$(curl -s -m 5 -X POST "http://127.0.0.1:$port$HEALTH_PATH" \
              -H 'Content-Type: application/json' -d '{}' 2>/dev/null || true)"
  elif command -v wget >/dev/null 2>&1; then
    body="$(wget -q -T 5 -O - --header='Content-Type: application/json' \
              --post-data='{}' "http://127.0.0.1:$port$HEALTH_PATH" 2>/dev/null || true)"
  else
    warn "无 curl/wget，跳过 HTTP 健康检查（请手工验证 $HEALTH_PATH）"
    return 0
  fi
  case "$body" in
    *'"code":200'*) return 0 ;;
  esac
  HEALTH_LAST_BODY="$body"
  return 1
}

wait_healthy() {
  local timeout="${1:-90}" i=0
  while [ "$i" -lt "$timeout" ]; do
    check_health && return 0
    i=$((i + 3))
    sleep 3
  done
  return 1
}

# ---- 交互 -------------------------------------------------------------------
# 非交互环境（CI / 堡垒机 / ssh -T）下 ask 直接取默认值，避免挂住整条流水线
ask() {
  local prompt="$1" default="${2:-}" answer
  if [ ! -t 0 ]; then printf '%s' "$default"; return 0; fi
  if [ -n "$default" ]; then
    read -r -p "$prompt [$default]: " answer
    printf '%s' "${answer:-$default}"
  else
    read -r -p "$prompt: " answer
    printf '%s' "$answer"
  fi
}

ask_secret() {
  local prompt="$1" answer
  if [ ! -t 0 ]; then printf '%s' ""; return 0; fi
  read -r -s -p "$prompt: " answer
  printf '\n' >&2
  printf '%s' "$answer"
}

confirm() {
  local prompt="$1" def="${2:-N}" ans
  if [ "${ASSUME_YES:-0}" = "1" ]; then return 0; fi
  if [ ! -t 0 ]; then
    warn "非交互环境，默认按「否」处理：$prompt（自动化请加 --yes）"
    return 1
  fi
  read -r -p "$prompt [y/N]: " ans
  ans="${ans:-$def}"
  case "$ans" in y|Y|yes|YES) return 0 ;; *) return 1 ;; esac
}

# ---- 文本 -------------------------------------------------------------------
gen_secret() {
  # TEAM_JWT_SECRET 少于 32 位应用启动即失败，这里固定 48 位
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -base64 48 | tr -d '\n/+=' | cut -c1-48
  else
    tr -dc 'A-Za-z0-9' </dev/urandom 2>/dev/null | head -c 48
  fi
}

# 初始管理员口令：8~32 位、同时含字母与数字（与 PasswordHasher.validate 一致）
gen_admin_password() {
  local s=""
  if command -v openssl >/dev/null 2>&1; then
    s="$(openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | cut -c1-12)"
  fi
  if [ "${#s}" -lt 12 ]; then
    s="$(tr -dc 'A-Za-z0-9' </dev/urandom 2>/dev/null | head -c 12)"
  fi
  # 补大写、小写、数字、特殊字符，保证 16 位强口令策略必满足
  printf '%sAa7@' "${s:0:12}"
}

# 读取 env 文件里的某个键（不存在给空串）
env_get() {
  local key="$1" file="${2:-$APP_ENV_FILE}"
  [ -f "$file" ] || return 0
  grep -E "^$key=" "$file" 2>/dev/null | head -1 | cut -d= -f2- | sed 's/^"//; s/"$//'
}

# 解析 JDBC URL → "host port dbname"（失败给空串）
# 形如 jdbc:mysql://h:p/db?params
parse_db_url() {
  printf '%s' "$1" | sed -n 's#^jdbc:mysql://\([^:/?]*\):\([0-9]*\)/\([^?]*\).*#\1 \2 \3#p'
}

# ---- 数据库 -----------------------------------------------------------------
# 数据库客户端路径：默认 mysql；内网若只有 mariadb 客户端，可 export MYSQL_BIN=mariadb
MYSQL_BIN="${MYSQL_BIN:-mysql}"

# 执行 SQL 文件（密码走 MYSQL_PWD 环境，避免 ps 泄漏）
#
# 【必须绑定库名】database/migrations 下的脚本只写 `CREATE TABLE \`team_person\``，
# 不含 USE、也不限定库名；不给 mysql 传库名就会 "ERROR 1046 (3D000): No database selected"，
# 表现为第 2 个脚本（第 1 个是 CREATE DATABASE）起全部失败。调用方须保证库已存在
# （install.sh 在循环前已 CREATE DATABASE IF NOT EXISTS）。
# 之所以不在每个 SQL 里写 USE：①库名可被 --db-name 改，硬编码会让自定义库名失效；
# ②改 SQL 内容会改变 checksum，已执行过的环境会触发 team_schema_history 冲突。
mysql_exec_file() {
  local file="$1" db="${2:-$DB_NAME}"
  # ${db:+"$db"}：db 为空时整体不展开，避免 bash 4.2 + set -u 下空数组展开报 unbound
  MYSQL_PWD="$DB_PASS" "$MYSQL_BIN" \
    -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" \
    --default-character-set=utf8mb4 ${db:+"$db"} \
    < "$file"
}

mysql_exec_sql() {
  local sql="$1"
  MYSQL_PWD="$DB_PASS" "$MYSQL_BIN" \
    -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" \
    --default-character-set=utf8mb4 -N -B -e "$sql"
}

# 连到目标库执行（查 schema_history / 表清单）
mysql_exec_sql_db() {
  local sql="$1"
  MYSQL_PWD="$DB_PASS" "$MYSQL_BIN" \
    -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" --default-character-set=utf8mb4 \
    ${DB_NAME:+"$DB_NAME"} -N -B -e "$sql"
}

db_reachable() {
  MYSQL_PWD="$DB_PASS" "$MYSQL_BIN" \
    -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" \
    -e "SELECT 1" >/dev/null 2>&1
}

# ---- 校验 -------------------------------------------------------------------
sha256_of() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | awk '{print $1}'
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    echo "no-sha256-tool"
  fi
}

pkg_version() {
  if [ -f "$PKG_ROOT/VERSION" ]; then head -1 "$PKG_ROOT/VERSION"; else echo "unknown"; fi
}

# 发布包结构自检：缺关键文件返回非 0，并把缺项写入 PKG_MISSING
check_pkg_layout() {
  PKG_MISSING=""
  local f
  for f in app/$APP_NAME.jar web/index.html lib/common.sh conf/nginx-$APP_NAME.conf \
           conf/$APP_NAME.service conf/$APP_NAME.env.example db/migrations \
           deploy.sh install.sh preflight.sh rollback.sh; do
    [ -e "$PKG_ROOT/$f" ] || PKG_MISSING="$PKG_MISSING $f"
  done
  [ -z "$PKG_MISSING" ]
}
