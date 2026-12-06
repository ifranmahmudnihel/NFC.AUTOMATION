package com.antigem.automationhub;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private TextView status;
    private TextView result;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        status = findViewById(R.id.statusText);
        result = findViewById(R.id.mainResult);
        ((TextView) findViewById(R.id.helpText)).setText(CommandRouter.helpFull());

        findViewById(R.id.btnStart).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startBubble(); }
        });
        findViewById(R.id.btnStop).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AppStore.setBool(MainActivity.this, "bubble_enabled", false);
                stopService(new Intent(MainActivity.this, OverlayService.class));
                updateStatus();
                Toast.makeText(MainActivity.this, "Bubble stopped", Toast.LENGTH_SHORT).show();
            }
        });

        final EditText input = findViewById(R.id.mainInput);
        findViewById(R.id.btnRunMain).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String cmd = input.getText().toString();
                if (needsContactsForCommand(cmd) && !hasContactsPermission()) {
                    requestContactsPermission();
                    result.setText("Contacts permission required for name-based messaging/call. Please allow, then run again.");
                    return;
                }
                CommandRouter.Result r = CommandRouter.handle(MainActivity.this, cmd);
                result.setText((r.ok ? "OK: " : "ERR: ") + r.message);
            }
        });
        findViewById(R.id.btnHelp).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { result.setText(CommandRouter.helpFull()); }
        });

        findViewById(R.id.btnPairing).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, PairingActivity.class)); }
        });
        findViewById(R.id.btnPermissions).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFeature("permissions"); }
        });
        findViewById(R.id.btnLog).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFeature("log"); }
        });
        findViewById(R.id.btnFeatures).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFeature("features"); }
        });
        findViewById(R.id.btnMacros).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFeature("macros"); }
        });
        findViewById(R.id.btnTheme).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, ThemeActivity.class)); }
        });

        maybeAutoStartBubble();
        handleIncomingIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra("need_contacts", false)) {
            requestContactsPermission();
            result.setText("Allow Contacts permission so NFC.AUTO can find names like Shiman.");
        }
    }

    private boolean needsContactsForCommand(String cmd) {
        if (cmd == null) return false;
        String l = cmd.toLowerCase().trim();
        return l.startsWith("massage ") || l.startsWith("message ") || l.startsWith("text ") || l.startsWith("msg ")
                || l.startsWith("send whatsapp ") || l.startsWith("whatsapp send ") || l.startsWith("call ")
                || l.startsWith("dial ") || l.startsWith("phone ") || l.startsWith("ring ");
    }

    private boolean hasContactsPermission() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestContactsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !hasContactsPermission()) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.POST_NOTIFICATIONS}, 1001);
        }
    }

    private void openFeature(String mode) {
        Intent i = new Intent(this, FeatureActivity.class);
        i.putExtra("mode", mode);
        startActivity(i);
    }

    @Override protected void onResume() { super.onResume(); updateStatus(); }

    private void startBubble() {
        if (!hasContactsPermission()) {
            // not blocking bubble, but useful for main feature
            requestContactsPermission();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.grant_overlay, Toast.LENGTH_LONG).show();
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            return;
        }
        AppStore.setBool(this, "bubble_enabled", true);
        Intent svc = new Intent(this, OverlayService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc); else startService(svc);
        updateStatus();
        Toast.makeText(this, "Bubble started. Tap N.A bubble to open command box.", Toast.LENGTH_SHORT).show();
    }

    private void maybeAutoStartBubble() {
        if (!AppStore.getBool(this, "bubble_enabled", false)) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) return;
        try {
            Intent svc = new Intent(this, OverlayService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc); else startService(svc);
        } catch (Exception ignored) {}
    }

    private void updateStatus() {
        boolean can = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
        status.setText(can ? R.string.status_on : R.string.status_off);
    }
}
