package com.antigem.automationhub;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Foreground notification for Wireless Debugging pairing.
 * User can type the pairing code (or PORT CODE) directly from notification.
 */
public class PairingNotificationService extends Service {
    public static final String CHANNEL_ID = "nfc_auto_pairing";
    public static final int NOTIF_ID = 2002;
    public static final String ACTION_STOP = "com.antigem.automationhub.action.PAIR_STOP";
    public static final String ACTION_CODE = "com.antigem.automationhub.action.PAIR_CODE";
    public static final String ACTION_OPEN_WIRELESS = "com.antigem.automationhub.action.OPEN_WIRELESS";
    public static final String KEY_PAIRING_CODE = "pairing_code";
    private final ExecutorService ex = Executors.newSingleThreadExecutor();

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIF_ID, buildNotification("Ready. Open Wireless Debugging -> Pair device with pairing code, then tap Enter code and type the 6-digit code (or PORT CODE)."));
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_OPEN_WIRELESS.equals(intent.getAction())) {
            openWireless();
        }
        if (intent != null && ACTION_CODE.equals(intent.getAction())) {
            CharSequence input = null;
            Bundle results = RemoteInput.getResultsFromIntent(intent);
            if (results != null) input = results.getCharSequence(KEY_PAIRING_CODE);
            if (input != null) handleCode(input.toString());
        }
        return START_STICKY;
    }

    private void openWireless() {
        try {
            Intent i;
            if (Build.VERSION.SDK_INT >= 30) i = new Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS");
            else i = new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            update("Opened Wireless Debugging. Tap 'Pair device with pairing code', then reply in this notification with the code.");
        } catch (Exception e) {
            update("Cannot open Wireless Debugging: " + e.getMessage());
        }
    }

    private void handleCode(final String raw) {
        final String input = raw == null ? "" : raw.trim();
        update("Received: " + input + " ... pairing");
        ex.execute(new Runnable() {
            @Override public void run() {
                try {
                    String host = AppStore.getRule(PairingNotificationService.this, "pair_host", "").trim();
                    String code = "";
                    String portHost = host;
                    List<String> nums = new ArrayList<String>();
                    Matcher m = Pattern.compile("\\d+").matcher(input);
                    while (m.find()) nums.add(m.group());
                    if (nums.size() >= 2) {
                        String last = nums.get(nums.size() - 1);
                        String first = nums.get(0);
                        if (last.length() == 6) {
                            code = last;
                            if (host.contains(":")) portHost = host;
                            else if (!host.isEmpty()) portHost = host + ":" + first;
                            else portHost = "127.0.0.1:" + first;
                        } else {
                            code = last;
                            portHost = host.isEmpty() ? ("127.0.0.1:" + first) : (host.contains(":") ? host : host + ":" + first);
                        }
                        if (nums.size() == 2 && nums.get(1).length() == 6) {
                            code = nums.get(1);
                            if (host.contains(":")) portHost = host;
                            else if (!host.isEmpty()) portHost = host + ":" + nums.get(0);
                            else portHost = "127.0.0.1:" + nums.get(0);
                        }
                    } else if (nums.size() == 1) {
                        code = nums.get(0);
                        if (code.length() != 6) {
                            if (!host.isEmpty() && !host.contains(":")) portHost = host + ":" + code;
                            else portHost = "127.0.0.1:" + code;
                            AppStore.setRule(PairingNotificationService.this, "pair_host", portHost);
                            postResult("Saved pairing port: " + portHost + ". Now type the 6-digit pairing code.");
                            return;
                        }
                        if (host.isEmpty() || !host.contains(":")) {
                            postResult("No pair host:port saved. Type as: PORT CODE (example: 37123 123456).");
                            return;
                        }
                        portHost = host;
                    } else {
                        postResult("Could not read code. Type 6-digit code, or: PORT CODE");
                        return;
                    }

                    if (code.length() != 6) { postResult("Pairing code must be 6 digits. Got: " + code); return; }
                    if (portHost == null || portHost.trim().isEmpty() || !portHost.contains(":")) {
                        postResult("Pairing host:port missing. Open app and set Pair host:port (or type PORT CODE).");
                        return;
                    }

                    AppStore.setRule(PairingNotificationService.this, "pair_host", portHost);
                    AppStore.setRule(PairingNotificationService.this, "pair_code", code);
                    String adb = resolveAdb();
                    String[] cmd = new String[]{adb, "pair", portHost, code};
                    postProgress("Running: " + join(cmd));
                    String out = exec(cmd);
                    AppStore.log(PairingNotificationService.this, "NOTIF ADB PAIR => " + out);
                    if (out.toLowerCase().contains("successfully paired") || out.toLowerCase().contains("success")) {
                        String connectHost = AppStore.getRule(PairingNotificationService.this, "connect_host", "").trim();
                        if (!connectHost.isEmpty()) {
                            String out2 = exec(new String[]{adb, "connect", connectHost});
                            AppStore.log(PairingNotificationService.this, "NOTIF ADB CONNECT => " + out2);
                            postResult("Paired OK.\n" + oneLine(out) + "\nConnect: " + oneLine(out2));
                        } else {
                            postResult("Paired OK. Now set connect host:port in app and tap Connect.\n" + oneLine(out));
                        }
                    } else {
                        postResult("Pair result:\n" + out);
                    }
                } catch (Exception e) {
                    postResult("Pair error: " + e.getMessage());
                }
            }
        });
    }

    private String exec(String[] cmd) throws Exception {
        String mode = AppStore.getRule(this, "exec_mode", "adb");
        if ("shizuku".equals(mode) && ShizukuBridge.hasPermission()) {
            ShizukuBridge.CmdResult sr = ShizukuBridge.exec(join(cmd), 30);
            if (sr != null && sr.output != null) {
                if (sr.ok || !sr.output.toLowerCase().contains("not found")) return "[shizuku] " + sr.output;
                // fall through to local execution if adb binary not found in shizuku shell
            }
        }
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        java.util.Map<String,String> env = pb.environment();
        String path = env.get("PATH");
        String extra = "/data/user/0/ai.antigem/files/usr/bin:/data/data/com.termux/files/usr/bin";
        env.put("PATH", extra + (path == null ? "" : ":" + path));
        Process p = pb.start();
        BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
        StringBuilder sb = new StringBuilder();
        String line; while ((line = br.readLine()) != null) sb.append(line).append("\n");
        int code = p.waitFor();
        String s = sb.toString().trim();
        if (s.isEmpty()) s = "(exit " + code + ")";
        else s = s + "\n(exit " + code + ")";
        return s;
    }

    private String resolveAdb() {
        String[] candidates = new String[]{
                AppStore.getRule(this, "adb_path", "").trim(),
                "/data/user/0/ai.antigem/files/usr/bin/adb",
                "/data/data/com.termux/files/usr/bin/adb",
                "/system/bin/adb",
                "adb"
        };
        for (String c : candidates) {
            if (c == null || c.isEmpty()) continue;
            try { java.io.File f = new java.io.File(c); if (f.exists() && f.canExecute()) return f.getAbsolutePath(); } catch (Exception ignored) {}
            if (!c.contains("/")) return c;
        }
        return "adb";
    }

    private void postProgress(String msg) { update(msg); AppStore.log(this, msg); }
    private void postResult(String msg) { update(msg); AppStore.log(this, msg); }
    private void update(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(NOTIF_ID, buildNotification(text));
    }

    private Notification buildNotification(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "NFC.AUTO ADB Pairing", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Wireless debugging pairing notification");
            nm.createNotificationChannel(ch);
        }

        Intent openApp = new Intent(this, PairingActivity.class);
        PendingIntent piOpen = PendingIntent.getActivity(this, 10, openApp,
                (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0) | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent stopIntent = new Intent(this, PairingNotificationService.class).setAction(ACTION_STOP);
        PendingIntent piStop = PendingIntent.getService(this, 11, stopIntent,
                (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0) | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent wirelessIntent = new Intent(this, PairingNotificationService.class).setAction(ACTION_OPEN_WIRELESS);
        PendingIntent piWireless = PendingIntent.getService(this, 13, wirelessIntent,
                (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0) | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent codeIntent = new Intent(this, PairingNotificationService.class).setAction(ACTION_CODE);
        int codeFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) codeFlags |= PendingIntent.FLAG_MUTABLE;
        else if (Build.VERSION.SDK_INT >= 23) codeFlags |= PendingIntent.FLAG_IMMUTABLE; // pre-S, but RemoteInput needs mutable on some; safe to use MUTABLE where available
        // RemoteInput reply pending intent should be mutable on S+; on older it's fine.
        PendingIntent piCode = PendingIntent.getService(this, 12, codeIntent,
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? (PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE) : PendingIntent.FLAG_UPDATE_CURRENT));

        RemoteInput remoteInput = new RemoteInput.Builder(KEY_PAIRING_CODE)
                .setLabel("Pairing code (or PORT CODE)")
                .build();
        Notification.Action codeAction = new Notification.Action.Builder(
                android.R.drawable.ic_menu_send, "Enter code", piCode)
                .addRemoteInput(remoteInput)
                .setAllowGeneratedReplies(false)
                .build();

        Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("NFC.AUTO Wireless Pairing")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(piOpen)
                .addAction(codeAction)
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_preferences, "Wireless debug", piWireless).build())
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Stop", piStop).build())
                .setOngoing(true)
                .setOnlyAlertOnce(true);
        return b.build();
    }

    private String oneLine(String s) { if (s == null) return ""; return s.replace("\n", " ").trim(); }
    private String join(String[] a) { StringBuilder sb=new StringBuilder(); for(int i=0;i<a.length;i++){ if(i>0)sb.append(' '); sb.append(a[i]); } return sb.toString(); }
}
