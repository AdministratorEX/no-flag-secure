#!/system/bin/sh
# 模块被删除时尽力卸载包（失败可忽略）

PKG=io.github.noflagsecure

[ -x /system/bin/pm ] || exit 0

pm uninstall "$PKG" >/dev/null 2>&1
log -t NoFlagSecure "uninstall: removed $PKG (best effort)"
