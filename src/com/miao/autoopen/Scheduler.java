package com.miao.autoopen;

import android.app.AlarmManager;
import android.app.AlarmManager.AlarmClockInfo;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class Scheduler {

    public static long nextTrigger(int hour, int minute, int sec) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, Math.max(0, Math.min(59, sec)));
        cal.set(Calendar.MILLISECOND, 0);
        long t = cal.getTimeInMillis();
        if (t <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal.getTimeInMillis();
    }

    public static PendingIntent taskPi(Context c, long id, String pkg) {
        // 走广播通道：receiver 里先挂隐形悬浮窗满足 BAL 豁免，再拉起 AlarmActivity
        Intent i = new Intent(c, AlarmReceiver.class);
        i.setAction("com.miao.autoopen.TASK");
        i.putExtra("pkg", pkg);
        return PendingIntent.getBroadcast(c, (int) id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void rebuild(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        JSONArray tasks = Prefs.get(c).getTasks();
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject o = tasks.optJSONObject(i);
            if (o == null) continue;
            am.cancel(taskPi(c, o.optLong("id", 0), o.optString("pkg", "")));
        }
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject o = tasks.optJSONObject(i);
            if (o == null) continue;
            if (!o.optBoolean("enabled", true)) continue;
            String pkg = o.optString("pkg", "");
            long id = o.optLong("id", 0);
            int h = o.optInt("hour", 9);
            int m = o.optInt("minute", 0);
            int s = o.optInt("sec", 0);
            am.setAlarmClock(new AlarmClockInfo(nextTrigger(h, m, s), null), taskPi(c, id, pkg));
        }
    }

    public static String fmt(int hour, int minute, int sec) {
        return String.format(Locale.CHINA, "%02d:%02d:%02d", hour, minute, sec);
    }

    public static String weekTime(long t) {
        if (t <= 0) return "未排定";
        return new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(t));
    }
}