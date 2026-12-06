package com.antigem.automationhub;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Locale;

public class CommandRouter {
    public static class Result {
        public final boolean ok;
        public final String message;
        public Result(boolean ok, String message) { this.ok = ok; this.message = message; }
    }

    public static Result handle(Context ctx, String raw) {
        if (raw == null) return new Result(false, "Empty command.");
        String cmd = raw.trim();
        if (cmd.isEmpty()) return new Result(false, "Empty command.");
        String lower = cmd.toLowerCase(Locale.getDefault()).replaceAll("\\s+", " ").trim();
        AppStore.log(ctx, "CMD: " + cmd);
        try {
            // ---- PLAY / YOUTUBE ----
            if (startsAny(lower, "play ", "bajao ", "song ", "gaana ", "music ", "youtube ", "yt ", "search song ")) {
                String q = removeFirstPrefix(cmd, "play ", "bajao ", "song ", "gaana ", "music ", "youtube ", "yt ", "search song ");
                q = stripSuffixes(q, " on youtube", " on yt", " on youtube music", " youtube par", " yt par");
                if (q.isEmpty()) return fail(ctx, "Say: play <song name>");
                return playOnYouTube(ctx, q);
            }

            // ---- CALL ----
            if (startsAny(lower, "call ", "dial ", "phone ", "ring ", "call to ", "kisko call ", "कॉल ")) {
                String target = removeFirstPrefix(cmd, "call ", "dial ", "phone ", "ring ", "call to ", "kisko call ", "कॉल ");
                if (target.isEmpty()) return fail(ctx, "Say: call <number>");
                return dial(ctx, target);
            }

            // ---- WHATSAPP ----
            if (startsAny(lower, "open whatsapp", "whatsapp ", "wa ", "message on whatsapp ", "msg ", "send whatsapp ", "whatsapp msg ")) {
                String rest = removeFirstPrefix(cmd, "open whatsapp", "whatsapp ", "wa ", "message on whatsapp ", "msg ", "send whatsapp ", "whatsapp msg ");
                return openWhatsApp(ctx, rest.trim());
            }

            // ---- OPEN APP/URL ----
            if (startsAny(lower, "open ", "launch ", "start ", "kholo ", "chalao ")) {
                String target = removeFirstPrefix(cmd, "open ", "launch ", "start ", "kholo ", "chalao ");
                return openTarget(ctx, target.trim());
            }

            // ---- SEARCH ----
            if (startsAny(lower, "search ", "google ", "find ")) {
                String q = removeFirstPrefix(cmd, "search ", "google ", "find ");
                return webSearch(ctx, q.trim());
            }

            // ---- MEDIA CONTROLS ----
            if (equalsAny(lower, "pause", "pause music", "pause song", "stop music", "ruko", "music roko")) return mediaKey(ctx, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE, "Paused media");
            if (equalsAny(lower, "resume", "play music", "continue music", "next nahi chalao")) return mediaKey(ctx, android.view.KeyEvent.KEYCODE_MEDIA_PLAY, "Resumed media");
            if (equalsAny(lower, "next", "next song", "agla gaana", "skip")) return mediaKey(ctx, android.view.KeyEvent.KEYCODE_MEDIA_NEXT, "Next track");
            if (equalsAny(lower, "previous", "prev", "pichla gaana", "back song")) return mediaKey(ctx, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track");
            if (equalsAny(lower, "mute", "silent", "volume mute", "chup")) return setVolume(ctx, 0, "Muted");
            if (lower.startsWith("volume ")) {
                String n = lower.replaceAll("[^0-9]", "");
                if (n.isEmpty()) return fail(ctx, "Say: volume 0-15");
                return setVolume(ctx, Integer.parseInt(n), "Volume set to " + n);
            }

            // ---- DEVICE / SETTINGS ----
            if (containsAny(lower, "wifi settings", "open wifi", "wi-fi")) return openSetting(ctx, Settings.ACTION_WIFI_SETTINGS, "Opened Wi‑Fi settings");
            if (containsAny(lower, "bluetooth settings", "open bluetooth")) return openSetting(ctx, Settings.ACTION_BLUETOOTH_SETTINGS, "Opened Bluetooth settings");
            if (containsAny(lower, "dnd", "do not disturb", "disturb mat karo")) return openSetting(ctx, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, "Opened DND settings");
            if (containsAny(lower, "notification access", "notification settings")) return openSetting(ctx, "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS", "Opened Notification Access settings");
            if (containsAny(lower, "accessibility")) return openSetting(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS, "Opened Accessibility settings");
            if (containsAny(lower, "overlay permission", "display over other apps", "draw over apps")) return openOverlaySettings(ctx);
            if (containsAny(lower, "wireless debugging", "developer options", "debugging pairing", "adb pair", "pair device", "adb pairing")) return openWirelessDebugging(ctx);
            if (containsAny(lower, "battery", "battery saver")) return openSetting(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS, "Opened battery settings");
            if (containsAny(lower, "settings", "setting kholo")) return openSetting(ctx, Settings.ACTION_SETTINGS, "Opened settings");

            // ---- SHARE / CLIPBOARD ----
            if (startsAny(lower, "share ", "bhejo ")) {
                String text = removeFirstPrefix(cmd, "share ", "bhejo ");
                Intent s = new Intent(Intent.ACTION_SEND);
                s.setType("text/plain");
                s.putExtra(Intent.EXTRA_TEXT, text);
                Intent ch = Intent.createChooser(s, "Share via");
                ch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(ch);
                return ok(ctx, "Share sheet opened");
            }
            if (startsAny(lower, "copy ")) {
                String text = removeFirstPrefix(cmd, "copy ");
                android.content.ClipboardManager cm = (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("cmd", text));
                return ok(ctx, "Copied to clipboard");
            }

            // ---- WHATSAPP REPLY TEMPLATE (helper) ----
            if (startsAny(lower, "reply ", "auto reply ", "autoreply ")) {
                String msg = removeFirstPrefix(cmd, "reply ", "auto reply ", "autoreply ");
                AppStore.setRule(ctx, "last_reply_template", msg);
                Intent s = new Intent(Intent.ACTION_SEND); s.setType("text/plain"); s.putExtra(Intent.EXTRA_TEXT, msg);
                s.setPackage("com.whatsapp");
                s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { ctx.startActivity(s); return ok(ctx, "Reply template ready (WhatsApp share opened). Saved as template."); }
                catch (Exception e) { return ok(ctx, "Template saved: " + msg + ". (Open WhatsApp to send)"); }
            }

            // ---- MACROS / RULES ----
            if (startsAny(lower, "run macro ", "macro run ", "execute macro ", "play macro ")) {
                String name = removeFirstPrefix(cmd, "run macro ", "macro run ", "execute macro ", "play macro ").trim().toLowerCase(Locale.getDefault());
                String m = AppStore.getRule(ctx, "macro_" + name, "");
                if (m.isEmpty()) return fail(ctx, "Macro not found: " + name);
                String[] lines = m.split("\\n"); int okc=0;
                for (String line: lines) { if (line.trim().isEmpty()) continue; Result r = handle(ctx, line.trim()); if (r.ok) okc++; }
                return ok(ctx, "Ran macro '" + name + "' ("+okc+" steps ok).");
            }
            if (startsAny(lower, "save template ", "set reply ", "set template ")) {
                String msg = removeFirstPrefix(cmd, "save template ", "set reply ", "set template ");
                AppStore.setRule(ctx, "reply_template", msg.trim());
                return ok(ctx, "Saved reply template.");
            }
            if (equalsAny(lower, "show log", "logs", "action log", "history")) {
                return ok(ctx, "Open app -> Action Log. Last: " + AppStore.getLogText(ctx).split("\\n")[0]);
            }
            if (equalsAny(lower, "open pairing", "pair", "pairing", "debugging pairing", "wireless debugging pairing")) {
                return openWirelessDebugging(ctx);
            }

            // ---- TIME/HELP ----
            if (equalsAny(lower, "help", "commands", "kya kar sakte ho", "what can you do", "features", "all commands")) {
                return ok(ctx, helpShort());
            }

            // ---- DEFAULT: treat as smart search -> youtube if looks like media, else google ----
            if (lower.contains("song") || lower.contains("music") || lower.contains("video") || lower.contains("gaana")) {
                return playOnYouTube(ctx, cmd);
            }
            return webSearch(ctx, cmd);
        } catch (Exception e) {
            return fail(ctx, "Error: " + e.getMessage());
        }
    }

    // ---------- actions ----------
    private static Result playOnYouTube(Context ctx, String query) throws UnsupportedEncodingException {
        String encoded = URLEncoder.encode(query, "UTF-8");
        Intent app = new Intent(Intent.ACTION_SEARCH);
        app.setPackage("com.google.android.youtube");
        app.putExtra("query", query);
        app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (app.resolveActivity(ctx.getPackageManager()) != null) {
            ctx.startActivity(app);
            return ok(ctx, "Playing/searching on YouTube: " + query);
        }
        // try youtube music
        Intent ytm = new Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + encoded));
        ytm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(ytm); return ok(ctx, "Opened YouTube Music search: " + query); } catch (Exception ignored) {}
        Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + encoded));
        web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(web);
        return ok(ctx, "Opened YouTube search: " + query);
    }

    private static Result dial(Context ctx, String number) {
        String cleaned = number.trim();
        if (cleaned.isEmpty()) return fail(ctx, "Give a number. Example: call 9876543210");
        // if contains letters (name) just open dialer
        String tel = cleaned.replaceAll("[^0-9+#*]", "");
        if (tel.isEmpty()) {
            Intent dial = new Intent(Intent.ACTION_DIAL);
            dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(dial);
            return ok(ctx, "Opened dialer (enter contact: " + cleaned + ")");
        }
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(tel)));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
        return ok(ctx, "Opening dialer for: " + tel);
    }

    private static Result openWhatsApp(Context ctx, String rest) throws UnsupportedEncodingException {
        if (rest.isEmpty()) {
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage("com.whatsapp");
            if (launch != null) { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(launch); return ok(ctx, "Opened WhatsApp."); }
            return fail(ctx, "WhatsApp not installed.");
        }
        String number = ""; String message = rest;
        String[] parts = rest.split("\\s+", 2);
        String p0 = parts[0].replaceAll("[^0-9+]", "");
        if (!p0.isEmpty() && p0.replace("+","").length() >= 6) {
            number = p0.replace("+", "");
            message = parts.length > 1 ? parts[1] : "";
        } else {
            // no number: open whatsapp and copy message
            android.content.ClipboardManager cm = (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("msg", rest));
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage("com.whatsapp");
            if (launch != null) { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(launch); return ok(ctx, "Opened WhatsApp (message copied to clipboard)."); }
            return fail(ctx, "WhatsApp not installed.");
        }
        String url = "https://wa.me/" + number;
        if (!message.isEmpty()) url += "?text=" + URLEncoder.encode(message, "UTF-8");
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.setPackage("com.whatsapp");
        if (intent.resolveActivity(ctx.getPackageManager()) == null) intent.setPackage(null);
        ctx.startActivity(intent);
        return ok(ctx, "Opening WhatsApp chat: " + number + (message.isEmpty() ? "" : " (prefilled message)"));
    }

    private static Result openTarget(Context ctx, String target) {
        if (target == null || target.trim().isEmpty()) return fail(ctx, "What to open?");
        String t = target.trim();
        String l = t.toLowerCase(Locale.getDefault());
        if (l.startsWith("http://") || l.startsWith("https://")) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(t)); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i); return ok(ctx, "Opened: " + t);
        }
        if (equalsAny(l, "youtube", "yt")) return launchPkg(ctx, "com.google.android.youtube", "YouTube");
        if (equalsAny(l, "youtube music", "yt music", "ytmusic")) return launchPkg(ctx, "com.google.android.apps.youtube.music", "YouTube Music");
        if (equalsAny(l, "whatsapp", "wa")) return launchPkg(ctx, "com.whatsapp", "WhatsApp");
        if (equalsAny(l, "telegram", "tg")) return launchPkg(ctx, "org.telegram.messenger", "Telegram");
        if (equalsAny(l, "instagram", "insta", "ig")) return launchPkg(ctx, "com.instagram.android", "Instagram");
        if (equalsAny(l, "facebook", "fb")) return launchPkg(ctx, "com.facebook.katana", "Facebook");
        if (equalsAny(l, "chrome", "browser")) return launchPkg(ctx, "com.android.chrome", "Chrome");
        if (equalsAny(l, "settings")) return openSetting(ctx, Settings.ACTION_SETTINGS, "Opened settings");
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(t);
        if (launch != null) { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(launch); return ok(ctx, "Opened app: " + t); }
        return webSearch(ctx, t);
    }

    private static Result launchPkg(Context ctx, String pkg, String name) {
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(launch); return ok(ctx, "Opened " + name + "."); }
        return fail(ctx, name + " not installed.");
    }

    private static Result webSearch(Context ctx, String q) {
        if (q == null || q.trim().isEmpty()) return fail(ctx, "What to search?");
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q.trim())));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i);
        return ok(ctx, "Searching: " + q.trim());
    }

    private static Result openSetting(Context ctx, String action, String msg) {
        try {
            Intent i = new Intent(action);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return ok(ctx, msg);
        } catch (Exception e) {
            try { Intent i = new Intent(Settings.ACTION_SETTINGS); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i); return ok(ctx, msg + " (fallback settings)"); }
            catch (Exception ex) { return fail(ctx, "Cannot open settings: " + ex.getMessage()); }
        }
    }

    private static Result openOverlaySettings(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return ok(ctx, "Opened overlay permission screen.");
        }
        return ok(ctx, "Overlay permission not required on this Android version.");
    }

    private static Result openWirelessDebugging(Context ctx) {
        // Best-effort: wireless debugging screen (API 30+) else developer options
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Intent i = new Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                return ok(ctx, "Opened Wireless Debugging. Use Pair device with pairing code, then enter code/port in app.");
            }
        } catch (Exception ignored) {}
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return ok(ctx, "Opened Developer options. Enable Wireless debugging then Pair device.");
        } catch (Exception e) {
            return openSetting(ctx, Settings.ACTION_SETTINGS, "Opened Settings (open Developer options manually).");
        }
    }

    private static Result mediaKey(Context ctx, int key, String msg) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            android.view.KeyEvent down = new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, key);
            android.view.KeyEvent up = new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, key);
            am.dispatchMediaKeyEvent(down);
            am.dispatchMediaKeyEvent(up);
            return ok(ctx, msg);
        } catch (Exception e) { return fail(ctx, "Media control failed: " + e.getMessage()); }
    }

    private static Result setVolume(Context ctx, int level, String msg) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int v = Math.max(0, Math.min(level, max));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
            return ok(ctx, msg + " (max " + max + ")");
        } catch (Exception e) { return fail(ctx, "Volume failed: " + e.getMessage()); }
    }

    // ---------- helpers ----------
    private static Result ok(Context ctx, String m) { AppStore.log(ctx, "OK: " + m); return new Result(true, m); }
    private static Result fail(Context ctx, String m) { AppStore.log(ctx, "ERR: " + m); return new Result(false, m); }

    private static boolean startsAny(String s, String... p) { for (String x : p) if (s.startsWith(x)) return true; return false; }
    private static boolean equalsAny(String s, String... p) { for (String x : p) if (s.equals(x)) return true; return false; }
    private static boolean containsAny(String s, String... p) { for (String x : p) if (s.contains(x)) return true; return false; }
    private static String removeFirstPrefix(String cmd, String... prefixes) {
        String lower = cmd.toLowerCase(Locale.getDefault());
        for (String p : prefixes) {
            if (lower.startsWith(p)) return cmd.substring(p.length()).trim();
        }
        return cmd.trim();
    }
    private static String stripSuffixes(String s, String... sufs) {
        String out = s;
        for (String suf : sufs) {
            String l = out.toLowerCase(Locale.getDefault());
            if (l.endsWith(suf)) out = out.substring(0, out.length() - suf.length()).trim();
        }
        return out;
    }

    public static String helpShort() {
        return "Examples: play kesariya on youtube | call 9876543210 | open whatsapp 9876543210 hi | search weather | mute | next | volume 5 | open youtube | wireless debugging pairing | open settings";
    }

    public static String helpFull() {
        return "COMMANDS (alternatives work too):\n"
                + "• Play song: play <song> on youtube / bajao <song> / youtube <song> / song <song> / gaana <song> / music <song>\n"
                + "• Call: call <number> / dial <number> / phone <number> / ring <number>\n"
                + "• WhatsApp chat: open whatsapp <number> [msg] / whatsapp <number> [msg] / wa <number> [msg] / send whatsapp <number> [msg]\n"
                + "• Open app: open/launch/start <youtube|whatsapp|telegram|instagram|facebook|chrome|settings|url|package>\n"
                + "• Search: search/google/find <text> (unknown text also auto-searches)\n"
                + "• Media: pause/resume/next/previous/mute/volume 0-15 (also: ruko/agla gaana/pichla gaana)\n"
                + "• Device: open wifi / open bluetooth / dnd / battery saver / open settings / accessibility / overlay permission\n"
                + "• Debugging pairing: wireless debugging / adb pairing / pair device / developer options / open pairing (opens screen)\n"
                + "• Macros: run macro <name> / save template <text> / reply <text>\n"
                + "• Utility: share <text> / copy <text> / show log\n"
                + "• Any unknown text: smart search (YouTube for song/video, else Google).";
    }
}
