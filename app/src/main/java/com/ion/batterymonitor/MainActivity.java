package com.ion.batterymonitor;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.ion.batterymonitor.telemetry.BatteryReader;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.telemetry.CurrentCalibration;
import java.util.Locale;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class MainActivity extends Activity {
    private static final int BG = 0xff141414, CARD = 0xff202020, AMBER = 0xffffbf50, MUTED = 0xffaaaaaa;
    private ScheduledThreadPoolExecutor worker;
    private BatteryReader reader;
    private int generation;
    private TextView percent, state, current, watts, voltage, temp, diagnostics;
    private Button unitButton;
    private CurrentCalibration.Unit selected = CurrentCalibration.Unit.AUTO;
    private LinearLayout content;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        worker = new ScheduledThreadPoolExecutor(1);
        worker.setRemoveOnCancelPolicy(true);
        selected = getSavedUnit();
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        content.setPadding(dp(20),dp(20),dp(20),dp(20));
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 35) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                content.setPadding(dp(20)+bars.left,dp(20)+bars.top,dp(20)+bars.right,dp(20)+bars.bottom);
            }
            return insets;
        });
        setContentView(scroll);
        // Older Android already fits content inside the system bars; API 35+ enforces edge-to-edge.
        if (android.os.Build.VERSION.SDK_INT >= 35) scroll.requestApplyInsets();
        TextView title = text("ION", 28, AMBER); title.setTypeface(null, Typeface.BOLD); content.addView(title);
        content.addView(text("Battery monitor · Standard", 14, MUTED));
        LinearLayout hero = card(); percent = text("—", 48, Color.WHITE); hero.addView(percent);
        this.state = text("Reading battery…",16,MUTED); hero.addView(this.state);
        current = metric("Current"); watts = metric("Battery-side power"); voltage = metric("Voltage"); temp = metric("Temperature");
        LinearLayout details = card(); details.addView(text("Diagnostics",18,Color.WHITE)); diagnostics = text("Waiting for readings…",14,MUTED); details.addView(diagnostics);
        unitButton = new Button(this); unitButton.setAllCaps(false); updateUnitLabel(); details.addView(unitButton);
        unitButton.setOnClickListener(v -> {
            CurrentCalibration.Unit[] choices = {CurrentCalibration.Unit.AUTO, CurrentCalibration.Unit.MICROAMP, CurrentCalibration.Unit.MILLIAMP};
            new android.app.AlertDialog.Builder(this).setTitle("Current unit")
                .setSingleChoiceItems(new String[]{"Automatic", "Microamps (µA)", "Milliamps (mA)"}, selected.ordinal(), (dialog, index) -> {
                    selected = choices[index]; updateUnitLabel();
                    worker.execute(() -> reader.setUnit(choices[index])); dialog.dismiss();
                }).setNegativeButton("Cancel", null).show();
        });
        Button reset = new Button(this); reset.setText("Reset calibration"); reset.setAllCaps(false); details.addView(reset);
        reset.setOnClickListener(v -> new android.app.AlertDialog.Builder(this).setTitle("Reset calibration?").setMessage("Clear inferred units, sign and manual override.").setPositiveButton("Reset", (d,w) -> {
            selected = CurrentCalibration.Unit.AUTO; updateUnitLabel(); worker.execute(() -> reader.reset());
        }).setNegativeButton("Cancel", null).show());
        content.addView(text("Development reader · samples once per second only while visible. No background recording yet.", 13, MUTED));
        worker.execute(() -> reader = new BatteryReader(getApplicationContext()));
    }
    private CurrentCalibration.Unit getSavedUnit() {
        try { return CurrentCalibration.Unit.valueOf(getSharedPreferences("calibration", MODE_PRIVATE).getString("manual", "AUTO")); }
        catch (IllegalArgumentException e) { return CurrentCalibration.Unit.AUTO; }
    }
    private void updateUnitLabel() { unitButton.setText("Unit: " + (selected == CurrentCalibration.Unit.AUTO ? "Automatic" : selected == CurrentCalibration.Unit.MICROAMP ? "µA" : "mA")); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String s, int size, int color) { TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); return t; }
    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(16),dp(14),dp(16),dp(14));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(CARD); bg.setCornerRadius(dp(14)); l.setBackground(bg);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.topMargin=dp(12); content.addView(l,p); return l;
    }
    private TextView metric(String name) { LinearLayout l=card(); l.addView(text(name,14,MUTED)); TextView v=text("—",26,Color.WHITE); l.addView(v); return v; }
    private java.util.concurrent.ScheduledFuture<?> sampling;
    @Override protected void onResume() {
        super.onResume(); final int token = ++generation;
        sampling = worker.scheduleWithFixedDelay(() -> {
            try { BatterySnapshot s = reader.read(); runOnUiThread(() -> { if (token == generation) render(s); }); }
            catch (RuntimeException e) { runOnUiThread(() -> { if (token == generation) showError(); }); }
        },0,1,TimeUnit.SECONDS);
    }
    @Override protected void onPause() { ++generation; if (sampling != null) { sampling.cancel(false); sampling = null; } worker.execute(() -> { if (reader != null) reader.pauseEvidence(); }); super.onPause(); }
    @Override protected void onDestroy() { worker.shutdown(); super.onDestroy(); }
    private static String fmt(double n, String format) { return Double.isFinite(n) ? String.format(Locale.US,format,n) : "Unavailable"; }
    private void render(BatterySnapshot s) {
        percent.setText(fmt(s.percent,"%.0f%%")); state.setText(s.status);
        current.setText(fmt(s.milliamps,"%+.1f mA")); watts.setText(fmt(s.watts,"%+.2f W")); voltage.setText(fmt(s.volts,"%.3f V")); temp.setText(fmt(s.celsius,"%.1f °C"));
        diagnostics.setText("Source: " + s.source + "\nRaw current: " + (CurrentCalibration.valid(s.rawCurrent) ? Long.toString(s.rawCurrent) : "Unavailable") + "\nCharge counter: " + (s.chargeUah == CurrentCalibration.MISSING ? "Unavailable" : s.chargeUah + " µAh") + "\nCalibration: " + s.calibration + "\nNegative = discharging; positive = charging.");
    }
    private void showError() { percent.setText("—"); state.setText("Battery reading unavailable"); current.setText("—"); watts.setText("—"); voltage.setText("—"); temp.setText("—"); diagnostics.setText("Unable to read battery data. Retrying while visible."); }
}
