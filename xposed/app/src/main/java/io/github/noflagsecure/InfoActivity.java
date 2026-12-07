package io.github.noflagsecure;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 说明页。本身不做任何事，只是让模块在桌面/应用列表里有一个可点开的入口，
 * 方便确认“APK 已经装上了”，并给出启用步骤。
 */
public class InfoActivity extends Activity {

    private static final String HELP =
            "NoFlagSecure · 解除截屏限制\n\n"
                    + "状态：APK 已安装。\n"
                    + "生效还需要两步：\n\n"
                    + "1) 打开 LSPosed → 模块 → 启用「NoFlagSecure 解除截屏限制」\n"
                    + "2) 作用域勾选「系统框架」（android），需要单独控制时再勾选目标应用\n\n"
                    + "然后强制停止目标应用（或重启手机），再试截图。\n\n"
                    + "原理：清除窗口的 FLAG_SECURE(0x2000)，\n"
                    + "并在 SurfaceControl / WindowState 层把 secure 标记置 false。\n\n"
                    + "排查：LSPosed → 日志，搜索 NoFlagSecure。\n"
                    + "卸载：LSPosed 停用模块 → 卸载本应用 → KernelSU 删除 noflagsecure 模块。";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView text = new TextView(this);
        text.setText(HELP);
        text.setTextSize(15f);
        text.setTextIsSelectable(true);
        int pad = (int) (getResources().getDisplayMetrics().density * 20);
        text.setPadding(pad, pad, pad, pad);
        text.setGravity(Gravity.START);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        setContentView(scroll);
    }
}
