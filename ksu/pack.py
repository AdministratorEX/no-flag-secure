#!/usr/bin/env python3
"""把模块目录打成 KernelSU / Magisk 可用的 zip，并校验包结构。

关键点（踩过的坑）：
  * 条目必须写成 `module.prop`，不能是 `./module.prop`
    —— KernelSU 安装器执行 `unzip -o "$ZIPFILE" 'module.prop'`，
    带 `./` 前缀会报 "specified file not found in archive"。
  * 不能在包内多套一层目录
    —— 刷入包里如果只有 `NoFlagSecure/module.prop`，同样报这个错。
  * 不能用「选文件夹 → 右键压缩」这类工具
    —— Windows 资源管理器/部分压缩软件会加外层目录。

用法：
    python3 pack.py <stage_dir> <out.zip>
退出码 0 表示结构校验通过。
"""

import os
import sys
import zipfile

# 根目录必须具备的条目
REQUIRED = ["module.prop", "customize.sh"]
# 我们的模块额外要求（缺了不致命，但提示）
EXPECTED_EXTRA = ["service.sh", "uninstall.sh", "NoFlagSecure.apk"]


def fail(msg: str) -> "None":
    print("!! " + msg, file=sys.stderr)
    sys.exit(1)


def main() -> int:
    if len(sys.argv) != 3:
        fail("用法: pack.py <stage_dir> <out.zip>")

    stage, out = sys.argv[1], sys.argv[2]
    if not os.path.isdir(stage):
        fail("目录不存在: " + stage)

    entries = []
    for root, _dirs, files in os.walk(stage):
        for name in files:
            full = os.path.join(root, name)
            arc = os.path.relpath(full, stage).replace(os.sep, "/")
            entries.append((full, arc))

    if not entries:
        fail("目录是空的: " + stage)

    os.makedirs(os.path.dirname(os.path.abspath(out)) or ".", exist_ok=True)
    if os.path.exists(out):
        os.remove(out)

    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for full, arc in sorted(entries, key=lambda x: x[1]):
            z.write(full, arc)

    # ---- 校验：重新打开，模拟 KernelSU 的 unzip 行为 ----
    with zipfile.ZipFile(out) as z:
        names = z.namelist()
        bad_prefix = [n for n in names if n.startswith("./") or n.startswith("/")]
        if bad_prefix:
            fail("包内条目带 ./ 前缀，KernelSU 会报 file not found: " + str(bad_prefix[:3]))

        for req in REQUIRED:
            if req not in names:
                fail("根目录缺少 %s（当前根条目：%s）" % (req, [n for n in names if "/" not in n]))

        # 检查是否被套了一层目录
        tops = {n.split("/", 1)[0] for n in names if "/" in n}
        if tops and not any(n in names for n in REQUIRED):
            fail("包内疑似多套了一层目录: %s" % sorted(tops)[:3])

        missing_extra = [e for e in EXPECTED_EXTRA if e not in names]
        print(">> 包结构校验通过：%d 个条目" % len(names))
        for n in names:
            print("   - " + n)
        if missing_extra:
            print("   ! 提示：缺少 %s（自用可忽略）" % missing_extra)
        print(">> 产物：" + out)
    return 0


if __name__ == "__main__":
    sys.exit(main())
