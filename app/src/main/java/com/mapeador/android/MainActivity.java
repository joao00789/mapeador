package com.mapeador.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import rikka.shizuku.Shizuku;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int SHIZUKU_REQUEST_CODE = 100;
    private static final String PREFS = "mapper_preferences";
    private static final String LIBRARY = "library";
    private static final String LAST_APP = "last_app";
    private final List<String> packageNames = new ArrayList<>();
    private LinearLayout libraryContainer;
    private SharedPreferences preferences;
    private Button overlayPermissionButton;
    private Button shizukuButton;
    private final Shizuku.OnRequestPermissionResultListener permissionResultListener =
            (requestCode, grantResult) -> {
                if (requestCode != SHIZUKU_REQUEST_CODE) return;
                Toast.makeText(this,
                        grantResult == PackageManager.PERMISSION_GRANTED
                                ? "Permissão Shizuku concedida."
                                : "Permissão Shizuku negada.",
                        Toast.LENGTH_SHORT).show();
                showSettings();
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        Shizuku.addRequestPermissionResultListener(permissionResultListener);
        loadLibrary();
        showLibrary();
        if (preferences.getBoolean("auto_open_last_app", false)) {
            String lastApp = preferences.getString(LAST_APP, null);
            if (lastApp != null && packageNames.contains(lastApp)) launchApp(lastApp);
        }
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionResultListener);
        super.onDestroy();
    }

    private void loadLibrary() {
        Set<String> saved = preferences.getStringSet(LIBRARY, Collections.emptySet());
        packageNames.clear();
        packageNames.addAll(saved);
    }

    private void saveLibrary() {
        preferences.edit().putStringSet(LIBRARY, new LinkedHashSet<>(packageNames)).apply();
    }

    private void showLibrary() {
        LinearLayout root = createColumn();
        root.setPadding(24, 28, 24, 24);

        TextView title = text("Mapeador", 26);
        root.addView(title);
        TextView subtitle = text("Sua biblioteca de apps e jogos", 16);
        root.addView(subtitle);

        Button addButton = button("Adicionar app ou jogo");
        addButton.setOnClickListener(view -> showAppPicker());
        root.addView(addButton);

        Button settingsButton = button("Configurações do mapeador");
        settingsButton.setOnClickListener(view -> showSettings());
        root.addView(settingsButton);

        libraryContainer = createColumn();
        root.addView(libraryContainer);
        refreshLibrary();
        showScrollable(root);
    }

    private void refreshLibrary() {
        if (libraryContainer == null) return;
        libraryContainer.removeAllViews();
        if (packageNames.isEmpty()) {
            libraryContainer.addView(text("Nenhum app adicionado ainda.", 16));
            return;
        }

        for (String packageName : new ArrayList<>(packageNames)) {
            String label = getAppLabel(packageName);
            Button launchButton = button(label + "  ·  Abrir");
            launchButton.setOnClickListener(view -> launchApp(packageName));
            launchButton.setOnLongClickListener(view -> {
                new AlertDialog.Builder(this)
                        .setTitle("Remover da biblioteca?")
                        .setMessage(label)
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Remover", (dialog, which) -> {
                            packageNames.remove(packageName);
                            saveLibrary();
                            refreshLibrary();
                        })
                        .show();
                return true;
            });
            libraryContainer.addView(launchButton);
        }
        libraryContainer.addView(text("Dica: pressione um item para removê-lo.", 14));
    }

    private void showAppPicker() {
        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager packageManager = getPackageManager();
        List<ResolveInfo> available = packageManager.queryIntentActivities(launcherIntent, 0);
        available.sort(Comparator.comparing(info ->
                info.loadLabel(packageManager).toString().toLowerCase()));

        List<String> labels = new ArrayList<>();
        List<String> packages = new ArrayList<>();
        Set<String> seenPackages = new HashSet<>();
        for (ResolveInfo info : available) {
            String packageName = info.activityInfo.packageName;
            if (packageName.equals(getPackageName()) || !seenPackages.add(packageName)) continue;
            packages.add(packageName);
            labels.add(info.loadLabel(packageManager).toString());
        }

        if (labels.isEmpty()) {
            Toast.makeText(this, "Nenhum app compatível foi encontrado.", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Adicionar à biblioteca")
                .setItems(labels.toArray(new String[0]), (dialog, index) -> {
                    String selectedPackage = packages.get(index);
                    if (!packageNames.contains(selectedPackage)) {
                        packageNames.add(selectedPackage);
                        saveLibrary();
                        refreshLibrary();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void launchApp(String packageName) {
        Intent launchIntent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launchIntent == null) {
            Toast.makeText(this, "Este app não está disponível para abrir.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            preferences.edit().putString(LAST_APP, packageName).apply();
            startActivity(launchIntent);
        } catch (SecurityException exception) {
            Toast.makeText(this, "O Android não permitiu abrir este app.", Toast.LENGTH_SHORT).show();
        }
    }

    private String getAppLabel(String packageName) {
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException exception) {
            return packageName;
        }
    }

    private void showSettings() {
        LinearLayout root = createColumn();
        root.setPadding(24, 28, 24, 24);
        root.addView(text("Configurações", 26));
        root.addView(text("Ajustes salvos localmente para cada sessão.", 15));

        addSlider(root, "Sensibilidade X", "sensitivity_x", 100, 50);
        addSlider(root, "Sensibilidade Y", "sensitivity_y", 100, 50);
        addSlider(root, "Aceleração", "acceleration", 100, 0);

        Button suspendButton = button("");
        boolean suspended = preferences.getBoolean("mouse_suspended", false);
        updateToggleLabel(suspendButton, "Mouse suspenso", suspended);
        suspendButton.setOnClickListener(view -> {
            boolean next = !preferences.getBoolean("mouse_suspended", false);
            preferences.edit().putBoolean("mouse_suspended", next).apply();
            updateToggleLabel(suspendButton, "Mouse suspenso", next);
        });
        root.addView(suspendButton);

        Button captureButton = button("");
        boolean capture = preferences.getBoolean("capture_enabled", false);
        updateToggleLabel(captureButton, "Captura", capture);
        captureButton.setOnClickListener(view -> {
            boolean next = !preferences.getBoolean("capture_enabled", false);
            preferences.edit().putBoolean("capture_enabled", next).apply();
            updateToggleLabel(captureButton, "Captura", next);
        });
        root.addView(captureButton);

        Button autoOpenButton = button("");
        boolean autoOpen = preferences.getBoolean("auto_open_last_app", false);
        updateToggleLabel(autoOpenButton, "Abrir último app ao iniciar", autoOpen);
        autoOpenButton.setOnClickListener(view -> {
            boolean next = !preferences.getBoolean("auto_open_last_app", false);
            preferences.edit().putBoolean("auto_open_last_app", next).apply();
            updateToggleLabel(autoOpenButton, "Abrir último app ao iniciar", next);
        });
        root.addView(autoOpenButton);

        overlayPermissionButton = button(
                Settings.canDrawOverlays(this)
                        ? "Permissão de sobreposição: concedida"
                        : "Permitir sobreposição");
        overlayPermissionButton.setOnClickListener(view -> {
            if (!Settings.canDrawOverlays(this)) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } else {
                Toast.makeText(this, "A permissão de sobreposição já está ativa.",
                        Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(overlayPermissionButton);

        Button floatingPanelButton = button("Ativar painel flutuante");
        floatingPanelButton.setOnClickListener(view -> startFloatingPanel());
        root.addView(floatingPanelButton);

        Button stopFloatingPanelButton = button("Desativar painel flutuante");
        stopFloatingPanelButton.setOnClickListener(view ->
                stopService(new Intent(this, FloatingPanelService.class)));
        root.addView(stopFloatingPanelButton);

        shizukuButton = button(shizukuStatus());
        shizukuButton.setOnClickListener(view -> requestShizukuPermission());
        root.addView(shizukuButton);

        root.addView(text(
                "O painel flutuante mostra controles e preferências. A permissão Shizuku "
                        + "é solicitada ao usuário; esta versão não usa acesso privilegiado "
                        + "para injetar toques ou teclas em outros apps.",
                14));

        Button backButton = button("Voltar à biblioteca");
        backButton.setOnClickListener(view -> showLibrary());
        root.addView(backButton);
        showScrollable(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (overlayPermissionButton != null) {
            overlayPermissionButton.setText(Settings.canDrawOverlays(this)
                    ? "Permissão de sobreposição: concedida"
                    : "Permitir sobreposição");
        }
        if (shizukuButton != null) shizukuButton.setText(shizukuStatus());
    }

    private void startFloatingPanel() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Conceda primeiro a permissão de sobreposição.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, FloatingPanelService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        Toast.makeText(this, "Painel flutuante ativado.", Toast.LENGTH_SHORT).show();
    }

    private void requestShizukuPermission() {
        if (!Shizuku.pingBinder()) {
            new AlertDialog.Builder(this)
                    .setTitle("Shizuku não está ativo")
                    .setMessage("Instale e inicie o Shizuku. Em dispositivos sem root, "
                            + "ele precisa ser iniciado pelo usuário após reiniciar.")
                    .setNegativeButton("Fechar", null)
                    .setPositiveButton("Abrir página oficial", (dialog, which) ->
                            startActivity(new Intent(Intent.ACTION_VIEW,
                                    Uri.parse("https://shizuku.rikka.app/download/"))))
                    .show();
            return;
        }

        if (Shizuku.isPreV11()) {
            Toast.makeText(this, "Atualize o Shizuku para a versão 11 ou superior.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Permissão Shizuku já concedida.", Toast.LENGTH_SHORT).show();
        } else {
            Shizuku.requestPermission(SHIZUKU_REQUEST_CODE);
        }
    }

    private String shizukuStatus() {
        if (!Shizuku.pingBinder()) return "Conectar ao Shizuku";
        if (Shizuku.isPreV11()) return "Atualize o Shizuku";
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            return "Shizuku conectado · permissão concedida";
        }
        return "Shizuku conectado · solicitar permissão";
    }

    private void addSlider(LinearLayout parent, String label, String key, int max, int defaultValue) {
        TextView valueLabel = text("", 16);
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(max);
        seekBar.setProgress(preferences.getInt(key, defaultValue));
        updateSliderLabel(valueLabel, label, seekBar.getProgress());
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                updateSliderLabel(valueLabel, label, progress);
                preferences.edit().putInt(key, progress).apply();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        parent.addView(valueLabel);
        parent.addView(seekBar);
    }

    private void updateSliderLabel(TextView label, String title, int progress) {
        label.setText(title + ": " + (progress / 10.0f));
    }

    private void updateToggleLabel(Button button, String title, boolean enabled) {
        button.setText(title + ": " + (enabled ? "ativado" : "desativado"));
    }

    private LinearLayout createColumn() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.TOP);
        return column;
    }

    private void showScrollable(View content) {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.addView(content);
        setContentView(scrollView);
    }

    private TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setPadding(0, 10, 0, 10);
        return view;
    }

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        return button;
    }
}
