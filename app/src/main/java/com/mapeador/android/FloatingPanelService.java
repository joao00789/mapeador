package com.mapeador.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

public class FloatingPanelService extends Service {
    private static final String CHANNEL_ID = "floating_mapper_controls";
    private static final int NOTIFICATION_ID = 41;
    private static final String PREFS = "mapper_preferences";

    private WindowManager windowManager;
    private View panel;
    private WindowManager.LayoutParams panelLayoutParams;
    private SharedPreferences preferences;

    @Override
    public void onCreate() {
        super.onCreate();
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        startVisibleForeground();
        if (panel == null) showPanel();
        return START_NOT_STICKY;
    }

    private void startVisibleForeground() {
        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Mapeador ativo")
                .setContentText("O painel flutuante está visível.")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void showPanel() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(12);
        content.setPadding(padding, padding, padding, padding);
        content.setBackgroundColor(0xEE20242A);

        TextView header = new TextView(this);
        header.setText("Mapeador · arraste para mover");
        header.setTextColor(0xFFFFFFFF);
        header.setTextSize(15);
        header.setPadding(0, 0, 0, dp(8));
        content.addView(header);
        header.setOnTouchListener(new DragListener());

        addSlider(content, "Sensibilidade X", "sensitivity_x", 50);
        addSlider(content, "Sensibilidade Y", "sensitivity_y", 50);
        addSlider(content, "Aceleração", "acceleration", 0);

        Button suspendButton = new Button(this);
        updateToggleLabel(suspendButton, "Mouse suspenso", "mouse_suspended");
        suspendButton.setOnClickListener(view ->
                togglePreference(suspendButton, "Mouse suspenso", "mouse_suspended"));
        content.addView(suspendButton);

        Button captureButton = new Button(this);
        updateToggleLabel(captureButton, "Captura", "capture_enabled");
        captureButton.setOnClickListener(view ->
                togglePreference(captureButton, "Captura", "capture_enabled"));
        content.addView(captureButton);

        Button closeButton = new Button(this);
        closeButton.setText("Fechar painel");
        closeButton.setAllCaps(false);
        closeButton.setOnClickListener(view -> stopSelf());
        content.addView(closeButton);

        int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        panelLayoutParams = new WindowManager.LayoutParams(
                dp(280),
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        panelLayoutParams.gravity = Gravity.TOP | Gravity.END;
        panelLayoutParams.x = dp(12);
        panelLayoutParams.y = dp(96);
        panel = content;
        windowManager.addView(panel, panelLayoutParams);
    }

    private void addSlider(LinearLayout parent, String title, String key, int defaultValue) {
        TextView label = new TextView(this);
        label.setTextColor(0xFFFFFFFF);
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(100);
        seekBar.setProgress(preferences.getInt(key, defaultValue));
        updateSliderLabel(label, title, seekBar.getProgress());
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                updateSliderLabel(label, title, progress);
                preferences.edit().putInt(key, progress).apply();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        parent.addView(label);
        parent.addView(seekBar);
    }

    private void updateSliderLabel(TextView label, String title, int progress) {
        label.setText(title + ": " + (progress / 10.0f));
    }

    private void togglePreference(Button button, String title, String key) {
        boolean enabled = !preferences.getBoolean(key, false);
        preferences.edit().putBoolean(key, enabled).apply();
        updateToggleLabel(button, title, key);
    }

    private void updateToggleLabel(Button button, String title, String key) {
        button.setText(title + ": "
                + (preferences.getBoolean(key, false) ? "ativado" : "desativado"));
        button.setAllCaps(false);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                "Controles flutuantes", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override
    public void onDestroy() {
        if (panel != null) {
            windowManager.removeView(panel);
            panel = null;
        }
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private final class DragListener implements View.OnTouchListener {
        private int initialX;
        private int initialY;
        private float initialTouchX;
        private float initialTouchY;

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = panelLayoutParams.x;
                    initialY = panelLayoutParams.y;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    Point displaySize = new Point();
                    windowManager.getDefaultDisplay().getSize(displaySize);
                    int nextX = initialX + Math.round(initialTouchX - event.getRawX());
                    int nextY = initialY + Math.round(event.getRawY() - initialTouchY);
                    panelLayoutParams.x = Math.max(0, Math.min(nextX, displaySize.x - panel.getWidth()));
                    panelLayoutParams.y = Math.max(0, Math.min(nextY, displaySize.y - panel.getHeight()));
                    windowManager.updateViewLayout(panel, panelLayoutParams);
                    return true;
                default:
                    return false;
            }
        }
    }
}
