#!/usr/bin/env bash
# =============================================================================
# 回滚到上一版本（后端 jar + 前端静态文件）
#
# 用法：
#   sudo ./rollback.sh              # 交互确认后回滚
#   sudo ./rollback.sh --yes        # 无人值守
#   sudo ./rollback.sh --dry-run    # 只看会做什么
#
# 回滚范围：
#   ✔ 后端 jar      ← app/team-capacity.jar.prev
#   ✔ 前端静态文件  ← backup/web-prev.tar.gz
#   ✔ 服务重启 + 健康检查
#   ✘ 数据库        ← 不做。SQL 回滚是「删数据」，必须人工按 db/migrations 的 down 注释段决策
#
# 注意：本脚本不会清理 team_schema_history。旧版本对应更少的迁移脚本时，多出来的记录
#      不影响启动（旧代码不认那些表），但人工回退表结构时要同步删记录。
# =============================================================================
set -euo pipefail

PKG_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib/common.sh
. "$PKG_ROOT/lib/common.sh"

DRY_RUN=0; ASSUME_YES=0; NO_START=0
while [ $# -gt 0 ]; do
  case "$1" in
    --yes|-y)   ASSUME_YES=1; shift ;;
    --dry-run)  DRY_RUN=1; shift ;;
    --no-start) NO_START=1; shift ;;
    -h|--help)  sed -n '3,18p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) die "未知参数：$1" ;;
  esac
done
export DRY_RUN ASSUME_YES
need_root

# 回滚时的端口/库以现场 env 为准（与 install.sh 同一套口径）
EFFECTIVE_PORT="$APP_PORT"
if [ -f "$APP_ENV_FILE" ]; then
  _p="$(env_get SERVER_PORT)"; [ -n "$_p" ] && EFFECTIVE_PORT="$_p"
  _u="$(env_get DB_URL)"
  if [ -n "$_u" ]; then
    _parsed="$(parse_db_url "$_u")"
    if [ -n "$_parsed" ]; then set -- $_parsed; DB_HOST="$1"; DB_PORT="$2"; DB_NAME="$3"; fi
  fi
  _pass="$(env_get SPRING_DATASOURCE_PASSWORD)"; [ -n "$_pass" ] && DB_PASS="$_pass"
fi

HAS_JAR=0; HAS_WEB=0
[ -f "$APP_JAR_PREV" ] && HAS_JAR=1
[ -f "$APP_BACKUP_DIR/web-prev.tar.gz" ] && HAS_WEB=1

printf '%s\n' "================================================================"
printf '  回滚 %s\n' "$APP_NAME"
printf '  后端备份：%s\n' "$([ "$HAS_JAR" = 1 ] && ls -l --time-style='+%F %T' "$APP_JAR_PREV" 2>/dev/null | awk '{print $6" "$7"  "$5" 字节"}' || echo '不存在')"
printf '  前端备份：%s\n' "$([ "$HAS_WEB" = 1 ] && ls -l --time-style='+%F %T' "$APP_BACKUP_DIR/web-prev.tar.gz" 2>/dev/null | awk '{print $6" "$7"  "$5" 字节"}' || echo '不存在')"
printf '%s\n' "================================================================"

if [ "$HAS_JAR" = "0" ] && [ "$HAS_WEB" = "0" ]; then
  die "没有可回滚的备份。若是首次安装，回滚 = 卸载；请人工处理"
fi

if [ "$DRY_RUN" = "0" ] && [ "$ASSUME_YES" = "0" ]; then
  confirm "确认回滚到上一版本？当前版本会被覆盖（不删除数据库）" || { info "已取消"; exit 0; }
fi

# ---- 停服 -------------------------------------------------------------------
if [ "$DRY_RUN" = "0" ]; then
  if have_systemd; then
    systemctl stop "$APP_NAME" 2>/dev/null || true
    info "服务已停止"
  elif [ -f "$APP_PID_FILE" ] && kill -0 "$(cat "$APP_PID_FILE")" 2>/dev/null; then
    kill "$(cat "$APP_PID_FILE")" 2>/dev/null || true
    sleep 2
    info "已停止 nohup 进程"
  fi
fi

# ---- 后端 -------------------------------------------------------------------
if [ "$HAS_JAR" = "1" ]; then
  if [ "$DRY_RUN" = "1" ]; then
    info "[干跑] 将用 $APP_JAR_PREV 覆盖 $APP_JAR"
  else
    # 当前版本留一份，避免「回滚后又想回滚回来」
    [ -f "$APP_JAR" ] && cp -p "$APP_JAR" "$APP_JAR.rollback-from" 2>/dev/null || true
    install -o "$APP_USER" -g "$APP_USER" -m 644 "$APP_JAR_PREV" "$APP_JAR.tmp" || die "回滚 jar 失败"
    mv -f "$APP_JAR.tmp" "$APP_JAR" || die "回滚 jar 失败"
    ok "后端已回滚（当前 $APP_JAR.rollback-from 保留为回滚前版本）"
  fi
else
  warn "无后端备份，jar 保持不变"
fi

# ---- 前端（解包到临时目录再原子切换，避免清空期间的空白窗口）---------------
if [ "$HAS_WEB" = "1" ]; then
  if [ "$DRY_RUN" = "1" ]; then
    info "[干跑] 将解包 $APP_BACKUP_DIR/web-prev.tar.gz → $APP_WEB_DIR"
  else
    NEW_WEB="$APP_HOME/.web.rb.$$"; OLD_WEB="$APP_HOME/.web.old.$$"
    mkdir -p "$NEW_WEB"
    tar -xzf "$APP_BACKUP_DIR/web-prev.tar.gz" -C "$NEW_WEB" || { find "$NEW_WEB" -mindepth 1 -delete 2>/dev/null; die "解包前端备份失败"; }
    chown -R root:root "$NEW_WEB"; chmod -R a+rX "$NEW_WEB"
    tar -czf "$APP_BACKUP_DIR/web-rollback-from.tar.gz" -C "$APP_WEB_DIR" . 2>/dev/null || true
    if [ -d "$APP_WEB_DIR" ]; then mv "$APP_WEB_DIR" "$OLD_WEB" || die "切换前端目录失败"; fi
    if ! mv "$NEW_WEB" "$APP_WEB_DIR"; then
      [ -d "$OLD_WEB" ] && mv "$OLD_WEB" "$APP_WEB_DIR" 2>/dev/null
      die "切换前端目录失败，已还原"
    fi
    [ -d "$OLD_WEB" ] && { find "$OLD_WEB" -mindepth 1 -delete 2>/dev/null; rmdir "$OLD_WEB" 2>/dev/null; }
    ok "前端已回滚"
  fi
else
  warn "无前端备份，静态文件保持不变"
fi

# ---- 启动与验证 -------------------------------------------------------------
if [ "$NO_START" = "1" ] || [ "$DRY_RUN" = "1" ]; then
  info "跳过启动"
  exit 0
fi

if have_systemd; then
  systemctl start "$APP_NAME" || die "启动失败：journalctl -u $APP_NAME -n 60"
else
  if [ -f "$APP_ENV_FILE" ]; then set -a; . "$APP_ENV_FILE"; set +a; fi
  su -s /bin/bash "$APP_USER" -c "cd $APP_HOME && nohup java $JVM_OPTS -jar $APP_JAR >> $APP_LOG_DIR/app.out 2>&1 & echo \$! > $APP_PID_FILE"
fi

info "等待服务就绪（最多 90 秒）…"
if wait_healthy 90; then
  ok "回滚完成，健康检查通过"
else
  err "回滚后健康检查未通过：${HEALTH_LAST_BODY:0:200}"
  err "常见原因：旧代码与当前库结构不匹配（新版加过字段/列），日志里多为 Unknown column"
  hint "journalctl -u $APP_NAME -n 60 --no-pager"
  hint "需要回退表结构：按 db/migrations 各脚本末尾的 down 注释段人工执行"
  exit 1
fi

printf '\n%s回滚已完成。数据库未回滚——如需回退表结构，按 db/migrations 各脚本的 down 注释段人工执行。%s\n' "$C_YEL" "$C_OFF"
