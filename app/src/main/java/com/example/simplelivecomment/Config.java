package com.example.simplelivecomment;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

public final class Config {
    public static final String PREFS_NAME = "simple_live_comment_prefs";
    public static final String KEY_COMMENTS = "comments_raw";
    public static final String KEY_INTERVAL_SECONDS = "interval_seconds";
    public static final String KEY_REPEAT_COUNT = "repeat_count";
    public static final String KEY_RANDOM_ORDER = "random_order";
    public static final String KEY_RUNNING = "is_running";

    public static final String TIKTOK_PKG_MAIN = "com.zhiliaoapp.musically";
    public static final String TIKTOK_PKG_ALT = "com.ss.android.ugc.trill";

    private Config() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getCommentsRaw(Context context) {
        return prefs(context).getString(KEY_COMMENTS, "");
    }

    public static void saveCommentsRaw(Context context, String raw) {
        prefs(context).edit().putString(KEY_COMMENTS, raw != null ? raw : "").apply();
    }

    public static List<String> getComments(Context context) {
        String raw = getCommentsRaw(context);
        List<String> list = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return list;
        }
        for (String line : raw.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                list.add(trimmed);
            }
        }
        return list;
    }

    public static int getIntervalSeconds(Context context) {
        int val = prefs(context).getInt(KEY_INTERVAL_SECONDS, 5);
        return Math.max(1, val);
    }

    public static void saveIntervalSeconds(Context context, int seconds) {
        prefs(context).edit().putInt(KEY_INTERVAL_SECONDS, Math.max(1, seconds)).apply();
    }

    public static int getRepeatCount(Context context) {
        int val = prefs(context).getInt(KEY_REPEAT_COUNT, 0);
        return Math.max(0, val);
    }

    public static void saveRepeatCount(Context context, int count) {
        prefs(context).edit().putInt(KEY_REPEAT_COUNT, Math.max(0, count)).apply();
    }

    public static boolean isRandomOrder(Context context) {
        return prefs(context).getBoolean(KEY_RANDOM_ORDER, false);
    }

    public static void saveRandomOrder(Context context, boolean random) {
        prefs(context).edit().putBoolean(KEY_RANDOM_ORDER, random).apply();
    }

    public static boolean isRunning(Context context) {
        return prefs(context).getBoolean(KEY_RUNNING, false);
    }

    public static void saveRunning(Context context, boolean running) {
        prefs(context).edit().putBoolean(KEY_RUNNING, running).apply();
    }
}
