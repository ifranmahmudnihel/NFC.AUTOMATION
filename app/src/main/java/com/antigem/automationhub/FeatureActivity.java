package com.antigem.automationhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class FeatureActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String mode = getIntent().getStringExtra("mode");
        if (mode == null) mode = "features";

        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(0xFF070B14);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16); root.setPadding(pad,pad,pad,pad);
        sv.addView(root);

        if ("log".equals(mode)) buildLog(root);
        else if ("autoreply".equals(mode)) buildAutoReply(root);
        else if ("macros".equals(mode)) buildMacros(root);
        else if ("permissions".equals(mode)) buildPermissions(root);
        else buildFeatures(root);

        setContentView(sv);
    }

    private void buildFeatures(LinearLayout root) {
        title(root, "NFC.AUTO - Features");
        body(root,
                "WORKING NOW:\n" +
                "• Floating N.A popup bubble (overlay) -> opens blue/black command box\n" +
                "• Bubble service runs as foreground service; restarts on task remove/reboot (best-effort, needs overlay+battery exemption)\n" +
                "• Command: massage/message <name> that <text> -> finds contact and auto-sends WhatsApp message (needs Contacts + Accessibility enabled)\n" +
                "• Contact lookup from phone contacts (READ_CONTACTS) with default country code (+880 default, editable in code/store)\n" +
                "• Call by number or contact name\n" +
                "• Play/search on YouTube, open apps/URLs/search, media controls, device settings shortcuts\n" +
                "• Wireless debugging / ADB pairing screen (pair/connect/adb command)\n" +
                "• Theme color selector (basic), action log, macros\n\n" +
                "LIMITS / SETUP:\n" +
                "• Auto-send works only when WhatsApp chat is opened and NFC.AUTO Accessibility is ON.\n" +
                "• Background bubble needs: Display over other apps + Notifications + disable battery optimization (OEM may still restrict).\n" +
                "• ADB pairing needs adb binary on device/PC flow; in-app adb shell may fail if adb not installed.\n");
        addBtn(root, "Open Wireless Debugging Pairing", new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(FeatureActivity.this, PairingActivity.class)); }});
    }

    private void buildLog(LinearLayout root) {
        title(root, "Action Log");
        final TextView t = body(root, AppStore.getLogText(this));
        addBtn(root, "Refresh", new View.OnClickListener() { @Override public void onClick(View v) { t.setText(AppStore.getLogText(FeatureActivity.this)); }});
        addBtn(root, "Clear log", new View.OnClickListener() { @Override public void onClick(View v) { AppStore.clearLog(FeatureActivity.this); t.setText("(cleared)"); }});
    }

    private void buildAutoReply(LinearLayout root) {
        title(root, "Auto-Reply Rules (saved)");
        body(root, "MVP stores your templates/rules. Full automatic WhatsApp reply needs Notification Access (next build adds listener).");
        final EditText tpl = input(root, "Default reply template", AppStore.getRule(this, "reply_template", "I'm busy right now, will reply soon."));
        final EditText allow = input(root, "Allowlist numbers (comma separated, optional)", AppStore.getRule(this, "allowlist", ""));
        final EditText keyword = input(root, "Keyword trigger (optional)", AppStore.getRule(this, "reply_keyword", ""));
        addBtn(root, "Save rules", new View.OnClickListener() { @Override public void onClick(View v) {
            AppStore.setRule(FeatureActivity.this, "reply_template", tpl.getText().toString().trim());
            AppStore.setRule(FeatureActivity.this, "allowlist", allow.getText().toString().trim());
            AppStore.setRule(FeatureActivity.this, "reply_keyword", keyword.getText().toString().trim());
            AppStore.log(FeatureActivity.this, "Saved auto-reply rules");
            Toast.makeText(FeatureActivity.this, "Saved", Toast.LENGTH_SHORT).show();
        }});
        addBtn(root, "Open Notification Access settings", new View.OnClickListener() { @Override public void onClick(View v) {
            try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } catch (Exception e) { Toast.makeText(FeatureActivity.this, "Cannot open: "+e.getMessage(), Toast.LENGTH_SHORT).show(); }
        }});
        body(root, "Command alternative: 'reply <text>' saves template and opens share to WhatsApp.");
    }

    private void buildMacros(LinearLayout root) {
        title(root, "Macros / Profiles (saved)");
        body(root, "Save named command macros (one command per line). Run from command box with: run macro <name>.");
        final EditText name = input(root, "Macro name (e.g. morning)", "");
        final EditText body = input(root, "Commands (one per line)", "play lo-fi on youtube\nvolume 5");
        addBtn(root, "Save macro", new View.OnClickListener() { @Override public void onClick(View v) {
            String n = name.getText().toString().trim().toLowerCase();
            if (n.isEmpty()) { Toast.makeText(FeatureActivity.this, "Name required", Toast.LENGTH_SHORT).show(); return; }
            AppStore.setRule(FeatureActivity.this, "macro_" + n, body.getText().toString());
            AppStore.log(FeatureActivity.this, "Saved macro: " + n);
            Toast.makeText(FeatureActivity.this, "Macro saved: " + n, Toast.LENGTH_SHORT).show();
        }});
        addBtn(root, "Load macro", new View.OnClickListener() { @Override public void onClick(View v) {
            String n = name.getText().toString().trim().toLowerCase();
            body.setText(AppStore.getRule(FeatureActivity.this, "macro_" + n, ""));
        }});
        addBtn(root, "Run macro now", new View.OnClickListener() { @Override public void onClick(View v) {
            String n = name.getText().toString().trim().toLowerCase();
            String m = AppStore.getRule(FeatureActivity.this, "macro_" + n, "");
            if (m.isEmpty()) { Toast.makeText(FeatureActivity.this, "No macro", Toast.LENGTH_SHORT).show(); return; }
            String[] lines = m.split("\\n");
            int ok=0; for(String line: lines){ if(line.trim().isEmpty()) continue; CommandRouter.Result r = CommandRouter.handle(FeatureActivity.this, line.trim()); if(r.ok) ok++; }
            Toast.makeText(FeatureActivity.this, "Ran macro " + n + " ("+ok+" ok)", Toast.LENGTH_SHORT).show();
        }});
        body(root, "Profiles idea: create macros named driving/work/sleep/meeting and run them by command.");
    }

    private void buildPermissions(LinearLayout root) {
        title(root, "Permissions & Setup");
        body(root, "Required for your requested flow: Contacts + Overlay + Accessibility + Notifications. Battery optimization off helps bubble stay alive.\n\nPairing: Wireless Debugging must be ON. Tap Wireless Debugging/Pairing screen, use Pair device with pairing code, then Connect.");
        addBtn(root, "Allow Contacts / Phone / Notifications", new View.OnClickListener() { @Override public void onClick(View v) {
            if (android.os.Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.CALL_PHONE, android.Manifest.permission.POST_NOTIFICATIONS}, 101);
        }});
        addBtn(root, "Overlay permission (popup bubble)", new View.OnClickListener() { @Override public void onClick(View v) {
            if (android.os.Build.VERSION.SDK_INT >= 23) startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + getPackageName())));
        }});
        addBtn(root, "Accessibility (auto-send WhatsApp)", new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }});
        addBtn(root, "Wireless Debugging / ADB Pairing", new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(FeatureActivity.this, PairingActivity.class)); }});
        addBtn(root, "Battery optimization settings", new View.OnClickListener() { @Override public void onClick(View v) { try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch(Exception e){} }});
        final EditText cc = input(root, "Default country code (for local numbers)", AppStore.getRule(this, "default_country_code", "+880"));
        addBtn(root, "Save country code", new View.OnClickListener() { @Override public void onClick(View v) { AppStore.setRule(FeatureActivity.this, "default_country_code", cc.getText().toString().trim()); Toast.makeText(FeatureActivity.this, "Saved", Toast.LENGTH_SHORT).show(); }});
        body(root, "No adb/su/rish is run automatically. Auto-send is user-command triggered and needs Accessibility ON.");
    }

    private void title(LinearLayout root, String s){ TextView t=new TextView(this); t.setText(s); t.setTextColor(0xFFEEF3FF); t.setTextSize(22); t.setPadding(0,0,0,dp(8)); root.addView(t);} 
    private TextView body(LinearLayout root, String s){ TextView t=new TextView(this); t.setText(s); t.setTextColor(0xFF9AA8C3); t.setTextSize(13); t.setPadding(0,dp(6),0,dp(10)); root.addView(t); return t;} 
    private EditText input(LinearLayout root, String hint, String val){ EditText e=new EditText(this); e.setHint(hint); e.setText(val); e.setTextColor(0xFFEEF3FF); e.setHintTextColor(0xFF7E8BA6); e.setBackgroundColor(0xFF121A2A); e.setPadding(dp(10),dp(10),dp(10),dp(10)); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(6); root.addView(e,lp); return e;} 
    private void addBtn(LinearLayout root, String s, View.OnClickListener l){ Button b=new Button(this); b.setText(s); b.setAllCaps(false); b.setOnClickListener(l); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(8); root.addView(b,lp);} 
    private int dp(int v){ return (int)(v * getResources().getDisplayMetrics().density); }
}
