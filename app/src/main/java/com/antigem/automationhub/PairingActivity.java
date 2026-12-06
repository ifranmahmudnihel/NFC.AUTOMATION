package com.antigem.automationhub;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PairingActivity extends Activity {
    private final ExecutorService ex = Executors.newSingleThreadExecutor();
    private TextView out;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pairing);

        final EditText pairHost = findViewById(R.id.pairHost);
        final EditText pairCode = findViewById(R.id.pairCode);
        final EditText connectHost = findViewById(R.id.connectHost);
        final EditText adbCmd = findViewById(R.id.adbCmd);
        out = findViewById(R.id.pairOut);

        pairHost.setText(AppStore.getRule(this, "pair_host", ""));
        pairCode.setText(AppStore.getRule(this, "pair_code", ""));
        connectHost.setText(AppStore.getRule(this, "connect_host", ""));
        adbCmd.setText(AppStore.getRule(this, "adb_cmd", "devices"));
        append("Detected adb: " + resolveAdb());
        append("Use Wireless Debugging -> Pair device with pairing code. Enter host:port + code, tap Pair. Then enter connect host:port and tap Connect.");
        updateShizukuStatus();

        findViewById(R.id.btnOpenWireless).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openWirelessDebugging(); }
        });
        findViewById(R.id.btnOpenDev).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (Exception e) { append("Cannot open developer options: " + e.getMessage()); }
            }
        });
        findViewById(R.id.btnPair).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String host = pairHost.getText().toString().trim();
                String code = pairCode.getText().toString().trim();
                AppStore.setRule(PairingActivity.this, "pair_host", host);
                AppStore.setRule(PairingActivity.this, "pair_code", code);
                if (host.isEmpty() || code.isEmpty()) { append("Enter pairing host:port and pairing code."); return; }
                runAdb(new String[]{"adb", "pair", host, code}, "Pairing...");
            }
        });
        findViewById(R.id.btnConnect).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String host = connectHost.getText().toString().trim();
                AppStore.setRule(PairingActivity.this, "connect_host", host);
                if (host.isEmpty()) { append("Enter connect host:port (shown on Wireless debugging screen)."); return; }
                runAdb(new String[]{"adb", "connect", host}, "Connecting...");
            }
        });
        findViewById(R.id.btnDevices).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runAdb(new String[]{"adb", "devices"}, "Listing devices..."); }
        });
        findViewById(R.id.btnRunAdb).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String cmd = adbCmd.getText().toString().trim();
                AppStore.setRule(PairingActivity.this, "adb_cmd", cmd);
                if (cmd.isEmpty()) { append("Enter adb command (without leading 'adb')."); return; }
                // simple split
                java.util.ArrayList<String> args = new java.util.ArrayList<String>();
                args.add("adb");
                for (String p : cmd.split("\\s+")) if (!p.trim().isEmpty()) args.add(p.trim());
                runAdb(args.toArray(new String[0]), "Running adb " + cmd);
            }
        });
        findViewById(R.id.btnCopyPairCmd).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String host = pairHost.getText().toString().trim();
                String code = pairCode.getText().toString().trim();
                String cmd = "adb pair " + host + " " + code;
                copy(cmd);
                append("Copied: " + cmd);
            }
        });

        findViewById(R.id.btnPairNotif).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AppStore.setRule(PairingActivity.this, "pair_host", pairHost.getText().toString().trim());
                AppStore.setRule(PairingActivity.this, "pair_code", pairCode.getText().toString().trim());
                AppStore.setRule(PairingActivity.this, "connect_host", connectHost.getText().toString().trim());
                Intent i = new Intent(PairingActivity.this, PairingNotificationService.class);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i); else startService(i);
                append("Pairing notification started. Open Wireless Debugging -> Pair device with pairing code, then type code in notification (or PORT CODE).");
            }
        });
        findViewById(R.id.btnStopPairNotif).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                stopService(new Intent(PairingActivity.this, PairingNotificationService.class));
                append("Pairing notification stopped.");
            }
        });
        findViewById(R.id.btnShizukuOpen).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openShizuku(); }
        });
        findViewById(R.id.btnShizukuMode).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AppStore.setRule(PairingActivity.this, "exec_mode", "shizuku");
                if (!ShizukuBridge.hasPermission()) {
                    ShizukuBridge.requestPermission(1001);
                    append("Requested Shizuku permission. Grant it in Shizuku prompt, then try again.");
                } else {
                    append("Shizuku permission granted. Mode saved: shizuku.");
                }
                updateShizukuStatus();
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        updateShizukuStatus();
    }

    private void updateShizukuStatus() {
        TextView t = findViewById(R.id.shizukuStatus);
        boolean installed = isPackageInstalled("moe.shizuku.privileged.api");
        String mode = AppStore.getRule(this, "exec_mode", "adb");
        String sh = "n/a";
        try { sh = ShizukuBridge.status(this); } catch (Throwable e) { sh = "error: " + e.getMessage(); }
        t.setText("Mode: " + mode + "\nShizuku: " + sh);
    }

    private boolean isPackageInstalled(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    private void openShizuku() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (launch != null) { startActivity(launch); append("Opened Shizuku."); return; }
        } catch (Exception ignored) {}
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://shizuku.rikka.app/download/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            append("Opened Shizuku download page.");
        } catch (Exception e) { append("Cannot open Shizuku: " + e.getMessage()); }
    }

    private void openWirelessDebugging() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startActivity(new Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                append("Opened Wireless Debugging. Tap 'Pair device with pairing code' and enter details here.");
                return;
            }
        } catch (Exception ignored) {}
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            append("Opened Developer options. Enable Wireless debugging -> Pair device.");
        } catch (Exception e) { append("Cannot open: " + e.getMessage()); }
    }

    private String resolveAdb() {
        String[] candidates = new String[]{
                AppStore.getRule(this, "adb_path", "").trim(),
                "/data/user/0/ai.antigem/files/usr/bin/adb",
                "/data/data/com.termux/files/usr/bin/adb",
                "/system/bin/adb",
                "/system/xbin/adb",
                "adb"
        };
        for (String c : candidates) {
            if (c == null || c.isEmpty()) continue;
            try {
                java.io.File f = new java.io.File(c);
                if (f.exists() && f.canExecute()) return f.getAbsolutePath();
            } catch (Exception ignored) {}
            if (!c.contains("/")) return c;
        }
        return "adb";
    }

    private void runAdb(final String[] cmd, final String label) {
        final String[] fixed = cmd.clone();
        if (fixed.length > 0 && "adb".equals(fixed[0])) fixed[0] = resolveAdb();
        append(label + "\n$ " + join(fixed));
        ex.execute(new Runnable() {
            @Override public void run() {
                try {
                    // If mode is shizuku and permission granted, try Shizuku shell for adb command
                    String mode = AppStore.getRule(PairingActivity.this, "exec_mode", "adb");
                    if ("shizuku".equals(mode) && ShizukuBridge.hasPermission()) {
                        String shellCmd = join(fixed);
                        ShizukuBridge.CmdResult sr = ShizukuBridge.exec(shellCmd, 30);
                        final String msg = "[shizuku] " + sr.output;
                        AppStore.log(PairingActivity.this, "SHIZUKU: " + shellCmd + " => " + msg);
                        runOnUiThread(new Runnable() { @Override public void run() { append(msg); } });
                        if (sr.ok || (sr.output != null && !sr.output.toLowerCase().contains("not found"))) return;
                        // fall through to local adb if shizuku couldn't run adb binary
                    }

                    ProcessBuilder pb = new ProcessBuilder(fixed);
                    pb.redirectErrorStream(true);
                    java.util.Map<String,String> env = pb.environment();
                    String path = env.get("PATH");
                    String extra = "/data/user/0/ai.antigem/files/usr/bin:/data/data/com.termux/files/usr/bin";
                    env.put("PATH", extra + (path == null ? "" : ":" + path));
                    Process p = pb.start();
                    BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                    final StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) { sb.append(line).append("\n"); }
                    int code = p.waitFor();
                    final String msg = sb.toString().trim() + "\n(exit " + code + ")";
                    AppStore.log(PairingActivity.this, "ADB: " + join(fixed) + " => " + msg);
                    runOnUiThread(new Runnable() { @Override public void run() { append(msg); } });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() { @Override public void run() {
                        append("ADB failed: " + e.getMessage() + "\nDetected adb path: " + resolveAdb() + "\nTip: install/start Shizuku and grant permission, or pair via Termux/PC: adb pair HOST:PORT CODE ; adb connect HOST:PORT.");
                    }});
                }
            }
        });
    }

    private void copy(String text) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("adb", text));
    }

    private void append(final String s) {
        runOnUiThread(new Runnable() { @Override public void run() { out.setText(s + "\n\n" + out.getText().toString()); } });
    }
    private String join(String[] a) { StringBuilder sb=new StringBuilder(); for(int i=0;i<a.length;i++){ if(i>0)sb.append(' '); sb.append(a[i]); } return sb.toString(); }
}
