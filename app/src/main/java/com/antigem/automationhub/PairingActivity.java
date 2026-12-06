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

    private void runAdb(final String[] cmd, final String label) {
        append(label + "\n$ " + join(cmd));
        ex.execute(new Runnable() {
            @Override public void run() {
                try {
                    ProcessBuilder pb = new ProcessBuilder(cmd);
                    pb.redirectErrorStream(true);
                    Process p = pb.start();
                    BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                    final StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) { sb.append(line).append("\n"); }
                    int code = p.waitFor();
                    final String msg = sb.toString().trim() + "\n(exit " + code + ")";
                    AppStore.log(PairingActivity.this, "ADB: " + join(cmd) + " => " + msg);
                    runOnUiThread(new Runnable() { @Override public void run() { append(msg); } });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() { @Override public void run() {
                        append("ADB failed: " + e.getMessage() + "\nTip: install android-tools (adb) or use Shizuku. You can still open Wireless Debugging screen and pair manually from a PC.");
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
