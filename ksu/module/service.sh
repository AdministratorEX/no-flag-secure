#!/system/bin/sh
# 开机后自动安装 / 更新 LSPosed 模块 APK（只需一次，用标记文件记录）
#
# 为什么不在 customize.sh 里装：安装阶段 PackageManager 还没起来。
# 为什么不用 /system/app 覆盖：普通 KernelSU 不自带 overlayfs，需要额外 metamodule，
# 用 pm install 兼容性更好。

MODDIR=${0%/*}
PKG=io.github.noflagsecure
MARK="$MODDIR/.installed"
APK="$MODDIR/NoFlagSecure.apk"

# 开机脚本环境很干净，显式补上 PATH，否则找不到 pm / getprop 之外的工具
PATH=/system/bin:/system/xbin:$PATH
export PATH

# 已装过且 APK 没更新，直接退出
if [ -f "$MARK" ] && [ -f "$APK" ]; then
    if [ "$MARK" -nt "$APK" ] 2>/dev/null; then
        log -t NoFlagSecure "already installed, skip"
        exit 0
    fi
fi

# 等系统启动完成
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ $i -lt 60 ]; do
    sleep 2
    i=$((i + 1))
done
sleep 3

if [ ! -f "$APK" ]; then
    log -t NoFlagSecure "apk missing: $APK"
    exit 0
fi

if pm install -r -g "$APK" >/dev/null 2>&1; then
    touch "$MARK"
    log -t NoFlagSecure "installed $PKG"
else
    # 部分 ROM 上 root 调用 pm 会失败，退回再试一次并记录，用户可手动安装
    if pm install -r -g "$APK" >/dev/null 2>&1; then
        touch "$MARK"
        log -t NoFlagSecure "installed $PKG (retry)"
    else
        log -t NoFlagSecure "pm install FAILED, please install $APK manually"
    fi
fi
