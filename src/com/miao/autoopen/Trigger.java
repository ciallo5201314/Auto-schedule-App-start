package com.miao.autoopen;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

/**
 * 统一触发入口：锁屏走全屏通知；解锁走「悬浮窗豁免+直启」。
 * 广播接收器与保活服务内定时都调用这里。
 */
public class Trigger {

    public static void fire(final Context ctx, final String pkg) {
        KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
        if (km.isKeyguardLocked()) {
            Notifier.showFullScreen(ctx, pkg);
            return;
        }
        Overlay.show(ctx);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                Intent a = new Intent(ctx, AlarmActivity.class);
                a.putExtra("pkg", pkg);
                a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                try {
                    ctx.startActivity(a);
                    android.util.Log.i("AutoOpen", "startActivity OK (with overlay)");
                } catch (Exception e) {
                    android.util.Log.w("AutoOpen", "startActivity failed: " + e);
                    Notifier.showFullScreen(ctx, pkg);
                }
            }
        }, 600);
    }
}