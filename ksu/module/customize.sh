#!/system/bin/sh
# KernelSU / Magisk 安装脚本
# 本模块不含 native 代码：只把 Xposed 模块 APK 放进模块目录，
# 开机后由 service.sh 用 root 安装（不依赖 overlayfs metamodule）。

ui_print "****************************************"
ui_print "  NoFlagSecure 解除截屏限制"
ui_print "  适用：一加 Ace 5 至尊版 / ColorOS 16"
ui_print "****************************************"

if [ ! -f "$MODPATH/NoFlagSecure.apk" ]; then
    ui_print "! 刷入包里缺少 NoFlagSecure.apk"
    abort "! 安装包不完整，请使用 CI 构建出的 zip"
fi

ui_print "- 模块文件已写入"
ui_print "- 重启后会自动安装 NoFlagSecure"
ui_print "- 然后在 LSPosed 里启用模块"
ui_print "- 作用域勾选「系统框架」即可全局解除截屏限制"

# 权限（不同管理器提供不同的工具函数，缺什么就跳过，不要中断安装）
if command -v set_perm_recursive >/dev/null 2>&1; then
    set_perm_recursive "$MODPATH" 0 0 0755 0644
fi
