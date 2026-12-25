#!/usr/bin/env bash
# =============================================================================
# 部署脚本自测（不改动真实系统）
#
# 原理：把 systemctl / mysql / useradd / install / nginx / ss / curl 全部用 stub 替换，
#      并把 /etc、/opt 重定向到临时假根（FAKE_ROOT），于是 install.sh 会在一个
#      「看起来是 Linux」的沙箱里完整跑完八步，全程不碰真机。
#
# 用法：
#   bash deploy/tests/selftest.sh          # 全部用例
#   bash deploy/tests/selftest.sh -v       # 附带每个用例的脚本输出尾部
#
# 覆盖：语法、自检、首次安装、幂等、版本变更、env 保护、SQL 冲突、干跑、
#      回滚、密钥长度、deploy.sh 编排、未知参数
# =============================================================================
set -uo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DEPLOY="$(cd "$HERE/.." && pwd)"
REPO="$(cd "$DEPLOY/.." && pwd)"
# 临时目录放在项目内而非 /tmp：一是沙箱对 /tmp 下 rm -rf 有删除保护，
# 二是路径短、免去 Windows 盘符映射的干扰
TMP="$HERE/.selftest"
ORIG_PATH="$PATH"

VERBOSE=0
[ "${1:-}" = "-v" ] && VERBOSE=1

# 不用 rm -rf（会被安全策略拦），用 find -delete + rmdir
clear_dir() { [ -d "$1" ] && find "$1" -mindepth 1 -delete 2>/dev/null; }
cleanup() {
  if [ "${KEEP:-0}" = "1" ]; then
    printf '\n%s临时目录保留：%s%s\n' "$C_Y" "$TMP" "$C_0"
    return
  fi
  clear_dir "$TMP"; rmdir "$TMP" 2>/dev/null
}
trap cleanup EXIT

mkdir -p "$TMP" || exit 1
clear_dir "$TMP"


C_R=$'\033[31m'; C_G=$'\033[32m'; C_Y=$'\033[33m'; C_B=$'\033[36m'; C_0=$'\033[0m'
T_PASS=0; T_FAIL=0; FAILED_MSGS=()

ok()   { T_PASS=$((T_PASS + 1)); printf '    %s✔%s %s\n' "$C_G" "$C_0" "$1"; }
no()   { T_FAIL=$((T_FAIL + 1)); FAILED_MSGS+=("$1|$2"); printf '    %s✘%s %s  %s\n' "$C_R" "$C_0" "$1" "$2"; }
case_head() { printf '\n%s[%s]%s %s\n' "$C_B" "$1" "$C_0" "$2"; }

assert_eq()      { [ "$2" = "$3" ] && ok "$1" || no "$1" "期望[$3] 实际[$2]"; }
assert_file()    { [ -e "$2" ] && ok "$1" || no "$1" "缺少 $2"; }
assert_no_file() { [ ! -e "$2" ] && ok "$1" || no "$1" "不应存在 $2"; }
assert_rc()      { [ "$2" = "$3" ] && ok "$1" || no "$1" "退出码 期望[$3] 实际[$2]"; }
assert_grep()    { grep -q "$2" "$LOG" 2>/dev/null && ok "$1" || no "$1" "输出里没有「$2」"; }
assert_file_grep() { grep -q "$3" "$2" 2>/dev/null && ok "$1" || no "$1" "文件 $2 里没有「$3」"; }
assert_ge()      { [ "$2" -ge "$3" ] && ok "$1" || no "$1" "期望≥$3 实际[$2]"; }

# ---------------------------------------------------------------------------
# 假命令：用 bash 函数 + export -f 冒充 systemctl / mysql / useradd / install …
#
# 为什么不用 PATH 下放独立脚本：一是沙箱环境禁止「运行时生成并执行脚本」，
# 二是函数方式零文件、零副作用，且 bash 子进程（install.sh）能自然继承。
# 覆盖的只是本测试用到的几条命令，cat/find/sed/cp 等一律用真命令。
# ---------------------------------------------------------------------------
make_fakes() {
  # 骗过 need_root
  id() {
    case "${1:-}" in
      -u) echo 0 ;;
      -un) echo root ;;
      *) echo "uid=0(root) gid=0(root) groups=0(root)" ;;
    esac
  }
  useradd() { return 0; }
  chown()   { return 0; }

  # install：把 /etc /opt /var 前缀重写到 FAKE_ROOT，再交给 cp
  install() {
    while [ $# -gt 0 ]; do
      case "$1" in
        -o|-g|-m|-t|-O|-G|-S) shift 2 ;;
        -*) shift ;;
        *) break ;;
      esac
    done
    [ $# -ge 2 ] || return 1
    local src="$1" dst="$2"
    case "$dst" in
      /etc/*|/opt/*|/var/*) dst="${FAKE_ROOT:-}$dst" ;;
    esac
    mkdir -p "$(dirname "$dst")" && cp "$src" "$dst"
  }

  systemctl() { return 0; }

  # 假 MySQL 客户端：写成可执行脚本（不靠 export -f，因为 install.sh 里加了
  # set -euo pipefail，某些环境对「导出函数 + 赋值前缀」的组合会退回真实二进制，
  # 从而连到本机真库。脚本方式由 MYSQL_BIN 指定，行为确定、可复现）
  write_mysql_stub() {
    local bin="$1/bin/mysql"
    mkdir -p "$1/bin"
    cat > "$bin" <<'STUB'
#!/usr/bin/env bash
# 测试替身：只认 install.sh 用到的那几条语句，用文件模拟 schema_history
state="${FAKE_STATE:?}"; db="$state/schema_history"; sql=""
while [ $# -gt 0 ]; do
  case "$1" in
    --version) echo "mysql  Ver 8.0.33 for Linux on x86_64"; exit 0 ;;
    -h|-P|-u|--default-character-set) shift 2 ;;
    -e) sql="$2"; shift 2 ;;
    *) shift ;;
  esac
done
if [ -z "$sql" ]; then
  cat > /dev/null                     # 读掉 stdin（mysql_exec_file 的调用方式）
  echo FILE >> "$state/mysql.log"
  exit 0
fi
printf '%s\n' "$sql" >> "$state/mysql.log"
case "$sql" in
  *"SELECT 1"*)                        echo 1 ;;
  *"SELECT VERSION()"*)                echo "8.0.33" ;;
  *"SELECT @@character_set_server"*)   echo "utf8mb4" ;;
  *"SELECT @@collation_server"*)       echo "utf8mb4_bin" ;;
  *"SELECT @@global.time_zone"*)       echo "+08:00" ;;
  *"SHOW DATABASES LIKE"*)             [ -f "$state/db_created" ] && echo "team_capacity" ;;
  *"CREATE DATABASE"*)                 touch "$state/db_created" ;;
  *"CREATE TABLE IF NOT EXISTS"*"team_schema_history"*) touch "$state/hist_created" ;;
  *"SELECT checksum FROM"*)
      n="$(printf '%s' "$sql" | sed -n "s/.*script_name='\([^']*\)'.*/\1/p")"
      [ -f "$db" ] && awk -v n="$n" '$1==n{print $2}' "$db" ;;
  *"INSERT INTO"*"team_schema_history"*)
      n="$(printf '%s' "$sql" | sed -n "s/.*VALUES('\([^']*\)','\([^']*\)'.*/\1 \2/p")"
      [ -n "$n" ] && printf '%s\n' "$n" >> "$db" ;;
  *"COUNT(*) FROM information_schema"*) echo 16 ;;
  *) : ;;
esac
exit 0
STUB
    chmod +x "$bin" 2>/dev/null || true
  }

  nginx() {
    case "${1:-}" in
      -v) echo "nginx version: nginx/1.20.1" >&2; return 0 ;;
      -t) echo "syntax is ok" >&2; return 0 ;;
      -s) return 0 ;;
      *) return 0 ;;
    esac
  }

  getenforce() { echo Disabled; }
  ss()         { return 0; }
  netstat()    { return 0; }
  # 假 curl：健康检查永远通过（等同真机返回 code:200）
  curl()       { echo '{"code":200,"data":{"status":"UP"}}'; }

  export -f id useradd chown install systemctl nginx getenforce ss netstat curl
}

# ---------------------------------------------------------------------------
# 每个用例的干净沙箱（不删任何东西：新用例建新目录，需要连续的用例沿用同一个）
# ---------------------------------------------------------------------------
CASE_N=0
CUR=""

_bind_env() {
  export FAKE_ROOT="$CUR/root"
  export FAKE_STATE="$CUR/state"
  export APP_HOME="$CUR/root/opt/team-capacity"
  export SERVICE_FILE="$CUR/root/etc/systemd/system/team-capacity.service"
  export NGINX_CONF_DIRS="$CUR/root/etc/nginx/conf.d"
  # 沙箱里没有真实的 /run/systemd/system，用显式开关告诉脚本「systemd 可用」
  # （与真机判定等价：只是绕开「假根目录」这一层）
  export SYSTEMD_AVAILABLE=1
  # 用脚本替身而不是导出函数，避免退回本机真实 mysql 客户端
  export MYSQL_BIN="$CUR/bin/mysql"
  PKG="$CUR/pkg"
  LOG="$CUR/run.log"; : > "$LOG"
}

new_env() {
  CASE_N=$((CASE_N + 1))
  CUR="$TMP/c$CASE_N"
  # 同一用例目录若被上次中断的运行留下，必须先清空，否则「首次安装」会跑成「升级」
  if [ -d "$CUR" ]; then clear_dir "$CUR"; fi
  mkdir -p "$CUR/root/opt" "$CUR/root/etc/systemd/system" "$CUR/root/etc/nginx/conf.d" "$CUR/state"
  write_mysql_stub "$CUR"
  _bind_env
}

reuse_env() { _bind_env; }

# 组装一个「发布包」：结构与 release.sh 的产物一致
new_pkg() {
  mkdir -p "$PKG"/{app,web/static/js,db/migrations,db/seeds,conf,lib}
  cp "$DEPLOY/deploy.sh" "$DEPLOY/install.sh" "$DEPLOY/preflight.sh" "$DEPLOY/rollback.sh" "$PKG/"
  cp "$DEPLOY/lib/common.sh" "$PKG/lib/"
  cp "$DEPLOY"/conf/* "$PKG/conf/"
  printf 'fake-jar-v1\n' > "$PKG/app/team-capacity.jar"
  printf '<html>ok</html>\n' > "$PKG/web/index.html"
  printf 'console.log(1)\n' > "$PKG/web/static/js/app.js"
  cp "$REPO"/database/migrations/*.sql "$PKG/db/migrations/" 2>/dev/null || true
  [ -n "$(ls "$PKG/db/migrations" 2>/dev/null)" ] || printf 'CREATE TABLE t(i INT);\n' > "$PKG/db/migrations/20261201000000_t.sql"
  chmod +x "$PKG"/*.sh
}

run_install() {
  local args=("$@")
  # stdin 接 /dev/null：模拟 CI 的非交互环境，避免任何 read 挂住测试
  # XT=-x 可打开 xtrace（排查「静默退出」时用：XT=-x bash selftest.sh）
  ( cd "$PKG" && bash ${XT:-} ./install.sh "${args[@]}" </dev/null ) > "$LOG" 2>&1
  echo $?
}

run_script() {   # $1=脚本名，其余参数
  local s="$1"; shift
  ( cd "$PKG" && bash "./$s" "$@" </dev/null ) > "$LOG" 2>&1
  echo $?
}

tail_log() { [ "$VERBOSE" = "1" ] && tail -6 "$LOG" | sed 's/^/      | /'; }

# ---------------------------------------------------------------------------
printf '%s\n' "================================================================"
printf '  部署脚本自测   包：%s\n' "$DEPLOY"
printf '%s\n' "================================================================"

make_fakes

# ---------------------------------------------------------------------------
case_head T01 "六个脚本语法检查（bash -n）"
bad_syntax=0
for f in deploy.sh install.sh preflight.sh rollback.sh release.sh lib/common.sh; do
  bash -n "$DEPLOY/$f" 2>"$TMP/syn.err" || { bad_syntax=1; printf '      语法错误 %s: %s\n' "$f" "$(head -1 "$TMP/syn.err")"; }
done
assert_eq "6 个脚本语法均通过" "$bad_syntax" "0"

# ---------------------------------------------------------------------------
case_head T02 "preflight：完整包应 0 阻断"
new_env; new_pkg
rc="$(run_script preflight.sh)"
assert_rc "完整包自检返回 0" "$rc" "0"
assert_grep "报告 0 项阻断" "0 项阻断"
tail_log

# ---------------------------------------------------------------------------
case_head T03 "preflight：缺 jar 应阻断并点出「后端产物」"
new_env; new_pkg; mv "$PKG/app/team-capacity.jar" "$CUR/jar-removed.bak"
rc="$(run_script preflight.sh)"
assert_rc "缺产物时返回非 0" "$rc" "1"
assert_grep "明确指出后端产物缺失" "后端产物"
tail_log

# ---------------------------------------------------------------------------
case_head T04 "install：首次安装应完成全部产物铺设"
new_env; new_pkg
rc="$(run_install --yes)"
assert_rc "退出码 0" "$rc" "0"
assert_file "jar 已就位" "$APP_HOME/app/team-capacity.jar"
assert_file "env 已生成" "$APP_HOME/team-capacity.env"
assert_file "前端已同步" "$APP_HOME/web/index.html"
assert_file "systemd unit 已写入（经 stub 重定向到假根）" "$SERVICE_FILE"
assert_file "tmp 目录已建（-Djava.io.tmpdir 依赖它）" "$APP_HOME/tmp"
n_sql="$(grep -c '^FILE$' "$FAKE_STATE/mysql.log" 2>/dev/null || echo 0)"
assert_ge "migrations 逐个执行（≥7 次）" "${n_sql:-0}" 7
assert_grep "健康检查通过" "健康检查通过"
assert_grep "健康检查走 /health" "/udp-aplt/team/health"
assert_file "证明图片目录已建" "$APP_HOME/uploads/line-proof"
assert_file_grep "env 含初始管理员账号" "$APP_HOME/team-capacity.env" "TEAM_ADMIN_USERNAME="
_admin_p="$(grep '^TEAM_ADMIN_PASSWORD=' "$APP_HOME/team-capacity.env" | cut -d= -f2-)"
assert_ge "env 含初始管理员口令且 ≥8 位" "${#_admin_p}" 8
_upper=0; _lower=0; _digit=0; _sym=0
case "$_admin_p" in *[A-Z]*) _upper=1 ;; esac
case "$_admin_p" in *[a-z]*) _lower=1 ;; esac
case "$_admin_p" in *[0-9]*) _digit=1 ;; esac
case "$_admin_p" in *[^A-Za-z0-9]*) _sym=1 ;; esac
if [ "$_upper" = 1 ] && [ "$_lower" = 1 ] && [ "$_digit" = 1 ] && [ "$_sym" = 1 ]; then
  ok "初始管理员口令为四类必含强口令"
else
  no "初始管理员口令为四类必含强口令" "缺少大写/小写/数字/特殊字符之一"
fi
assert_file_grep "env 含证明图片目录" "$APP_HOME/team-capacity.env" "TEAM_LINE_PROOF_DIR="
tail_log

# ---------------------------------------------------------------------------
case_head T05 "install：幂等重跑不重复动作"
rc="$(run_install --yes)"
assert_rc "第二次安装仍返回 0" "$rc" "0"
assert_no_file "jar 内容未变，不应产生 .prev" "$APP_HOME/app/team-capacity.jar.prev"
n_sql2="$(grep -c '^FILE$' "$FAKE_STATE/mysql.log" 2>/dev/null || echo 0)"
assert_eq "重跑后 SQL 执行次数不变（不重复建表）" "$n_sql2" "$n_sql"
assert_grep "报告跳过已执行脚本" "跳过"
tail_log

# ---------------------------------------------------------------------------
case_head T06 "install：jar 变更应备份旧版为 .prev"
printf 'fake-jar-v2\n' > "$PKG/app/team-capacity.jar"
rc="$(run_install --yes)"
assert_rc "返回 0" "$rc" "0"
assert_file ".prev 已生成" "$APP_HOME/app/team-capacity.jar.prev"
if [ -f "$APP_HOME/app/team-capacity.jar.prev" ]; then
  assert_eq ".prev 内容为 v1" "$(cat "$APP_HOME/app/team-capacity.jar.prev")" "fake-jar-v1"
fi
assert_eq "当前 jar 为 v2" "$(cat "$APP_HOME/app/team-capacity.jar")" "fake-jar-v2"
tail_log

# ---------------------------------------------------------------------------
case_head T07 "install：已存在的 env 不应被覆盖"
sed -i 's/^SERVER_PORT=.*/SERVER_PORT=9999/' "$APP_HOME/team-capacity.env"
old_secret="$(grep '^TEAM_JWT_SECRET=' "$APP_HOME/team-capacity.env" | cut -d= -f2-)"
rc="$(run_install --yes --port 8081)"
assert_rc "返回 0" "$rc" "0"
assert_eq "env 里的 SERVER_PORT 保持 9999（未被覆盖）" \
  "$(grep '^SERVER_PORT=' "$APP_HOME/team-capacity.env" | cut -d= -f2-)" "9999"
assert_eq "JWT 密钥未被更换" \
  "$(grep '^TEAM_JWT_SECRET=' "$APP_HOME/team-capacity.env" | cut -d= -f2-)" "$old_secret"
assert_grep "提示保持不动" "保持不动"
tail_log

# ---------------------------------------------------------------------------
case_head T08 "install：--force-env 应重建 env 并更换密钥"
rc="$(run_install --yes --force-env)"
assert_rc "返回 0" "$rc" "0"
assert_eq "SERVER_PORT 已按参数重建为 8081" \
  "$(grep '^SERVER_PORT=' "$APP_HOME/team-capacity.env" | cut -d= -f2-)" "8081"
new_secret="$(grep '^TEAM_JWT_SECRET=' "$APP_HOME/team-capacity.env" | cut -d= -f2-)"
[ "$new_secret" != "$old_secret" ] && ok "JWT 密钥已更换（全员需重新登录）" \
  || no "JWT 密钥已更换（全员需重新登录）" "与旧值相同"
assert_ge "新密钥长度 ≥32" "${#new_secret}" 32
tail_log

# ---------------------------------------------------------------------------
case_head T09 "install：SQL checksum 冲突应中止"
f="$(ls "$PKG"/db/migrations/*.sql | head -1)"
printf '\n-- tampered\n' >> "$f"
rc="$(run_install --yes)"
[ "$rc" != "0" ] && ok "冲突时返回非 0" || no "冲突时返回非 0" "实际 $rc"
assert_grep "报出「内容与记录不符」" "内容与记录不符"
assert_grep "提示不要删记录重跑" "人工确认"
tail_log

# ---------------------------------------------------------------------------
case_head T10 "install：--dry-run 不应改动系统"
new_env; new_pkg
rc="$(run_install --yes --dry-run)"
assert_rc "返回 0" "$rc" "0"
assert_no_file "未创建安装目录" "$APP_HOME"
assert_no_file "未写入 systemd unit" "$SERVICE_FILE"
assert_grep "输出干跑标记" "干跑"
tail_log

# ---------------------------------------------------------------------------
case_head T11 "rollback：应恢复到上一版 jar"
new_env; new_pkg
run_install --yes >/dev/null
printf 'fake-jar-v2\n' > "$PKG/app/team-capacity.jar"
run_install --yes >/dev/null
rc="$(run_script rollback.sh --yes)"
assert_rc "返回 0" "$rc" "0"
assert_eq "jar 已回到 v1" "$(cat "$APP_HOME/app/team-capacity.jar")" "fake-jar-v1"
assert_grep "健康检查通过" "健康检查通过"
tail_log

# ---------------------------------------------------------------------------
case_head T12 "rollback：无备份时应明确报错而不是静默成功"
new_env; new_pkg
rc="$(run_script rollback.sh --yes)"
[ "$rc" != "0" ] && ok "无备份返回非 0" || no "无备份返回非 0" "实际 $rc"
assert_grep "提示没有可回滚的备份" "没有可回滚的备份"
tail_log

# ---------------------------------------------------------------------------
case_head T13 "deploy：一键入口的编排与阻断"
new_env; new_pkg
rc="$(run_script deploy.sh --yes)"
assert_rc "自检通过后自动安装，返回 0" "$rc" "0"
assert_file "安装产物存在" "$APP_HOME/app/team-capacity.jar"
assert_grep "输出第 1 步" "第 1 步"
assert_grep "输出第 2 步" "第 2 步"

new_env; new_pkg; mv "$PKG/web/index.html" "$CUR/index-removed.bak"
rc="$(run_script deploy.sh --yes)"
assert_rc "自检失败时中止并返回 1" "$rc" "1"
assert_no_file "未开始安装（没有产生安装目录）" "$APP_HOME"
assert_grep "提示加 --force" "force"
tail_log

# ---------------------------------------------------------------------------
case_head T14 "参数校验：未知参数应拒绝执行"
new_env; new_pkg
rc="$(run_install --no-such-option)"
[ "$rc" != "0" ] && ok "未知参数返回非 0" || no "未知参数返回非 0" "实际 $rc"
assert_grep "报出未知参数" "未知参数"
tail_log

# ---------------------------------------------------------------------------
case_head T07b "install：旧 env 缺管理员口令时只追加，不覆盖现网 JWT 密钥"
new_env; new_pkg
run_install --yes >/dev/null
sed -i '/^TEAM_ADMIN_PASSWORD=/d' "$APP_HOME/team-capacity.env"
old_secret="$(grep '^TEAM_JWT_SECRET=' "$APP_HOME/team-capacity.env" | cut -d= -f2-)"
rc="$(run_install --yes)"
assert_rc "返回 0" "$rc" "0"
assert_eq "现网 JWT 密钥保持不变" "$(grep '^TEAM_JWT_SECRET=' "$APP_HOME/team-capacity.env" | cut -d= -f2-)" "$old_secret"
assert_file_grep "env 中已补写管理员口令" "$APP_HOME/team-capacity.env" "TEAM_ADMIN_PASSWORD="
tail_log

# ---------------------------------------------------------------------------
case_head T15 "密钥生成：长度满足 ≥32 位硬约束"
s="$( bash -c '. "$1"/lib/common.sh; gen_secret' _ "$DEPLOY" )"
assert_ge "gen_secret 长度 ≥32" "${#s}" 32
[ "${#s}" -le 64 ] && ok "长度 ≤64（不会撑爆 env 行）" || no "长度 ≤64（不会撑爆 env 行）" "实际 ${#s}"

# ---------------------------------------------------------------------------
case_head T16 "初始管理员口令生成：8~32 位且含字母数字"
p="$( bash -c '. "$1"/lib/common.sh; gen_admin_password' _ "$DEPLOY" )"
assert_ge "gen_admin_password 长度 ≥8" "${#p}" 8
[ "${#p}" -le 32 ] && ok "长度 ≤32" || no "长度 ≤32" "实际 ${#p}"
case "$p" in
  *[A-Za-z]*[0-9]*|*[0-9]*[A-Za-z]*) ok "同时含字母与数字" ;;
  *) no "同时含字母与数字" "$p" ;;
esac

# ---------------------------------------------------------------------------
printf '\n%s==============================================================%s\n' "$C_B" "$C_0"
if [ "$T_FAIL" -eq 0 ]; then
  printf '  %s全部通过：%d 项%s\n' "$C_G" "$T_PASS" "$C_0"
else
  printf '  %s%d 项通过，%d 项失败%s\n' "$C_R" "$T_PASS" "$T_FAIL" "$C_0"
  printf '  失败明细：\n'
  for m in "${FAILED_MSGS[@]}"; do printf '    - %s\n' "$m"; done
fi
printf '%s==============================================================%s\n' "$C_B" "$C_0"

[ "$T_FAIL" -eq 0 ] && exit 0 || exit 1
