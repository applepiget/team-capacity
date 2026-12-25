#!/usr/bin/env bash
# =============================================================================
# 在**开发机**上生成发布包（目标机只需拿到这个包，无需源码、无需构建工具链）
#
# 用法：
#   ./deploy/release.sh                 # 产出 dist-release/team-capacity-<版本>/
#   ./deploy/release.sh --tar           # 额外打成 .tar.gz + .sha256（推荐，便于校验与传输）
#   ./deploy/release.sh --version 1.0.1 # 指定版本号（默认取 pom 版本 + 日期）
#
# 前置：先各跑一次构建（发布前必须测试全绿，禁止 -DskipTests）
#   cd backend && mvn clean package
#   cd frontend/team-capacity && npm ci && npm run build
#
# 打包后会自检：逐个校验 SHA256SUMS、bash -n 全部脚本、检查关键文件齐全，
# 任一项不过即非 0 退出（避免「包做出来了但里面是旧的/坏的」）。
# =============================================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_NAME="team-capacity"
DO_TAR=0
VERSION=""

while [ $# -gt 0 ]; do
  case "$1" in
    --tar)     DO_TAR=1; shift ;;
    --version) VERSION="${2:?}"; shift 2 ;;
    -h|--help) sed -n '3,20p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 1 ;;
  esac
done

c_grn=$'\033[32m'; c_red=$'\033[31m'; c_yel=$'\033[33m'; c_off=$'\033[0m'
info() { printf '%s\n' "$*"; }
ok()   { printf '%s[成功]%s %s\n' "$c_grn" "$c_off" "$*"; }
warn() { printf '%s[注意]%s %s\n' "$c_yel" "$c_off" "$*" >&2; }
die()  { printf '%s[错误]%s %s\n' "$c_red" "$c_off" "$*" >&2; exit 1; }

# ---- 前置产物检查 -----------------------------------------------------------
JAR="$ROOT/backend/target/$APP_NAME.jar"
DIST="$ROOT/frontend/team-capacity/dist"
[ -f "$JAR" ] || die "缺少 $JAR。先执行：cd backend && mvn clean package"
[ -f "$DIST/index.html" ] || die "缺少 $DIST/index.html。先执行：cd frontend/team-capacity && npm ci && npm run build"

# 产物比源码旧 → 提醒（不阻断，允许「源码微调但只重打包脚本」的场景）
if [ -n "$(find "$ROOT/backend/src" -newer "$JAR" -type f 2>/dev/null | head -1)" ]; then
  warn "backend/src 有文件比 jar 新：jar 可能是旧的，建议重新 mvn clean package"
fi
if [ -n "$(find "$ROOT/frontend/team-capacity/src" -newer "$DIST/index.html" -type f 2>/dev/null | head -1)" ]; then
  warn "frontend/src 有文件比 dist/index.html 新：前端产物可能是旧的，建议重新 npm run build"
fi

if [ -z "$VERSION" ]; then
  # 不能直接 grep 第一个 <version> —— 那是 <parent> 里 spring-boot-starter-parent 的 2.7.18。
  # 项目自身版本在 </parent> 之后的第一个 <version>。
  POM_VER="$(awk '
    /<\/parent>/ { after = 1; next }
    after && /<version>/ {
      sub(/.*<version>/, ""); sub(/<\/version>.*/, ""); print; exit
    }
  ' "$ROOT/backend/pom.xml")"
  [ -n "$POM_VER" ] || die "无法从 pom.xml 解析项目版本，请用 --version 显式指定"
  VERSION="${POM_VER}-$(date +%Y%m%d)"
fi

OUT="$ROOT/dist-release/${APP_NAME}-${VERSION}"
PKG="${APP_NAME}-${VERSION}"

info "================================================================"
info "  生成发布包  $PKG"
info "  后端：$(du -h "$JAR" | awk '{print $1}')   前端：$(du -sh "$DIST" 2>/dev/null | awk '{print $1}')"
info "================================================================"

rm -rf "$OUT"
mkdir -p "$OUT"/{app,web,db,conf,lib}

# ---- 后端 -------------------------------------------------------------------
cp "$JAR" "$OUT/app/$APP_NAME.jar"

# ---- 前端（只要产物，不要 node_modules / 源码）-----------------------------
cp -a "$DIST"/. "$OUT/web/"

# ---- 数据库脚本 -------------------------------------------------------------
cp -a "$ROOT"/database/migrations "$OUT/db/"
mkdir -p "$OUT/db/seeds"
# 种子数据默认不执行，但仍带上（内网试用环境可能需要），说明书里写明了边界
cp -a "$ROOT"/database/seeds/. "$OUT/db/seeds/" 2>/dev/null || true

# ---- 依赖清单（排障用：确认运行期依赖与源码声明一致）------------------------
DEPS="$ROOT/backend/target/runtime-deps.txt"
if [ ! -f "$DEPS" ] && command -v mvn >/dev/null 2>&1; then
  ( cd "$ROOT/backend" && mvn -o -q dependency:list -DincludeScope=runtime \
      -DoutputFile=target/runtime-deps.txt >/dev/null 2>&1 ) || true
fi
if [ -f "$DEPS" ]; then
  cp "$DEPS" "$OUT/runtime-deps.txt"
else
  warn "未生成 runtime-deps.txt（离线且本地仓库缺插件时会这样）。需要时在 backend 下执行："
  warn "  mvn dependency:list -DincludeScope=runtime -DoutputFile=target/runtime-deps.txt"
fi

# ---- 部署脚本与配置 ---------------------------------------------------------
cp "$ROOT/deploy/deploy.sh" "$ROOT/deploy/install.sh" "$ROOT/deploy/preflight.sh" "$ROOT/deploy/rollback.sh" "$OUT/"
cp "$ROOT/deploy/lib/common.sh" "$OUT/lib/"
cp "$ROOT"/deploy/conf/* "$OUT/conf/"
chmod +x "$OUT/deploy.sh" "$OUT/install.sh" "$OUT/preflight.sh" "$OUT/rollback.sh" 2>/dev/null || true

# ---- 说明书 ----------------------------------------------------------------
DOC_SRC="$ROOT/docs/deploy/内网迁移部署说明书.md"
[ -f "$DOC_SRC" ] && cp "$DOC_SRC" "$OUT/部署说明书.md" || die "缺少 docs/deploy/内网迁移部署说明书.md"
[ -f "$ROOT/deploy/README.md" ] && cp "$ROOT/deploy/README.md" "$OUT/脚本说明.md"

# ---- 版本与校验 -------------------------------------------------------------
echo "$VERSION" > "$OUT/VERSION"

{
  echo "$APP_NAME $VERSION"
  echo "build-time: $(date '+%F %T %Z')"
  echo "build-host: $(hostname 2>/dev/null || echo unknown)"
  echo "git-commit: $(cd "$ROOT" && git rev-parse --short HEAD 2>/dev/null || echo 'not-a-git-repo')"
  echo "jar-sha256: $(sha256sum "$JAR" 2>/dev/null | awk '{print $1}' || shasum -a 256 "$JAR" | awk '{print $1}')"
  echo "scripts: deploy.sh install.sh preflight.sh rollback.sh lib/common.sh"
} > "$OUT/BUILD-INFO.txt"

# 校验清单：覆盖包内**所有**文件（脚本与说明书一并在内），只排除清单自身。
# 早期版本只覆盖 app/web/db/conf/lib，导致「包里的脚本是旧版」无法被发现。
# 注意：这里逐文件计算并写入，不用 `xargs sha256sum` + `||` 回退——
# 回退分支在缺 shasum 时会写出**空哈希**，而 -c 又只报「格式不对」不报 failed，等于假通过。
hash_file() {
  if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1"
  elif command -v shasum >/dev/null 2>&1; then shasum -a 256 "$1"
  else return 1
  fi
}
hash_check_file() {   # 校验清单，全部通过返回 0
  if command -v sha256sum >/dev/null 2>&1; then sha256sum -c --quiet "$1"
  elif command -v shasum >/dev/null 2>&1; then shasum -a 256 -c "$1" >/dev/null
  else return 1
  fi
}

command -v sha256sum >/dev/null 2>&1 || command -v shasum >/dev/null 2>&1 \
  || die "系统没有 sha256sum / shasum，无法生成校验清单"

: > "$OUT/SHA256SUMS"
( cd "$OUT" && find . -type f ! -name SHA256SUMS | LC_ALL=C sort | while IFS= read -r f; do
    sum="$(hash_file "$f" | awk '{print $1}')"
    [ -n "$sum" ] || { echo "计算 sha256 失败：$f" >&2; exit 1; }
    printf '%s  %s\n' "$sum" "$f"
  done ) > "$OUT/SHA256SUMS" || die "生成 SHA256SUMS 失败"

# ---- 打包后自检（不过就失败，不允许出坏包）----------------------------------
SC_FAIL=0
err_msg=""
if ! ( cd "$OUT" && hash_check_file SHA256SUMS ); then
  err_msg="SHA256SUMS 校验未通过"; SC_FAIL=1
fi
EXPECT_N="$(find "$OUT" -type f ! -name SHA256SUMS | wc -l)"
GOT_N="$(wc -l < "$OUT/SHA256SUMS" | tr -d ' ')"
[ "$EXPECT_N" = "$GOT_N" ] || { err_msg="校验清单条目数不符（文件 $EXPECT_N / 清单 $GOT_N）"; SC_FAIL=1; }
for f in deploy.sh install.sh preflight.sh rollback.sh lib/common.sh; do
  bash -n "$OUT/$f" 2>/dev/null || { err_msg="脚本语法错误：$f"; SC_FAIL=1; }
done
for f in app/$APP_NAME.jar web/index.html db/migrations conf/$APP_NAME.service \
         conf/nginx-$APP_NAME.conf conf/$APP_NAME.env.example 部署说明书.md VERSION; do
  [ -e "$OUT/$f" ] || { err_msg="缺少文件：$f"; SC_FAIL=1; }
done
[ "$SC_FAIL" = "0" ] || die "发布包自检未通过：${err_msg}（包保留在 $OUT 供排查）"

FILE_N="$(find "$OUT" -type f | wc -l)"
ok "发布包已生成：$OUT"
info "  文件数：$FILE_N"
info "  体积  ：$(du -sh "$OUT" | awk '{print $1}')"
info "  校验  ：SHA256SUMS（$(wc -l < "$OUT/SHA256SUMS") 行，覆盖包内全部文件）"

# ---- 打包传输 ---------------------------------------------------------------
if [ "$DO_TAR" = "1" ]; then
  TARBALL="$ROOT/dist-release/${PKG}.tar.gz"
  rm -f "$TARBALL"
  ( cd "$ROOT/dist-release" && tar -czf "${PKG}.tar.gz" "$PKG" )
  SUM="$(sha256sum "$TARBALL" 2>/dev/null | awk '{print $1}' || shasum -a 256 "$TARBALL" | awk '{print $1}')"
  echo "$SUM  $(basename "$TARBALL")" > "$TARBALL.sha256"
  ok "已打包：$TARBALL（$(du -h "$TARBALL" | awk '{print $1}')）"
  info "  sha256：$SUM"
  info "  ↑ 把 .tar.gz 与 .sha256 两个文件一起传到目标机，落地后先校验再解包"
fi

printf '\n%s下一步：%s\n' "$c_grn" "$c_off"
printf '  1) 把 %s 整个目录（或 .tar.gz + .sha256）拷到目标机\n' "$PKG"
printf '  2) 目标机：sha256sum -c %s.tar.gz.sha256 && tar -xzf %s.tar.gz\n' "$PKG" "$PKG"
printf '  3) cd %s && sudo ./deploy.sh          # 一条命令：自检 → 安装 → 健康检查\n' "$PKG"
printf '  4) sudo ./preflight.sh --verify --db-pass "***"   # 装后验证\n'
printf '\n'
