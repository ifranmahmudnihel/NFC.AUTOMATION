package com.antigem.automationhub;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class OverlayService extends Service {
    private static final String CHANNEL_ID = "automation_overlay";
    private static final int NOTIF_ID = 1001;

    private WindowManager wm;
    private View bubbleView;
    private View commandView;
    private WindowManager.LayoutParams bubbleLp;
    private WindowManager.LayoutParams commandLp;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        startAsForeground();
        showBubble();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // If launched with a voice result text (from future extension), handle it.
        if (intent != null && intent.hasExtra("prefill_command")) {
            String prefill = intent.getStringExtra("prefill_command");
            showCommandBox(prefill);
        }
        return START_STICKY;
    }

    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                    getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Keeps the automation bubble active");
            nm.createNotificationChannel(ch);
        }

        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, openApp,
                (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0) | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        Notification notif = b.setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        startForeground(NOTIF_ID, notif);
    }

    private int overlayType() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        return WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void showBubble() {
        if (bubbleView != null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Overlay permission missing.", Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }
        bubbleView = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null);
        bubbleLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = 20;
        bubbleLp.y = 300;

        // Tap to open command box; drag to move.
        bubbleView.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;
            private long downTime;
            private boolean moved;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = bubbleLp.x; startY = bubbleLp.y;
                        touchX = e.getRawX(); touchY = e.getRawY();
                        downTime = System.currentTimeMillis();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - touchX);
                        int dy = (int) (e.getRawY() - touchY);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true;
                        bubbleLp.x = startX + dx;
                        bubbleLp.y = startY + dy;
                        try { wm.updateViewLayout(bubbleView, bubbleLp); } catch (Exception ignored) {}
                        return true;
                    case MotionEvent.ACTION_UP:
                        long dt = System.currentTimeMillis() - downTime;
                        if (!moved && dt < 400) {
                            v.performClick();
                            showCommandBox(null);
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });

        try {
            wm.addView(bubbleView, bubbleLp);
        } catch (Exception e) {
            Toast.makeText(this, "Cannot show bubble: " + e.getMessage(), Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }

    private void showCommandBox(String prefill) {
        if (commandView != null) {
            // already open - just focus
            EditText input = commandView.findViewById(R.id.cmdInput);
            if (prefill != null) input.setText(prefill);
            input.requestFocus();
            showKeyboard(input);
            return;
        }

        commandView = LayoutInflater.from(this).inflate(R.layout.command_box, null);
        int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92);
        commandLp = new WindowManager.LayoutParams(
                width,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        commandLp.gravity = Gravity.CENTER;
        commandLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE;

        final EditText input = commandView.findViewById(R.id.cmdInput);
        final TextView result = commandView.findViewById(R.id.cmdResult);
        Button run = commandView.findViewById(R.id.btnRun);
        Button close = commandView.findViewById(R.id.btnClose);
        Button mic = commandView.findViewById(R.id.btnMic);

        if (prefill != null) input.setText(prefill);

        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String cmd = input.getText().toString();
                CommandRouter.Result r = CommandRouter.handle(OverlayService.this, cmd);
                result.setText((r.ok ? "OK: " : "ERR: ") + r.message);
                Toast.makeText(OverlayService.this, r.message, Toast.LENGTH_SHORT).show();
                if (r.ok) {
                    input.postDelayed(new Runnable() {
                        @Override public void run() { hideCommandBox(); }
                    }, 600);
                }
            }
        });

        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideCommandBox(); }
        });

        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent vi = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                    vi.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                    vi.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak your command");
                    vi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    Toast.makeText(OverlayService.this, "Tip: use your keyboard mic, or type the command.", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(OverlayService.this, "Voice not available: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        });

        try {
            wm.addView(commandView, commandLp);
            input.requestFocus();
            showKeyboard(input);
        } catch (Exception e) {
            Toast.makeText(this, "Cannot show command box: " + e.getMessage(), Toast.LENGTH_LONG).show();
            commandView = null;
        }
    }

    private void showKeyboard(final EditText input) {
        input.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                } catch (Exception ignored) {}
            }
        }, 200);
    }

    private void hideCommandBox() {
        if (commandView != null) {
            try {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(commandView.getWindowToken(), 0);
            } catch (Exception ignored) {}
            try { wm.removeView(commandView); } catch (Exception ignored) {}
            commandView = null;
        }
    }

    @Override
    public void onDestroy() {
        hideCommandBox();
        if (bubbleView != null) {
            try { wm.removeView(bubbleView); } catch (Exception ignored) {}
            bubbleView = null;
        }
        super.onDestroy();
    }
}
