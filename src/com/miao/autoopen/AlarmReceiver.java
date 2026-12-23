package com.miao.autoopen;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String pkg = intent.getStringExtra("pkg");
        if (pkg == null) return; // 旧版本遗留的闹钟，忽略
        android.util.Log.i("AutoOpen", "alarm fired, pkg=" + pkg);

        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "miao:alarm");
        wl.acquire(30000L);

        final PendingResult pr = goAsync();
        final Context ctx = context.getApplicationContext();
        final String fPkg = pkg;

        Trigger.fire(ctx, fPkg);
        // 稍后释放（Trigger 内部延迟 600ms 后启动界面）
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (wl.isHeld()) wl.release();
                pr.finish();
            }
        }, 1500);
    }
}