package com.miao.autoopen;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

public class Prefs {
    private static final String SP = "autoopen";
    private static final String KEY_TASKS = "tasks";

    private final SharedPreferences sp;

    private Prefs(Context c) {
        sp = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
    }

    public static Prefs get(Context c) {
        return new Prefs(c);
    }

    public synchronized JSONArray getTasks() {
        String s = sp.getString(KEY_TASKS, null);
        if (s == null) return new JSONArray();
        try {
            return new JSONArray(s);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public synchronized void saveTasks(JSONArray arr) {
        sp.edit().putString(KEY_TASKS, arr.toString()).apply();
    }

    private static final String KEY_FIRED = "fired";

    /** 任务 id -> 最近一次触发时间戳 */
    public synchronized JSONObject getFired() {
        String s = sp.getString(KEY_FIRED, null);
        if (s == null) return new JSONObject();
        try {
            return new JSONObject(s);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public synchronized void saveFired(JSONObject fired) {
        sp.edit().putString(KEY_FIRED, fired.toString()).apply();
    }

    public static JSONObject newTask(long id, String pkg, String label,
                                     int hour, int minute, int sec, boolean enabled) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("pkg", pkg);
            o.put("label", label);
            o.put("hour", hour);
            o.put("minute", minute);
            o.put("sec", sec);
            o.put("enabled", enabled);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }
}