#!/usr/bin/env bash
# =============================================================================
# 部署前环境自检（只读，不修改系统）
#
# 用法：
#   sudo ./preflight.sh                     # 装前体检，输出 通过/注意/阻断 清单
#   sudo ./preflight.sh --db-pass 'xxx'     # 同时验证数据库连通性与字符集/时区
#   sudo ./preflight.sh --verify            # 装后验证：服务、接口、前端、库表（六层验证的自动化部分）
#
# 退出码：0 = 无阻断（注意项允许）；1 = 有阻断项，不应继续安装
# 设计原则：宁可在这里多问十句话，也不要在 install 跑到一半炸掉
# =============================================================================
set -uo pipefail

PKG_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib/common.sh
. "$PKG_ROOT/lib/common.sh"

FAIL_N=0; WARN_N=0; OK_N=0
declare -a FAILS=()
VERIFY=0
ALLOW_NOHUP=0

pass() { OK_N=$((OK_N + 1)); printf '  %s✔%s %-24s %s\n' "$C_GRN" "$C_OFF" "$1" "${2:-}"; }
fail() { FAIL_N=$((FAIL_N + 1)); FAILS+=("$1：${2:-}"); printf '  %s✘%s %-24s %s\n' "$C_RED" "$C_OFF" "$1" "${2:-}"; }
note() { WARN_N=$((WARN_N + 1)); printf '  %s!%s %-24s %s\n' "$C_YEL" "$C_OFF" "$1" "${2:-}"; }

usage() {
  sed -n '3,12p' "$0" | sed 's/^# \{0,1\}//'
  cat <<'EOF'

可选参数：
  --db-host <host>     数据库地址（默认 127.0.0.1）
  --db-port <port>     数据库端口（默认 3306）
  --db-name <name>     数据库名（默认 team_capacity）
  --db-user <user>     数据库账号（默认 root）
  --db-pass <pass>     数据库口令（不传则跳过连通性与字符集检查）
  --port <port>        后端端口（默认 8081）
  --allow-nohup        允许无 systemd 环境（仅演示用，重启不自动拉起）
  --verify             装后验证模式（不跑装前检查）
EOF
}

while [ $# -gt 0 ]; do
  case "$1" in
    --db-host)     DB_HOST="${2:?}"; shift 2 ;;
    --db-port)     DB_PORT="${2:?}"; shift 2 ;;
    --db-user)     DB_USER="${2:?}"; shift 2 ;;
    --db-pass)     DB_PASS="${2:?}"; shift 2 ;;
    --db-name)     DB_NAME="${2:?}"; shift 2 ;;
    --port)        APP_PORT="${2:?}"; shift 2 ;;
    --allow-nohup) ALLOW_NOHUP=1; shift ;;
    --verify)      VERIFY=1; shift ;;
    # 以下参数与自检无关，但会随 deploy.sh 一起透传，忽略即可（带取值的跳两格）
    --jwt-secret|--server-name|--xmx) shift 2 ;;
    --yes|-y|--force|--dry-run|--skip-db|--skip-nginx|--no-start|--force-env) shift ;;
    -h|--help) usage; exit 0 ;;
    *) die "未知参数：$1（--help 查看用法）" ;;
  esac
done

EFFECTIVE_PORT="$APP_PORT"

# =============================================================================
# 装后验证模式
# =============================================================================
if [ "$VERIFY" = "1" ]; then
  printf '%s\n' "================================================================"
  printf '  %s 装后验证（v%s）\n' "$APP_NAME" "$(pkg_version)"
  printf '%s\n' "================================================================"

  step "1/5 服务进程"
  if have_systemd; then
    if systemctl is-active "$APP_NAME" >/dev/null 2>&1; then
      pass "服务状态" "active (running)"
    else
      fail "服务状态" "$(systemctl is-active "$APP_NAME" 2>/dev/null || echo unknown)"
      hint "journalctl -u $APP_NAME -n 60 --no-pager"
    fi
  else
    if [ -f "$APP_PID_FILE" ] && kill -0 "$(cat "$APP_PID_FILE")" 2>/dev/null; then
      pass "服务状态" "nohup 进程存活（pid $(cat "$APP_PID_FILE")）"
    else
      fail "服务状态" "无 systemd 且 pid 文件无效"
    fi
  fi

  step "2/5 后端接口（Web + 数据源 + SQL）"
  if check_health "$APP_PORT"; then
    pass "健康检查" "POST $HEALTH_PATH → code:200"
  else
    fail "健康检查" "响应：${HEALTH_LAST_BODY:0:120}"
    hint "curl -s -X POST 127.0.0.1:$APP_PORT$HEALTH_PATH -H 'Content-Type: application/json' -d '{}'"
  fi

  step "3/5 前端与反向代理"
  if [ -f "$APP_WEB_DIR/index.html" ]; then
    pass "前端产物" "$(ls "$APP_WEB_DIR/static/js" 2>/dev/null | wc -l) 个 chunk"
  else
    fail "前端产物" "缺少 $APP_WEB_DIR/index.html"
  fi
  if command -v curl >/dev/null 2>&1; then
    code="$(curl -s -o /dev/null -w '%{http_code}' -m 5 http://127.0.0.1/ 2>/dev/null || echo 000)"
    if [ "$code" = "200" ]; then
      pass "首页可访问" "GET http://127.0.0.1/ → 200"
    else
      fail "首页可访问" "GET http://127.0.0.1/ → $code"
      hint "nginx -t && systemctl status nginx --no-pager；确认 80 端口未被其它站点占用"
    fi
  fi

  step "4/5 数据库表"
  if [ -n "$DB_PASS" ] && db_reachable; then
    n="$(mysql_exec_sql_db "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$DB_NAME' AND table_name NOT LIKE 'team_schema_%'" 2>/dev/null || echo '?')"
    if [ "$n" -ge 15 ] 2>/dev/null; then
      pass "业务表数量" "$n 张（期望 ≥15：人员/任务/需求项/配置/账号权限/条线）"
    else
      fail "业务表数量" "$n 张（期望 ≥15）"
      hint "请按序执行 db/migrations 下全部脚本；手工排查：mysql -h$DB_HOST -u$DB_USER -p $DB_NAME -e 'show tables;'"
    fi
  else
    note "业务表数量" "未提供 --db-pass，跳过"
  fi

  step "5/5 配置生效"
  if [ -f "$APP_ENV_FILE" ]; then
    s="$(env_get TEAM_JWT_SECRET)"
    if [ "${#s}" -ge 32 ]; then
      pass "TEAM_JWT_SECRET" "已配置（${#s} 位）"
    else
      fail "TEAM_JWT_SECRET" "缺失或不足 32 位，应用会启动失败"
    fi
    _admin_pwd="$(env_get TEAM_ADMIN_PASSWORD)"
    if [ -n "$_admin_pwd" ]; then
      pass "TEAM_ADMIN_PASSWORD" "已配置（仅 team_user 为空时创建初始管理员）"
    else
      note "TEAM_ADMIN_PASSWORD" "未配置：仅首次安装（team_user 为空）时必需，升级已有环境可忽略"
    fi
    pass "env 文件" "$APP_ENV_FILE（$(stat -c '%a %U:%G' "$APP_ENV_FILE" 2>/dev/null || echo '权限未知')）"
  else
    fail "env 文件" "缺少 $APP_ENV_FILE"
  fi

  printf '\n%s\n' "================================================================"
  printf '  验证结果：%s%d 项通过%s，%s%d 项阻断%s\n' "$C_GRN" "$OK_N" "$C_OFF" "$C_RED" "$FAIL_N" "$C_OFF"
  printf '%s\n' "================================================================"
  if [ "$FAIL_N" -gt 0 ]; then
    for f in "${FAILS[@]}"; do printf '  - %s\n' "$f"; done
    exit 1
  fi
  printf '\n%s全部通过，可以交付。%s\n\n' "$C_GRN" "$C_OFF"
  exit 0
fi

# =============================================================================
# 装前检查
# =============================================================================
printf '%s\n' "================================================================"
printf '  %s 部署前环境自检（v%s）\n' "$APP_NAME" "$(pkg_version)"
printf '  发布包：%s\n' "$PKG_ROOT"
printf '  主机：%s  内核：%s\n' "$(hostname 2>/dev/null || echo '-')" "$(uname -r)"
printf '%s\n' "================================================================"

# ---- 1. 权限与系统 ---------------------------------------------------------
step "1/11 权限与操作系统"
if [ "$(id -u)" -eq 0 ]; then
  pass "root 权限" "当前用户 $(id -un)"
else
  fail "root 权限" "需用 sudo 执行（安装要建用户、写 /etc/systemd、改属主）"
  hint "sudo ./preflight.sh"
fi

OS_NAME="$(. /etc/os-release 2>/dev/null && echo "${PRETTY_NAME:-unknown}" || echo unknown)"
ARCH="$(uname -m)"
case "$ARCH" in
  x86_64|aarch64|arm64) pass "CPU 架构" "$ARCH（jar 为纯 Java 产物，架构无关）" ;;
  *) note "CPU 架构" "$ARCH 未验证，jar 理论可运行" ;;
esac
pass "操作系统" "$OS_NAME"

# ---- 2. Java ---------------------------------------------------------------
step "2/11 Java 运行环境（必须 1.8）"
if command -v java >/dev/null 2>&1; then
  # 不要用 `java -version 2>&1 | head -1`：设了 JAVA_TOOL_OPTIONS 时首行是
  # "Picked up JAVA_TOOL_OPTIONS: ..."，会把 JDK 8 误判成版本不对（实测踩到）
  JAVA_VER_RAW="$(java -version 2>&1)"
  JAVA_VER_LINE="$(printf '%s\n' "$JAVA_VER_RAW" | grep -E 'version "' | head -1)"
  if printf '%s' "$JAVA_VER_RAW" | grep -qE 'version "(1\.8|8)'; then
    pass "Java 版本" "1.8（与构建基线一致）"
  else
    fail "Java 版本" "${JAVA_VER_LINE:-未知} —— 本项目只支持 JDK 8"
    hint "yum install -y java-1.8.0-openjdk-headless  （离线：rpm -Uvh java-1.8.0-openjdk*.rpm）"
  fi
  JAVA_BIN="$(command -v java)"
  pass "java 路径" "$JAVA_BIN"
else
  fail "Java 版本" "未安装 java，或不在 PATH 中"
  hint "yum install -y java-1.8.0-openjdk-headless  （离线：rpm -Uvh java-1.8.0-openjdk*.rpm）"
fi

# ---- 3. 服务托管 -----------------------------------------------------------
step "3/11 服务托管（systemd）"
if have_systemd; then
  pass "systemd" "可用，服务以 systemd 托管（开机自启 + 崩溃重启）"
elif [ "$ALLOW_NOHUP" = "1" ]; then
  note "systemd" "不可用，已指定 --allow-nohup：进程不会开机自启/崩溃自恢复"
else
  fail "systemd" "不可用（容器环境？），无法保证重启自恢复"
  hint "生产必须用 systemd；仅演示可加 --allow-nohup 跳过本项"
fi

# ---- 4. 反向代理 -----------------------------------------------------------
step "4/11 反向代理（nginx，前端与接口必须同域）"
if command -v nginx >/dev/null 2>&1; then
  pass "nginx" "$(nginx -v 2>&1 | sed 's#nginx version: ##')"
  if [ -d /etc/nginx/conf.d ]; then
    pass "配置目录" "/etc/nginx/conf.d"
  else
    note "配置目录" "未找到 /etc/nginx/conf.d，install 会尝试 sites-enabled / vhost"
  fi
else
  fail "nginx" "未安装：前端静态文件与 /udp-aplt/ 反代都需要它"
  hint "yum install -y nginx  （离线：rpm -Uvh nginx-*.rpm）"
fi

# ---- 5. 端口 ---------------------------------------------------------------
step "5/11 端口占用"
if port_in_use "$APP_PORT"; then
  if [ -f "$SERVICE_FILE" ] || [ -f "$APP_PID_FILE" ]; then
    note "端口 $APP_PORT" "已被占用，看起来是本服务（升级场景，install 会先停后起）"
  else
    fail "端口 $APP_PORT" "被其他进程占用：$(port_owner "$APP_PORT")"
    hint "ss -ltnp | grep $APP_PORT  → 换端口：--port 8082"
  fi
else
  pass "端口 $APP_PORT" "空闲"
fi
if port_in_use 80; then
  pass "端口 80" "已被占用（通常是 nginx，正常）"
else
  note "端口 80" "空闲 —— 装完由本脚本写入的 nginx 站点接管"
fi

# ---- 6. 资源 ---------------------------------------------------------------
step "6/11 磁盘与内存"
DISK_TARGET="/opt"; [ -d "$DISK_TARGET" ] || DISK_TARGET="/"
DISK_FREE_MB="$(df -Pm "$DISK_TARGET" 2>/dev/null | awk 'NR==2{print $4}')"
if [ -n "${DISK_FREE_MB:-}" ] && [ "$DISK_FREE_MB" -ge 800 ]; then
  pass "磁盘余量" "${DISK_FREE_MB} MB（≥800 MB）"
elif [ -n "${DISK_FREE_MB:-}" ] && [ "$DISK_FREE_MB" -ge 300 ]; then
  note "磁盘余量" "${DISK_FREE_MB} MB（建议 ≥800 MB：jar 55 MB + 前端 + 备份 + 日志 + dump）"
elif [ -n "${DISK_FREE_MB:-}" ]; then
  fail "磁盘余量" "${DISK_FREE_MB} MB —— 不足以放下 jar 与备份"
else
  note "磁盘余量" "无法检测"
fi

MEM_MB="$(awk '/MemTotal/{printf "%d", $2/1024}' /proc/meminfo 2>/dev/null || echo 0)"
if [ "${MEM_MB:-0}" -ge 3800 ]; then
  pass "内存" "${MEM_MB} MB"
elif [ "${MEM_MB:-0}" -ge 1800 ]; then
  note "内存" "${MEM_MB} MB —— 可用，但 -Xmx1536m 偏紧，建议 --xmx 1024m"
else
  fail "内存" "${MEM_MB} MB —— 过低，无法与 MySQL 共存"
fi

# ---- 7. 数据库 -------------------------------------------------------------
step "7/11 数据库（MySQL 8.0）"
if command -v "$MYSQL_BIN" >/dev/null 2>&1; then
  pass "mysql 客户端" "$("$MYSQL_BIN" --version 2>/dev/null | sed 's/.*Ver //;s/ for.*//')"
  if [ -z "$DB_PASS" ]; then
    note "数据库连通性" "未提供 --db-pass，跳过（install 时会验证）"
  elif db_reachable; then
    SRV_VER="$(mysql_exec_sql "SELECT VERSION()" 2>/dev/null | head -1)"
    pass "数据库连通性" "$DB_USER@$DB_HOST:$DB_PORT  →  $SRV_VER"
    case "$SRV_VER" in
      8.*) pass "数据库版本" "8.x（与基线一致）" ;;
      *)   note "数据库版本" "$SRV_VER —— 基线为 8.0，低版本在 utf8mb4 排序规则上可能不一致" ;;
    esac
    # 字符集与排序规则：不是 utf8mb4_bin，「张」与「章」会在唯一索引里被判重（不报错，最危险）
    CS="$(mysql_exec_sql "SELECT @@character_set_server" 2>/dev/null | head -1)"
    CO="$(mysql_exec_sql "SELECT @@collation_server" 2>/dev/null | head -1)"
    if [ "$CS" = "utf8mb4" ] && [ "$CO" = "utf8mb4_bin" ]; then
      pass "服务端字符集" "$CS / $CO"
    else
      note "服务端字符集" "$CS / $CO —— 建议 utf8mb4 / utf8mb4_bin"
      hint "my.cnf：character-set-server=utf8mb4 / collation-server=utf8mb4_bin 后重启 mysqld"
    fi
    TZ_DB="$(mysql_exec_sql "SELECT @@global.time_zone" 2>/dev/null | head -1)"
    case "$TZ_DB" in
      +08:00|Asia/Shanghai|SYSTEM) pass "数据库时区" "$TZ_DB" ;;
      *) note "数据库时区" "$TZ_DB —— 建议 '+08:00'" ;;
    esac
    if mysql_exec_sql "SHOW DATABASES LIKE '$DB_NAME'" 2>/dev/null | grep -q "$DB_NAME"; then
      note "数据库 $DB_NAME" "已存在（升级场景，install 按 schema_history 跳过已执行脚本）"
    else
      pass "数据库 $DB_NAME" "不存在，首次安装将创建"
    fi
  else
    fail "数据库连通性" "$DB_USER@$DB_HOST:$DB_PORT 连接失败"
    hint "检查口令 / 防火墙 3306 / MySQL 是否启动；远程库需 allowPublicKeyRetrieval=true"
  fi
else
  fail "mysql 客户端" "未安装（只用于建表；装不了可加 --skip-db 由 DBA 手工执行 db/migrations）"
  hint "yum install -y mysql  （离线：rpm -Uvh mysql-community-client*.rpm）"
fi

# ---- 8. 时区与编码 ---------------------------------------------------------
step "8/11 时区与编码"
SYS_TZ="$(timedatectl show -p Timezone --value 2>/dev/null || cat /etc/timezone 2>/dev/null || echo unknown)"
case "$SYS_TZ" in
  Asia/Shanghai) pass "系统时区" "$SYS_TZ" ;;
  *) note "系统时区" "$SYS_TZ —— 建议 Asia/Shanghai（JVM 已固定 GMT+8，但日志会与 date 差 8 小时）"
     hint "timedatectl set-timezone Asia/Shanghai" ;;
esac
SYS_ENC="$(locale charmap 2>/dev/null || echo unknown)"
case "$SYS_ENC" in
  UTF-8|utf8) pass "系统编码" "$SYS_ENC" ;;
  *) note "系统编码" "$SYS_ENC —— 建议 LANG=zh_CN.UTF-8 或 en_US.UTF-8" ;;
esac

# ---- 9. 发布包完整性 -------------------------------------------------------
step "9/11 发布包完整性"
if check_pkg_layout; then
  pass "包结构" "关键文件齐全"
else
  fail "包结构" "缺少：$PKG_MISSING"
  hint "重新解包发布包，或重新执行 ./deploy/release.sh --tar"
fi
[ -f "$PKG_ROOT/app/$APP_NAME.jar" ] \
  && pass "后端产物" "$APP_NAME.jar $(du -h "$PKG_ROOT/app/$APP_NAME.jar" | awk '{print $1}')" \
  || fail "后端产物" "缺少 app/$APP_NAME.jar（重新解包发布包）"
[ -f "$PKG_ROOT/web/index.html" ] \
  && pass "前端产物" "web/index.html（chunk $(ls "$PKG_ROOT/web/static/js" 2>/dev/null | wc -l) 个）" \
  || fail "前端产物" "缺少 web/index.html"
MIG_N="$(ls "$PKG_ROOT"/db/migrations/*.sql 2>/dev/null | wc -l)"
[ "$MIG_N" -ge 1 ] && pass "迁移脚本" "$MIG_N 个" || fail "迁移脚本" "db/migrations 下无 .sql"

if [ -f "$PKG_ROOT/SHA256SUMS" ]; then
  # 用 -c --quiet 的退出码判断，而不是 grep 'failed'：清单被写坏（如空哈希）时，
  # sha256sum 只报「没有格式正确的行」，不含 failed，会假通过。
  if ( cd "$PKG_ROOT" && { sha256sum -c --quiet SHA256SUMS 2>/dev/null || shasum -a 256 -c SHA256SUMS >/dev/null 2>&1; } ); then
    pass "文件校验" "SHA256SUMS 全部通过（$(wc -l < "$PKG_ROOT/SHA256SUMS" | tr -d ' ') 个文件）"
  else
    fail "文件校验" "有文件与清单不符或清单损坏"
    hint "重新传输发布包（压缩包损坏有时不报错，直到运行时才炸）"
  fi
else
  note "文件校验" "缺少 SHA256SUMS，无法确认传输过程未损坏"
fi

# 脚本语法：包内脚本被手改过、或传输时换行被转成 CRLF，都会在这里暴露
_syn_bad=""
for f in deploy.sh install.sh preflight.sh rollback.sh lib/common.sh; do
  [ -f "$PKG_ROOT/$f" ] || continue
  bash -n "$PKG_ROOT/$f" 2>/dev/null || _syn_bad="$_syn_bad $f"
done
if [ -z "$_syn_bad" ]; then
  pass "脚本语法" "bash -n 全部通过"
else
  fail "脚本语法" "无法解析：$_syn_bad（可能被 CRLF 换行破坏）"
  hint "sed -i 's/\\r$//' *.sh lib/common.sh"
fi

# ---- 10. 防火墙 ------------------------------------------------------------
step "10/11 防火墙与 SELinux"
if command -v firewall-cmd >/dev/null 2>&1 && firewall-cmd --state >/dev/null 2>&1; then
  if firewall-cmd --list-ports 2>/dev/null | grep -qE '(^| )80/tcp( |$)' \
     || firewall-cmd --list-services 2>/dev/null | grep -qE '(^| )http( |$)'; then
    pass "放行 80/tcp" "firewalld 已放行"
  else
    note "放行 80/tcp" "firewalld 未放行，外部打不开（表现为「装成功但页面进不去」）"
    hint "firewall-cmd --permanent --add-service=http && firewall-cmd --reload"
  fi
elif command -v ufw >/dev/null 2>&1 && ufw status 2>/dev/null | grep -q "Status: active"; then
  if ufw status 2>/dev/null | grep -qE '^80(/tcp)?[[:space:]]+ALLOW'; then
    pass "放行 80/tcp" "ufw 已放行"
  else
    note "放行 80/tcp" "ufw 未放行 80"
    hint "ufw allow 80/tcp"
  fi
else
  pass "防火墙" "未检测到 firewalld/ufw 运行（若前面有硬件防火墙，需另行放行 80）"
fi

if command -v getenforce >/dev/null 2>&1 && [ "$(getenforce 2>/dev/null)" = "Enforcing" ]; then
  note "SELinux" "Enforcing —— nginx 读 /opt 下文件可能 403"
  hint "chcon -R -t httpd_sys_content_t $APP_WEB_DIR"
else
  pass "SELinux" "非 Enforcing"
fi

# ---- 11. 已有安装状态 ------------------------------------------------------
step "11/11 已有安装状态"
if [ -d "$APP_HOME" ]; then
  note "安装目录" "$APP_HOME 已存在 → 按「升级」处理，旧 jar 备份为 $APP_NAME.jar.prev"
else
  pass "安装目录" "$APP_HOME 不存在 → 按「首次安装」处理"
fi
if id "$APP_USER" >/dev/null 2>&1; then
  note "运行账号" "$APP_USER 已存在（复用）"
else
  pass "运行账号" "$APP_USER 不存在（将创建系统账号，nologin）"
fi
if [ -f "$APP_ENV_FILE" ]; then
  note "环境变量文件" "$APP_ENV_FILE 已存在 —— install 默认不覆盖（避免冲掉现网密钥）"
  ENV_PORT="$(env_get SERVER_PORT)"
  if [ -n "$ENV_PORT" ] && [ "$ENV_PORT" != "$APP_PORT" ]; then
    note "端口不一致" "env 为 $ENV_PORT，本次参数 $APP_PORT —— 安装以 env 为准（避免 nginx 与后端错位）"
  fi
  ENV_URL="$(env_get DB_URL)"
  if [ -n "$ENV_URL" ]; then
    PARSED="$(parse_db_url "$ENV_URL")"
    if [ -n "$PARSED" ]; then
      set -- $PARSED
      if [ "$3" != "$DB_NAME" ] || [ "$1" != "$DB_HOST" ]; then
        note "数据库不一致" "env 指向 $1:$2/$3，本次参数 $DB_HOST:$DB_PORT/$DB_NAME —— 安装以 env 为准"
      fi
    fi
  fi
else
  pass "环境变量文件" "不存在（将按参数生成，权限 640 root:$APP_USER）"
fi
if have_systemd && systemctl is-enabled "$APP_NAME" >/dev/null 2>&1; then
  note "开机自启" "已 enable"
fi

# ---- 汇总 ------------------------------------------------------------------
printf '\n%s\n' "================================================================"
printf '  结果：%s%d 项通过%s，%s%d 项注意%s，%s%d 项阻断%s\n' \
  "$C_GRN" "$OK_N" "$C_OFF" "$C_YEL" "$WARN_N" "$C_OFF" "$C_RED" "$FAIL_N" "$C_OFF"
printf '%s\n' "================================================================"

if [ "$FAIL_N" -gt 0 ]; then
  printf '\n%s以下问题必须先解决，否则不要继续安装：%s\n' "$C_RED" "$C_OFF"
  for f in "${FAILS[@]}"; do printf '  - %s\n' "$f"; done
  printf '\n修完重跑本脚本即可（只读，可反复执行）。\n\n'
  exit 1
fi

printf '\n%s环境满足安装条件（%d 项注意项不影响安装）。%s下一步：%ssudo ./deploy.sh%s\n\n' \
  "$C_GRN" "$WARN_N" "$C_OFF" "$C_DIM" "$C_OFF"
exit 0
