#!/usr/bin/env bash
# 把 LSPosed 模块 APK 打包成 KernelSU / Magisk 可刷入的 zip
#
# 用法：
#   bash ksu/build.sh <path/to/NoFlagSecure.apk>
#   不传参数时默认使用 xposed/app/build/outputs/apk/release/ 下的 APK
#
# 产物：out/NoFlagSecure-ksu-v1.1.0.zip
# 注意：打包后会自动校验包结构（根目录必须是 module.prop，不能带 ./ 前缀），
#       校验不过直接失败，避免刷入时报 "specified file not found in archive"。

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="v1.1.0"
OUT_DIR="$ROOT/out"
STAGE="$ROOT/ksu/build/stage"

APK="${1:-}"
if [ -z "$APK" ]; then
    APK="$(ls -1 "$ROOT"/xposed/app/build/outputs/apk/release/*.apk 2>/dev/null | head -n1 || true)"
fi
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
    echo "!! 找不到 APK，请先构建 LSPosed 模块（gradle :app:assembleRelease）" >&2
    exit 1
fi

if ! command -v python3 >/dev/null 2>&1 && ! command -v python >/dev/null 2>&1; then
    echo "!! 需要 python3（用于打包并校验 zip 结构）" >&2
    exit 1
fi
PY=python3
command -v python3 >/dev/null 2>&1 || PY=python

echo ">> APK   : $APK"
echo ">> stage : $STAGE"

rm -rf "$STAGE"
mkdir -p "$STAGE" "$OUT_DIR"

# 模块脚本与描述文件
cp "$ROOT/ksu/module/module.prop"  "$STAGE/module.prop"
cp "$ROOT/ksu/module/customize.sh" "$STAGE/customize.sh"
cp "$ROOT/ksu/module/service.sh"   "$STAGE/service.sh"
cp "$ROOT/ksu/module/uninstall.sh" "$STAGE/uninstall.sh"

# 模块内置 APK：开机由 service.sh 用 root 执行 pm install 安装一次
cp "$APK" "$STAGE/NoFlagSecure.apk"

chmod 0755 "$STAGE/customize.sh" "$STAGE/service.sh" "$STAGE/uninstall.sh"
chmod 0644 "$STAGE/module.prop" "$STAGE/NoFlagSecure.apk"

ZIP="$OUT_DIR/NoFlagSecure-ksu-$VERSION.zip"
"$PY" "$ROOT/ksu/pack.py" "$STAGE" "$ZIP"

echo ">> 完成：$ZIP"
ls -lh "$ZIP" 2>/dev/null || true
