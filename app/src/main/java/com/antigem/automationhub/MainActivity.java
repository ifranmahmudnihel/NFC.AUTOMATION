package com.antigem.automationhub;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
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
                stopService(new Intent(MainActivity.this, OverlayService.class));
                updateStatus();
                Toast.makeText(MainActivity.this, "Bubble stopped", Toast.LENGTH_SHORT).show();
            }
        });

        final EditText input = findViewById(R.id.mainInput);
        findViewById(R.id.btnRunMain).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                CommandRouter.Result r = CommandRouter.handle(MainActivity.this, input.getText().toString());
                result.setText((r.ok ? "OK: " : "ERR: ") + r.message);
            }
        });
        findViewById(R.id.btnHelp).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { result.setText(CommandRouter.helpFull()); }
        });

        findViewById(R.id.btnPairing).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, PairingActivity.class)); }
        });
        findViewById(R.id.btnAutoReply).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFeature("autoreply"); }
        });
        findViewById(R.id.btnMacros).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFeature("macros"); }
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
    }

    private void openFeature(String mode) {
        Intent i = new Intent(this, FeatureActivity.class);
        i.putExtra("mode", mode);
        startActivity(i);
    }

    @Override protected void onResume() { super.onResume(); updateStatus(); }

    private void startBubble() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.grant_overlay, Toast.LENGTH_LONG).show();
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            return;
        }
        Intent svc = new Intent(this, OverlayService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc); else startService(svc);
        updateStatus();
        Toast.makeText(this, "Bubble started. Press it to open command box.", Toast.LENGTH_SHORT).show();
    }

    private void updateStatus() {
        boolean can = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
        status.setText(can ? R.string.status_on : R.string.status_off);
    }
}
