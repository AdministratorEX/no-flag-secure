package io.github.noflagsecure;

import android.view.SurfaceView;
import android.view.Window;
import android.view.WindowManager;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 解除应用截屏限制（FLAG_SECURE）。
 *
 * 原理：
 *  1) 应用进程侧：把 Window / WindowManager.LayoutParams 上的 FLAG_SECURE(0x2000) 清掉，
 *     这样 WMS 收到的窗口属性里就不带 secure 标记；
 *  2) system_server 侧：把 SurfaceControl.Builder#setSecure / Transaction#setSecure 强制为 false，
 *     并在 WindowState 创建/更新属性时再清一次 flags —— 这是最后一道保险，
 *     对直接改 LayoutParams、或走 SurfaceView#setSecure 的应用也有效。
 *
 * 两条路径都不 hook 任何“检测逻辑”，只是让窗口不再被标记为安全窗口，
 * 因此截图、录屏、投屏都能正常拿到画面。
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "NoFlagSecure";
    /** WindowManager.LayoutParams.FLAG_SECURE */
    private static final int FLAG_SECURE = 0x00002000;

    private static boolean sFrameworkHooked = false;
    private static boolean sAppHooked = false;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            if ("android".equals(lpparam.packageName)) {
                if (!sFrameworkHooked) {
                    sFrameworkHooked = true;
                    hookFramework(lpparam);
                }
            }
            if (!sAppHooked) {
                sAppHooked = true;
                hookApp(lpparam);
            }
        } catch (Throwable t) {
            log("handleLoadPackage(" + lpparam.packageName + ") failed", t);
        }
    }

    // ======================================================================
    // system_server（作用域选择“系统框架”时生效）
    // ======================================================================

    private void hookFramework(XC_LoadPackage.LoadPackageParam lp) {
        ClassLoader cl = lp.classLoader;

        // 1) 所有 SurfaceControl 的安全标记一律置 false
        XC_MethodHook clearBooleans = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (int i = 0; i < param.args.length; i++) {
                    if (param.args[i] instanceof Boolean) {
                        param.args[i] = Boolean.FALSE;
                    }
                }
            }
        };
        hookAllMethods(findClass("android.view.SurfaceControl$Builder", cl), "setSecure", clearBooleans);
        hookAllMethods(findClass("android.view.SurfaceControl$Transaction", cl), "setSecure", clearBooleans);

        // 2) 窗口属性落地前的最后一道清理
        Class<?> windowState = findClass("com.android.server.wm.WindowState", cl);
        if (windowState != null) {
            try {
                XposedBridge.hookAllConstructors(windowState, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            stripLayoutParams(XposedHelpers.getObjectField(param.thisObject, "mAttrs"));
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable t) {
                log("hook WindowState ctor failed", t);
            }
            hookAllMethods(windowState, "setWindowAttributes", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    stripArgs(param.args);
                }
            });
            hookAllMethods(windowState, "setAttrs", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    stripArgs(param.args);
                }
            });
        }

        Class<?> wms = findClass("com.android.server.wm.WindowManagerService", cl);
        if (wms != null) {
            XC_MethodHook stripBefore = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    stripArgs(param.args);
                }
            };
            hookAllMethods(wms, "addWindow", stripBefore);
            hookAllMethods(wms, "relayoutWindow", stripBefore);
        }

        XposedBridge.log(TAG + ": framework hooks installed");
    }

    // ======================================================================
    // 应用进程
    // ======================================================================

    private void hookApp(XC_LoadPackage.LoadPackageParam lp) {
        // Window.setFlags(int flags, int mask)
        try {
            XposedHelpers.findAndHookMethod(Window.class, "setFlags", int.class, int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            int flags = (Integer) param.args[0];
                            if ((flags & FLAG_SECURE) != 0) {
                                param.args[0] = flags & ~FLAG_SECURE;
                            }
                        }
                    });
        } catch (Throwable t) {
            log("hook Window#setFlags failed", t);
        }

        // Window.addFlags(int flags)
        try {
            XposedHelpers.findAndHookMethod(Window.class, "addFlags", int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            int flags = (Integer) param.args[0];
                            if ((flags & FLAG_SECURE) != 0) {
                                param.args[0] = flags & ~FLAG_SECURE;
                            }
                        }
                    });
        } catch (Throwable t) {
            log("hook Window#addFlags failed", t);
        }

        // Window.getAttributes() —— 覆盖 “直接改 LayoutParams.flags” 的写法
        try {
            XposedHelpers.findAndHookMethod(Window.class, "getAttributes",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            stripLayoutParams(param.getResult());
                        }
                    });
        } catch (Throwable t) {
            log("hook Window#getAttributes failed", t);
        }

        // WindowManagerGlobal.addView / updateViewLayout —— 覆盖 “加窗口前就设好 flags” 的写法
        Class<?> wmg = findClass("android.view.WindowManagerGlobal", lp.classLoader);
        if (wmg != null) {
            XC_MethodHook stripSecondArg = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length > 1) {
                        stripLayoutParams(param.args[1]);
                    }
                }
            };
            hookAllMethods(wmg, "addView", stripSecondArg);
            hookAllMethods(wmg, "updateViewLayout", stripSecondArg);
        }

        // ViewRootImpl.setView(View, LayoutParams, View)
        Class<?> viewRootImpl = findClass("android.view.ViewRootImpl", lp.classLoader);
        if (viewRootImpl != null) {
            hookAllMethods(viewRootImpl, "setView", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    stripArgs(param.args);
                }
            });
        }

        // SurfaceView.setSecure(boolean)
        try {
            XposedHelpers.findAndHookMethod(SurfaceView.class, "setSecure", boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            param.args[0] = Boolean.FALSE;
                        }
                    });
        } catch (Throwable t) {
            log("hook SurfaceView#setSecure failed", t);
        }
    }

    // ======================================================================
    // 工具方法
    // ======================================================================

    private static void stripLayoutParams(Object o) {
        if (o instanceof WindowManager.LayoutParams) {
            WindowManager.LayoutParams lp = (WindowManager.LayoutParams) o;
            if ((lp.flags & FLAG_SECURE) != 0) {
                lp.flags &= ~FLAG_SECURE;
            }
        }
    }

    private static void stripArgs(Object[] args) {
        if (args == null) {
            return;
        }
        for (Object arg : args) {
            stripLayoutParams(arg);
        }
    }

    private static Class<?> findClass(String name, ClassLoader cl) {
        try {
            return Class.forName(name, false, cl != null ? cl : ClassLoader.getSystemClassLoader());
        } catch (Throwable t) {
            return null;
        }
    }

    private static void hookAllMethods(Class<?> cls, String method, XC_MethodHook hook) {
        if (cls == null) {
            return;
        }
        try {
            XposedBridge.hookAllMethods(cls, method, hook);
        } catch (Throwable t) {
            log("hookAllMethods " + cls.getName() + "#" + method + " failed", t);
        }
    }

    private static void log(String msg, Throwable t) {
        XposedBridge.log(TAG + ": " + msg + ": " + t);
    }
}
