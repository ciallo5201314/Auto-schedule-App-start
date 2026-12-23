package com.miao.autoopen;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * 触发瞬间挂一个 1x1 隐形悬浮窗：Android 14+ 要求后台启动 Activity 时应用必须有
 * 「可见的悬浮窗」（BAL allowlist 的 SAW 豁免需要 visible non-app window）。
 */
public class Overlay {
    private static View sView;

    public static boolean canShow(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    public static void show(Context c) {
        try {
            if (!canShow(c) || sView != null) return;
            WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            View v = new View(c);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    1, 1,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = 0;
            lp.y = 0;
            wm.addView(v, lp);
            sView = v;
            android.util.Log.i("AutoOpen", "overlay shown");
        } catch (Exception e) {
            android.util.Log.w("AutoOpen", "overlay fail: " + e);
        }
    }

    public static void hide() {
        try {
            if (sView != null) {
                WindowManager wm = (WindowManager) sView.getContext()
                        .getSystemService(Context.WINDOW_SERVICE);
                wm.removeView(sView);
                sView = null;
                android.util.Log.i("AutoOpen", "overlay hidden");
            }
        } catch (Exception e) {
            sView = null;
        }
    }
}