#!/usr/bin/env bash
# =============================================================================
# 一键部署（唯一入口）：环境自检 → 安装，一条命令完成
#
# 用法：
#   sudo ./deploy.sh                        # 推荐：自检通过后自动安装
#   sudo ./deploy.sh --dry-run              # 干跑：自检 + 打印安装计划，不改系统
#   sudo ./deploy.sh --yes                  # 全程无人值守（堡垒机/批量）
#   sudo ./deploy.sh --db-pass 'xxx'        # 其余参数全部透传给 preflight/install
#   sudo ./deploy.sh --force                # 自检有阻断项也继续装（不建议）
#   sudo ./deploy.sh --allow-nohup           # 无 systemd 环境（仅演示）
#
# 说明：
#   - 本脚本只做编排，真正干活的是 preflight.sh 与 install.sh，二者仍可单独执行
#   - 自检发现阻断项时默认中止：多数阻断项会让安装中途失败，留个半装状态比不装更难收拾
#   - 除 --force / --allow-nohup 外的参数原样透传（--db-* / --port / --skip-* / --jwt-secret 等）
# =============================================================================
# 刻意不开 set -e / set -u：需要拿到子脚本的返回码分别处理，
# 且空数组在 bash 4.2（CentOS 7）+ set -u 下展开会报 unbound variable。
set -o pipefail

PKG_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib/common.sh
. "$PKG_ROOT/lib/common.sh"

FORCE=0
ARGS=()

for arg in "$@"; do
  case "$arg" in
    --force) FORCE=1 ;;
    -h|--help) sed -n '3,18p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) ARGS+=("$arg") ;;
  esac
done

printf '%s\n' "================================================================"
printf '  %s  一键部署  v%s\n' "$APP_NAME" "$(pkg_version)"
printf '  包目录：%s\n' "$PKG_ROOT"
printf '%s\n' "================================================================"

# ---- 第 1 步：自检 ----------------------------------------------------------
step "第 1 步：环境自检（只读，不改系统）"
bash "$PKG_ROOT/preflight.sh" ${ARGS[@]+"${ARGS[@]}"}
PRE_RC=$?

if [ "$PRE_RC" -ne 0 ]; then
  if [ "$FORCE" = "1" ]; then
    warn "自检未通过，但指定了 --force，继续安装"
    warn "若中途失败：按「部署说明书 §8 排障」定位，修完重跑本脚本即可（幂等）"
  else
    err "自检未通过，已中止。按上面的阻断清单与修复命令处理后重跑本脚本"
    err "确认风险可忽略时再加 --force（不建议）"
    exit 1
  fi
else
  ok "自检通过"
fi

# ---- 第 2 步：安装 ----------------------------------------------------------
step "第 2 步：安装"
bash "$PKG_ROOT/install.sh" ${ARGS[@]+"${ARGS[@]}"}
RC=$?

if [ "$RC" -ne 0 ]; then
  err "安装未完成（退出码 $RC）"
  err "排查：部署说明书 §4.3（九步各自失败看哪里）、§8（按现象查）"
  err "若已回退到上一版，修完直接重跑本脚本；已成功的步骤会跳过，不会重复建表"
  exit "$RC"
fi

printf '\n%s一键部署完成。%s\n' "$C_GRN" "$C_OFF"
printf '下一步（建议立刻做）：%ssudo ./preflight.sh --verify --db-pass "***"%s\n' "$C_DIM" "$C_OFF"
printf '它会把「服务/接口/前端/库表/密钥」五项一次验完；全部通过即交付。\n\n'
