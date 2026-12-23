package com.miao.autoopen;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

public class GuardService extends Service {
    private static final String CH = "guard";
    private static final long CHECK_INTERVAL = 20000L; // 20 秒自检一次
    private static final long FIRE_WINDOW = 25000L;    // 到点后 25 秒窗口内补触发

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Long, Long> lastFired = new HashMap<>();

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            ensureFired();
            handler.postDelayed(this, CHECK_INTERVAL);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CH, "定时任务保活", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("保持定时任务在后台可靠运行");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle("自动定时打开")
                .setContentText("定时任务运行中，到点自动打开目标应用")
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
        startForeground(2, n);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    /**
     * 服务内自检：不依赖系统广播，进程活着就一定能到点触发。
     */
    private void ensureFired() {
        long now = System.currentTimeMillis();
        JSONArray tasks = Prefs.get(this).getTasks();
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject o = tasks.optJSONObject(i);
            if (o == null) continue;
            if (!o.optBoolean("enabled", true)) continue;
            String pkg = o.optString("pkg", "");
            long id = o.optLong("id", 0);
            int h = o.optInt("hour", 9);
            int m = o.optInt("minute", 0);
            int s = o.optInt("sec", 0);
            long t = Scheduler.nextTrigger(h, m, s);
            if (t <= now && now - t < FIRE_WINDOW) {
                Long last = lastFired.get(id);
                if (last == null || now - last > 60000L) {
                    lastFired.put(id, now);
                    android.util.Log.i("AutoOpen", "service tick fire, pkg=" + pkg);
                    Trigger.fire(this, pkg);
                }
            }
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public static void start(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(new Intent(c, GuardService.class));
            } else {
                c.startService(new Intent(c, GuardService.class));
            }
        } catch (Exception ignored) {
        }
    }
}