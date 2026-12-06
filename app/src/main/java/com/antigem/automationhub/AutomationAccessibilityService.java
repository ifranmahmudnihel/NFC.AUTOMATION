package com.antigem.automationhub;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.os.Handler;
import android.os.Looper;

public class AutomationAccessibilityService extends AccessibilityService {
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean sending = false;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null) return;
        String p = pkg.toString();
        if (!"com.whatsapp".equals(p) && !"com.whatsapp.w4b".equals(p)) return;

        final String pending = AppStore.getPendingWaNumber(this);
        final String msg = AppStore.getPendingWaMessage(this);
        final long t = AppStore.getPendingWaTime(this);
        if (pending == null || pending.trim().isEmpty()) return;
        // expire after 45s
        if (System.currentTimeMillis() - t > 45000) { AppStore.clearPendingWhatsApp(this); return; }
        if (sending) return;

        // Try a few times with small delays to allow chat UI to load.
        sending = true;
        h.postDelayed(new Runnable() { @Override public void run() { attempt(0); } }, 800);
    }

    private void attempt(final int n) {
        boolean ok = WhatsAppAutomation.trySend(AutomationAccessibilityService.this);
        if (ok) {
            AppStore.log(this, "AUTO-WA sent (accessibility click)");
            AppStore.clearPendingWhatsApp(this);
            sending = false;
            return;
        }
        if (n < 8) {
            h.postDelayed(new Runnable() { @Override public void run() { attempt(n + 1); } }, 700);
        } else {
            AppStore.log(this, "AUTO-WA send failed: send button not found (message may be prefilled)");
            // keep pending cleared to avoid loops
            AppStore.clearPendingWhatsApp(this);
            sending = false;
        }
    }

    @Override
    public void onInterrupt() { sending = false; }
}
