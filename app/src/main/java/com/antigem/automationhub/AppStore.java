package com.antigem.automationhub;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AppStore {
    private static final String PREF = "automation_hub";
    private static SharedPreferences sp(Context c) { return c.getSharedPreferences(PREF, Context.MODE_PRIVATE); }

    public static void log(Context c, String msg) {
        try {
            JSONArray arr = getLog(c);
            String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
            arr.put(ts + "  " + msg);
            // keep last 200
            JSONArray trimmed = new JSONArray();
            int start = Math.max(0, arr.length() - 200);
            for (int i = start; i < arr.length(); i++) trimmed.put(arr.getString(i));
            sp(c).edit().putString("log", trimmed.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static JSONArray getLog(Context c) {
        try { return new JSONArray(sp(c).getString("log", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    public static String getLogText(Context c) {
        JSONArray arr = getLog(c);
        StringBuilder sb = new StringBuilder();
        for (int i = arr.length() - 1; i >= 0; i--) {
            try { sb.append(arr.getString(i)).append("\n"); } catch (Exception ignored) {}
        }
        if (sb.length() == 0) return "(no logs yet)";
        return sb.toString();
    }

    public static void clearLog(Context c) { sp(c).edit().putString("log", "[]").apply(); }

    public static void setRule(Context c, String key, String value) { sp(c).edit().putString(key, value).apply(); }
    public static String getRule(Context c, String key, String def) { return sp(c).getString(key, def); }
    public static boolean getBool(Context c, String key, boolean def) { return sp(c).getBoolean(key, def); }
    public static void setBool(Context c, String key, boolean v) { sp(c).edit().putBoolean(key, v).apply(); }

    public static String getTheme(Context c) { return sp(c).getString("theme", "blue_black"); }
    public static void setTheme(Context c, String theme) { sp(c).edit().putString("theme", theme).apply(); }

    public static void setPendingWhatsApp(Context c, String numberDigits, String message) {
        sp(c).edit()
            .putString("pending_wa_number", numberDigits)
            .putString("pending_wa_message", message == null ? "" : message)
            .putLong("pending_wa_time", System.currentTimeMillis())
            .apply();
    }
    public static String getPendingWaNumber(Context c) { return sp(c).getString("pending_wa_number", ""); }
    public static String getPendingWaMessage(Context c) { return sp(c).getString("pending_wa_message", ""); }
    public static long getPendingWaTime(Context c) { return sp(c).getLong("pending_wa_time", 0); }
    public static void clearPendingWhatsApp(Context c) {
        sp(c).edit().remove("pending_wa_number").remove("pending_wa_message").remove("pending_wa_time").apply();
    }
}
