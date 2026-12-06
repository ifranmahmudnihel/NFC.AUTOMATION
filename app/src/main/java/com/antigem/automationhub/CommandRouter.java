package com.antigem.automationhub;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.List;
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
            // ---- CONTACT MESSAGE (auto send) ----
            // Examples: "massage Shiman that Ami bhalo achi", "message Shiman that ...", "send whatsapp Shiman hello"
            Result msgRes = tryContactMessage(ctx, cmd, lower);
            if (msgRes != null) return msgRes;

            // ---- PLAY / YOUTUBE ----
            if (startsAny(lower, "play ", "bajao ", "song ", "gaana ", "music ", "youtube ", "yt ", "search song ")) {
                String q = removeFirstPrefix(cmd, "play ", "bajao ", "song ", "gaana ", "music ", "youtube ", "yt ", "search song ");
                q = stripSuffixes(q, " on youtube", " in youtube", " youtube", " yt", " song", " music");
                return playOnYouTube(ctx, q);
            }

            // ---- CALL ----
            if (startsAny(lower, "call ", "dial ", "phone ", "ring ")) {
                String number = removeFirstPrefix(cmd, "call ", "dial ", "phone ", "ring ");
                number = number.replaceAll("[^0-9+*#]", "").trim();
                // if not a number, try contact name
                if (number.isEmpty()) {
                    String name = removeFirstPrefix(cmd, "call ", "dial ", "phone ", "ring ").trim();
                    ContactResolver.ContactMatch m = resolveSingleContact(ctx, name);
                    if (m == null) return fail(ctx, "No contact/number found for: " + name);
                    number = m.number;
                }
                return dial(ctx, number);
            }

            // ---- WHATSAPP OPEN/MSG by number ----
            if (startsAny(lower, "whatsapp ", "wa ", "open whatsapp ", "send whatsapp ", "whatsapp message ", "msg whatsapp ", "message on whatsapp ")) {
                String rest = removeFirstPrefix(cmd, "whatsapp ", "wa ", "open whatsapp ", "send whatsapp ", "whatsapp message ", "msg whatsapp ", "message on whatsapp ");
                return openWhatsApp(ctx, rest);
            }

            // ---- OPEN APP / URL ----
            if (startsAny(lower, "open ", "launch ", "start ")) {
                String target = removeFirstPrefix(cmd, "open ", "launch ", "start ").trim();
                return openTarget(ctx, target);
            }

            // ---- SEARCH ----
            if (startsAny(lower, "search ", "google ", "find ")) {
                String q = removeFirstPrefix(cmd, "search ", "google ", "find ").trim();
                return searchWeb(ctx, q);
            }

            // ---- MEDIA ----
            if (equalsAny(lower, "pause", "pause music", "pause song", "pause video", "stop music", "ruko")) {
                return mediaKey(ctx, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE, "Paused media.");
            }
            if (equalsAny(lower, "resume", "play music", "continue music", "play", "continue", "chalao")) {
                return mediaKey(ctx, android.view.KeyEvent.KEYCODE_MEDIA_PLAY, "Resumed media.");
            }
            if (equalsAny(lower, "next", "next song", "skip", "agla", "agla gaana")) {
                return mediaKey(ctx, android.view.KeyEvent.KEYCODE_MEDIA_NEXT, "Next track.");
            }
            if (equalsAny(lower, "previous", "prev", "previous song", "pichla", "pichla gaana")) {
                return mediaKey(ctx, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track.");
            }
            if (equalsAny(lower, "mute", "silent")) {
                return setVolume(ctx, 0, "Muted volume.");
            }
            if (startsAny(lower, "volume ")) {
                String n = removeFirstPrefix(cmd, "volume ").trim().replaceAll("[^0-9]", "");
                if (n.isEmpty()) return fail(ctx, "Volume command needs a number (0-15).");
                return setVolume(ctx, Integer.parseInt(n), "Volume set to " + n + ".");
            }

            // ---- DEVICE / SETTINGS ----
            if (equalsAny(lower, "open settings", "settings", "setting")) {
                return openSetting(ctx, Settings.ACTION_SETTINGS, "Opened settings.");
            }
            if (equalsAny(lower, "open wifi", "wifi", "wi-fi", "wifi settings")) {
                return openSetting(ctx, Settings.ACTION_WIFI_SETTINGS, "Opened Wi-Fi settings.");
            }
            if (equalsAny(lower, "open bluetooth", "bluetooth", "bt settings")) {
                return openSetting(ctx, Settings.ACTION_BLUETOOTH_SETTINGS, "Opened Bluetooth settings.");
            }
            if (equalsAny(lower, "open accessibility", "accessibility", "accessibility settings")) {
                return openSetting(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS, "Opened Accessibility settings.");
            }
            if (equalsAny(lower, "overlay permission", "draw over apps", "open overlay permission")) {
                return openOverlaySettings(ctx);
            }
            if (equalsAny(lower, "wireless debugging", "wireless debugging pairing", "adb pairing", "pair device", "debugging pairing", "open pairing", "developer options")) {
                Intent i = new Intent(ctx, PairingActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                return ok(ctx, "Opened ADB/Wireless debugging pairing screen.");
            }
            if (containsAny(lower, "battery saver", "battery")) {
                return openSetting(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS, "Opened battery saver settings.");
            }
            if (containsAny(lower, "dnd", "do not disturb", "disturb")) {
                return openSetting(ctx, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, "Opened DND settings.");
            }

            // ---- MACROS / UTILS ----
            if (startsAny(lower, "run macro ", "macro run ", "execute macro ", "play macro ")) {
                String name = removeFirstPrefix(cmd, "run macro ", "macro run ", "execute macro ", "play macro ").trim().toLowerCase(Locale.getDefault());
                String m = AppStore.getRule(ctx, "macro_" + name, "");
                if (m.isEmpty()) return fail(ctx, "Macro not found: " + name);
                String[] lines = m.split("\\n"); int okc=0;
                for (String line: lines) { if (line.trim().isEmpty()) continue; Result r = handle(ctx, line.trim()); if (r.ok) okc++; }
                return ok(ctx, "Ran macro '" + name + "' ("+okc+" steps ok).");
            }
            if (equalsAny(lower, "show log", "logs", "action log", "history")) {
                return ok(ctx, "Open app -> Action Log. Last: " + AppStore.getLogText(ctx).split("\\n")[0]);
            }
            if (startsAny(lower, "share ")) {
                String text = removeFirstPrefix(cmd, "share ").trim();
                Intent s = new Intent(Intent.ACTION_SEND);
                s.setType("text/plain");
                s.putExtra(Intent.EXTRA_TEXT, text);
                Intent c = Intent.createChooser(s, "Share");
                c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(c);
                return ok(ctx, "Share sheet opened.");
            }
            if (startsAny(lower, "copy ")) {
                String text = removeFirstPrefix(cmd, "copy ").trim();
                android.content.ClipboardManager cm = (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("cmd", text));
                return ok(ctx, "Copied to clipboard.");
            }
            if (equalsAny(lower, "help", "commands", "kya kar sakte ho", "what can you do", "features", "all commands")) {
                return ok(ctx, helpShort());
            }

            // ---- SMART FALLBACK ----
            if (lower.contains("youtube") || lower.contains("song") || lower.contains("video") || lower.contains("music")) {
                return playOnYouTube(ctx, cmd);
            }
            return searchWeb(ctx, cmd);

        } catch (Exception e) {
            return fail(ctx, "Error: " + e.getMessage());
        }
    }

    // Parse: "massage Shiman that Ami bhalo achi" / "message Shiman that ..." / "text Shiman ..." 
    // Also: "send whatsapp Shiman <msg>" / "whatsapp message Shiman <msg>"
    private static Result tryContactMessage(Context ctx, String cmd, String lower) {
        String name = null;
        String message = null;
        String[] prefixes = new String[]{"massage ", "message ", "text ", "msg ", "send message to ", "send msg to "};
        for (String p : prefixes) {
            if (lower.startsWith(p)) {
                String rest = cmd.substring(p.length()).trim();
                // split by " that "
                int that = rest.toLowerCase(Locale.getDefault()).indexOf(" that ");
                if (that > 0) {
                    name = rest.substring(0, that).trim();
                    message = rest.substring(that + 6).trim();
                } else {
                    // "message Shiman Ami bhalo achi" => first token as name, rest as message
                    int sp = rest.indexOf(' ');
                    if (sp > 0) { name = rest.substring(0, sp).trim(); message = rest.substring(sp + 1).trim(); }
                }
                break;
            }
        }
        // "send whatsapp Shiman hello" / "whatsapp send Shiman hello"
        if (name == null && (lower.startsWith("send whatsapp ") || lower.startsWith("whatsapp send ") || lower.startsWith("wa send "))) {
            String rest = removeFirstPrefix(cmd, "send whatsapp ", "whatsapp send ", "wa send ").trim();
            int that = rest.toLowerCase(Locale.getDefault()).indexOf(" that ");
            if (that > 0) { name = rest.substring(0, that).trim(); message = rest.substring(that + 6).trim(); }
            else { int sp = rest.indexOf(' '); if (sp > 0) { name = rest.substring(0, sp).trim(); message = rest.substring(sp + 1).trim(); } }
        }
        if (name == null || name.isEmpty() || message == null || message.isEmpty()) return null;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            // ask from main activity context may fail; guide user
            Intent i = new Intent(ctx, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            i.putExtra("need_contacts", true);
            ctx.startActivity(i);
            return fail(ctx, "Contacts permission required. Open app and allow Contacts, then try again.");
        }

        ContactResolver.ContactMatch match = resolveSingleContact(ctx, name);
        if (match == null) {
            // maybe user gave number directly
            String digits = name.replaceAll("[^0-9+]", "");
            if (digits.length() >= 6) {
                match = new ContactResolver.ContactMatch(name, ContactResolver.normalize(digits, AppStore.getRule(ctx, "default_country_code", "+880")));
            } else {
                return fail(ctx, "Contact not found: " + name + ". Add contact or use number.");
            }
        }

        return sendWhatsAppAuto(ctx, match, message);
    }

    private static ContactResolver.ContactMatch resolveSingleContact(Context ctx, String name) {
        List<ContactResolver.ContactMatch> matches = ContactResolver.findByName(ctx, name);
        if (matches == null || matches.isEmpty()) return null;
        // exact name preferred
        String nl = name.toLowerCase(Locale.getDefault()).trim();
        for (ContactResolver.ContactMatch m : matches) {
            if (m.name != null && m.name.toLowerCase(Locale.getDefault()).trim().equals(nl)) return m;
        }
        return matches.get(0); // best-effort first match
    }

    private static Result sendWhatsAppAuto(Context ctx, ContactResolver.ContactMatch contact, String message) {
        String digits = ContactResolver.digitsOnly(contact.number);
        if (digits.isEmpty()) return fail(ctx, "No valid number for " + contact.name);

        // Store pending auto-send request; AccessibilityService will click Send when WhatsApp opens.
        AppStore.setPendingWhatsApp(ctx, digits, message);
        AppStore.log(ctx, "AUTO-WA to " + contact.name + " (" + digits + "): " + message);

        boolean accEnabled = isAccessibilityEnabled(ctx);
        String url = "https://wa.me/" + digits + "?text=" + encode(message);
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.setPackage("com.whatsapp");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
        } catch (Exception e) {
            try {
                Intent i2 = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i2);
            } catch (Exception e2) {
                return fail(ctx, "Cannot open WhatsApp: " + e2.getMessage());
            }
        }

        if (!accEnabled) {
            return ok(ctx, "Opened WhatsApp chat for " + contact.name + " with message. AUTO-SEND needs Accessibility enabled for NFC.AUTO (Settings > Accessibility). Message prefilled; tap Send once.");
        }
        return ok(ctx, "Sending WhatsApp to " + contact.name + ": \"" + message + "\" (auto-send via Accessibility).");
    }

    private static boolean isAccessibilityEnabled(Context ctx) {
        try {
            String enabled = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            String me = ctx.getPackageName() + "/" + AutomationAccessibilityService.class.getName();
            return enabled.toLowerCase(Locale.getDefault()).contains(me.toLowerCase(Locale.getDefault()));
        } catch (Exception e) { return false; }
    }

    // ---- actions ----
    private static Result playOnYouTube(Context ctx, String query) {
        if (query == null || query.trim().isEmpty()) return fail(ctx, "Tell me which song to play.");
        String q = query.trim();
        // Try YouTube app search intent
        Intent appIntent = new Intent(Intent.ACTION_SEARCH);
        appIntent.setPackage("com.google.android.youtube");
        appIntent.putExtra("query", q);
        appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(appIntent);
            return ok(ctx, "Playing/searching on YouTube: " + q);
        } catch (Exception ignored) {}

        // Try view URL in YouTube app
        String url = "https://www.youtube.com/results?search_query=" + encode(q);
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        view.setPackage("com.google.android.youtube");
        view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(view);
            return ok(ctx, "Opened YouTube for: " + q);
        } catch (Exception ignored) {}

        // Fallback browser
        Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(web);
        return ok(ctx, "Opened YouTube in browser for: " + q);
    }

    private static Result dial(Context ctx, String number) {
        if (number == null || number.trim().isEmpty()) return fail(ctx, "Number missing. Example: call 9876543210");
        Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.trim()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
        return ok(ctx, "Dialer opened for " + number.trim() + ". (Tap call to start. Direct call needs CALL_PHONE and extra handling.)");
    }

    private static Result openWhatsApp(Context ctx, String rest) {
        String s = rest == null ? "" : rest.trim();
        if (s.isEmpty()) return openPackageOrWeb(ctx, "com.whatsapp", "https://www.whatsapp.com/");

        // split number + message
        String number = "";
        String message = "";
        // formats: 9876543210 hello there | +919876543210
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([+]?\\d[\\d\\- ]{5,})").matcher(s);
        if (m.find()) {
            number = m.group(1).replaceAll("[^0-9+]", "");
            String before = s.substring(0, m.start()).trim();
            String after = s.substring(m.end()).trim();
            message = (after.isEmpty() ? before : after).trim();
            // remove words like "to"
            message = removeFirstPrefix(message, "to ", "msg ", "message ", "that ");
        } else {
            // maybe contact name
            ContactResolver.ContactMatch cm = resolveSingleContact(ctx, s);
            if (cm != null) { number = cm.number.replaceAll("[^0-9+]", ""); message = ""; }
        }

        if (number.isEmpty()) {
            // maybe "open whatsapp" just
            if (s.toLowerCase(Locale.getDefault()).contains("whatsapp")) return openPackageOrWeb(ctx, "com.whatsapp", "https://www.whatsapp.com/");
            return fail(ctx, "WhatsApp command needs a number. Example: whatsapp 9876543210 hello");
        }

        // wa.me needs digits without +
        String digits = number.startsWith("+") ? number.substring(1) : number;
        digits = digits.replaceAll("[^0-9]", "");
        String url = "https://wa.me/" + digits + (message.isEmpty() ? "" : "?text=" + encode(message));
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.setPackage("com.whatsapp");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
            return ok(ctx, "Opened WhatsApp chat for " + number + (message.isEmpty() ? "" : " with prefilled message."));
        } catch (Exception e) {
            // fallback without package
            try {
                Intent i2 = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i2);
                return ok(ctx, "Opened WhatsApp link for " + number + ".");
            } catch (Exception e2) {
                return fail(ctx, "Could not open WhatsApp: " + e2.getMessage());
            }
        }
    }

    private static Result openTarget(Context ctx, String target) {
        String t = target.trim();
        String tl = t.toLowerCase(Locale.getDefault());
        if (tl.isEmpty()) return fail(ctx, "What should I open?");
        if (tl.equals("youtube") || tl.equals("yt")) return openPackageOrWeb(ctx, "com.google.android.youtube", "https://www.youtube.com");
        if (tl.equals("whatsapp") || tl.equals("wa")) return openPackageOrWeb(ctx, "com.whatsapp", "https://www.whatsapp.com/");
        if (tl.equals("settings")) return openSetting(ctx, Settings.ACTION_SETTINGS, "Opened settings.");
        if (tl.equals("chrome") || tl.equals("browser")) return openPackageOrWeb(ctx, "com.android.chrome", "https://www.google.com");
        if (tl.equals("instagram")) return openPackageOrWeb(ctx, "com.instagram.android", "https://www.instagram.com");
        if (tl.equals("facebook") || tl.equals("fb")) return openPackageOrWeb(ctx, "com.facebook.katana", "https://www.facebook.com");
        if (tl.equals("telegram") || tl.equals("tg")) return openPackageOrWeb(ctx, "org.telegram.messenger", "https://telegram.org");
        if (tl.equals("gmail")) return openPackageOrWeb(ctx, "com.google.android.gm", "https://mail.google.com");
        if (tl.equals("maps")) return openPackageOrWeb(ctx, "com.google.android.apps.maps", "https://maps.google.com");

        // URL
        if (tl.startsWith("http://") || tl.startsWith("https://")) {
            return openUrl(ctx, t);
        }
        if (tl.contains(".") && !tl.contains(" ")) {
            // domain or package
            if (tl.matches("[a-z0-9_\\.]+") && tl.contains("_") || tl.split("\\.").length >= 3) {
                // likely package
                Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(t);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(launch);
                    return ok(ctx, "Opened package: " + t);
                }
            }
            return openUrl(ctx, "https://" + t);
        }

        // search fallback as "open"
        return searchWeb(ctx, t);
    }

    private static Result openPackageOrWeb(Context ctx, String pkg, String web) {
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(launch);
            return ok(ctx, "Opened " + pkg);
        }
        return openUrl(ctx, web);
    }

    private static Result openUrl(Context ctx, String url) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
        return ok(ctx, "Opened: " + url);
    }

    private static Result searchWeb(Context ctx, String q) {
        if (q == null || q.trim().isEmpty()) return fail(ctx, "What should I search?");
        String url = "https://www.google.com/search?q=" + encode(q.trim());
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
        return ok(ctx, "Searched: " + q.trim());
    }

    private static Result openSetting(Context ctx, String action, String msg) {
        try {
            Intent i = new Intent(action);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return ok(ctx, msg);
        } catch (Exception e) {
            try {
                Intent i = new Intent(Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                return ok(ctx, msg + " (fallback settings)");
            } catch (Exception e2) {
                return fail(ctx, "Could not open settings: " + e2.getMessage());
            }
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
    private static String encode(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { return s.replace(" ", "%20"); }
    }

    public static String helpShort() {
        return "Examples: massage Shiman that Ami bhalo achi | call Shiman | play kesariya on youtube | open whatsapp 9876543210 hi | search weather | mute | next | volume 5 | wireless debugging";
    }

    public static String helpFull() {
        return "COMMANDS (alternatives work too):\n"
                + "• Auto WhatsApp message (contact): massage <name> that <message> / message <name> that <message> / send whatsapp <name> <message>\n"
                + "• Play song: play <song> on youtube / bajao <song> / youtube <song> / song <song> / gaana <song> / music <song>\n"
                + "• Call: call <number|name> / dial <number> / phone <number> / ring <number>\n"
                + "• WhatsApp chat: open whatsapp <number> [msg] / whatsapp <number> [msg] / wa <number> [msg]\n"
                + "• Open app: open/launch/start <youtube|whatsapp|telegram|instagram|facebook|chrome|settings|url|package>\n"
                + "• Search: search/google/find <text> (unknown text also auto-searches)\n"
                + "• Media: pause/resume/next/previous/mute/volume 0-15 (also: ruko/agla gaana/pichla gaana)\n"
                + "• Device: open wifi / open bluetooth / dnd / battery saver / open settings / accessibility / overlay permission\n"
                + "• Debugging pairing: wireless debugging / adb pairing / pair device / developer options / open pairing (opens screen)\n"
                + "• Macros: run macro <name> / share <text> / copy <text> / show log\n"
                + "• Any unknown text: smart search (YouTube for song/video, else Google).\n\n"
                + "Auto-send note: needs Contacts permission + Accessibility enabled for NFC.AUTO. If Accessibility is off, message is prefilled.";
    }
}
