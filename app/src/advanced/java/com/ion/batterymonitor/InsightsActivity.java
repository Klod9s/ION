package com.ion.batterymonitor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;

/** Private, foreground-only UI. No transport lives in the battery sampler. */
public final class InsightsActivity extends Activity {
    private enum Source {
        SHIZUKU("Shizuku"), WIRELESS("Wireless ADB"), ROOT("Root");
        final String label;
        Source(String label) { this.label = label; }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private MinimalStyle.Palette colors;
    private LinearLayout page, controls, results;
    private TextView status;
    private EditText port;
    private Source source = Source.SHIZUKU;
    private Thread worker;
    private BatteryReport baseline;
    private String baselineTime;
    private int generation;

    @Override public void onCreate(Bundle state) {
        MinimalStyle.apply(this);
        super.onCreate(state);
        colors = MinimalStyle.palette(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(MinimalStyle.page(this));
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        page = column();
        page.setPadding(dp(14), dp(10), dp(14), dp(24));
        scroll.addView(page);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button(getString(R.string.analysis_back_glyph), false, v -> finish());
        back.setContentDescription("Back");
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = text("Battery insights", 21, true);
        title.setPadding(dp(12), 0, 0, 0);
        header.addView(title);
        page.addView(header);
        controls = card(page, "ACCESS");
        status = text("Read-only snapshots. Your regular monitoring continues independently.", 13, false);
        page.addView(status);
        results = column();
        page.addView(results);
        showControls();
        setContentView(scroll);
        MinimalStyle.systemBars(this);
        scroll.requestApplyInsets();
    }

    private void showControls() {
        while (controls.getChildCount() > 1) controls.removeViewAt(1);
        controls.addView(button("Source  ·  " + source.label + "  ▾", false, v ->
                new MinimalStyle.Builder(this).setTitle("Read using")
                        .setSingleChoiceItems(new String[]{"Shizuku","Wireless ADB","Root"},source.ordinal(),(d,i)->{
                            d.dismiss();
                            if (source == Source.values()[i]) return;
                            source = Source.values()[i];
                            baseline = null;
                            results.removeAllViews();
                            message("Access is requested only when you start a read or pair.");
                            showControls();
                        }).setNegativeButton(android.R.string.cancel,null).show()));
        if (source == Source.WIRELESS) {
            if (Build.VERSION.SDK_INT < 30) {
                controls.addView(text("Wireless ADB requires Android 11 or later.", 14, false));
                return;
            }
            controls.addView(text("In split screen, open Developer options → Wireless debugging. "
                    + "Pair once with the code dialog. Then use the port on the main Wireless debugging screen to read.", 13, false));
            controls.addView(button("Developer options",false,v->{
                try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
                catch (RuntimeException e) { message("Open Developer options in Settings."); }
            }));
            controls.addView(button("Pair this phone",false,v->pairDialog()));
            port = input("Connection port", 5, false);
            controls.addView(port);
        } else {
            controls.addView(text(source == Source.ROOT
                    ? "Approve the superuser prompt to read battery stats, gauge data and available kernel wakeup counts."
                    : "Start Shizuku and allow ION to read system battery stats and available gauge data.", 14, false));
        }
        controls.addView(button("Read snapshot",true,v->snapshot()));
        if (source == Source.WIRELESS) {
            controls.addView(button("Forget local pairing key",false,v->
                    new MinimalStyle.Builder(this).destructive().setTitle("Forget pairing?")
                            .setMessage("Delete the local key. Also remove ION from Paired devices in Wireless debugging.")
                            .setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton("Forget",(d,w)->forget()).show()));
        }
    }

    private void forget() {
        Context context = getApplicationContext();
        run("Removing key…", "Local key removed. Pair again before reading.",
                "Unable to remove the key. Remove ION from Wireless debugging and restart ION.",
                ()->{ WirelessProbe.forget(context); return null; });
    }

    private EditText input(String hint, int length, boolean secret) {
        EditText field = new EditText(this);
        MinimalStyle.input(field);
        field.setHint(hint);
        field.setContentDescription(hint);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | (secret ? InputType.TYPE_NUMBER_VARIATION_PASSWORD : 0));
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setSaveEnabled(false);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        return field;
    }

    private void pairDialog() {
        LinearLayout fields = column();
        fields.setPadding(dp(20),dp(8),dp(20),dp(8));
        EditText pairPort = input("Pairing port",5,false), code = input("Six-digit pairing code",6,true);
        fields.addView(pairPort);
        fields.addView(code);
        new MinimalStyle.Builder(this).setTitle("Pair this phone").setView(fields)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton("Pair",(d,w)->{
                    int number = WirelessProbe.port(pairPort.getText().toString());
                    String digits = code.getText().toString();
                    code.getText().clear();
                    if (number < 0 || !WirelessProbe.validCode(digits)) {
                        message("Enter a valid pairing port and a six-digit code.");
                        return;
                    }
                    Context context = getApplicationContext();
                    run("Pairing…","Paired. Enter the connection port to read.",
                            "Pairing failed. Keep the code dialog open in split screen and use a fresh code.",
                            ()->{ WirelessProbe.pairLocal(context,number,digits); return null; });
                }).show();
    }

    private void snapshot() {
        Source selected = source;
        int number = selected == Source.WIRELESS ? WirelessProbe.port(port.getText().toString()) : -1;
        if (selected == Source.WIRELESS && number < 0) {
            message("Enter the connection port from Wireless debugging.");
            return;
        }
        Context context = getApplicationContext();
        String failure = selected == Source.ROOT ? "Check root authorization and device support."
                : selected == Source.WIRELESS ? "Check pairing and the current connection port."
                : "Check that Shizuku is running and ION has permission.";
        run("Reading via " + selected.label + "…", selected.label,
                "No snapshot. " + failure, ()->{
                    String data;
                    switch (selected) {
                        case SHIZUKU: data = ShizukuAccess.read(context.getPackageName()); break;
                        case WIRELESS: data = WirelessProbe.readLocal(context, number); break;
                        case ROOT: data = ProbeCommand.read(true); break;
                        default: throw new IllegalStateException();
                    }
                    return BatteryReport.parse(data, selected == Source.ROOT);
                });
    }

    private void run(String busy, String success, String failure, Callable<BatteryReport> operation) {
        if (worker != null) return;
        results.removeAllViews();
        message(busy);
        for (int i=1; i<controls.getChildCount(); i++) controls.getChildAt(i).setEnabled(false);
        int ticket = ++generation;
        worker = new Thread(()->{
            try {
                BatteryReport report = operation.call();
                main.post(()->complete(ticket,success,report));
            } catch (Exception | LinkageError error) {
                main.post(()->complete(ticket,failure,null));
            }
        }, "IonSnapshot");
        main.postDelayed(()->complete(ticket,"Request timed out. Check access and try again.",null), 55000);
        worker.start();
    }

    private void complete(int ticket, String note, BatteryReport report) {
        if (ticket != generation || isFinishing() || isDestroyed()) return;
        cancel();
        for (int i=1; i<controls.getChildCount(); i++) controls.getChildAt(i).setEnabled(true);
        if (report == null) { message(note); return; }
        String time = DateFormat.getTimeInstance().format(new Date());
        message(note + (report.root ? " · root" : " · shell") + " · " + time);
        render(report, time);
    }

    private void cancel() {
        generation++;
        main.removeCallbacksAndMessages(null);
        if (worker != null) worker.interrupt();
        worker = null;
    }

    @Override protected void onDestroy() {
        cancel();
        super.onDestroy();
    }

    private void render(BatteryReport r, String time) {
        results.removeAllViews();
        LinearLayout summary = card(results, "ANDROID BATTERY STATS");
        if (Double.isFinite(r.totalMah)) summary.addView(text(format(r.totalMah,"%.1f mAh"),32,true));
        summary.addView(text("Estimates for Android’s battery statistics window. App and component totals overlap. This window is independent of ION sessions.",13,false));
        if (r.since > 0) row(summary,"Since",DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(r.since)));
        if (Double.isFinite(r.batteryMs)) row(summary,"On battery",minutes(r.batteryMs));
        if (Double.isFinite(r.offMs)) row(summary,"Screen off",minutes(r.offMs));
        if (Double.isFinite(r.offAwakeMs)) row(summary,"Awake with screen off",minutes(r.offAwakeMs));
        if (baseline != null) {
            if (r.comparable(baseline)) {
                LinearLayout change = card(results, "SINCE " + baselineTime);
                row(change,"Estimated change",format(r.totalMah-baseline.totalMah,"%.2f mAh"));
                ranked(change,r,r.changes(baseline),true,false);
                change.addView(text("Only UIDs present in both snapshots with a positive change are shown.",12,false));
            } else {
                summary.addView(text("Comparison unavailable. The window changed, totals fell or no battery time elapsed.",13,false));
            }
        }
        if (r.since > 0 && Double.isFinite(r.totalMah) && Double.isFinite(r.batteryMs)) {
            summary.addView(button("Use as baseline",false,v->{
                baseline = r;
                baselineTime = time;
                renderBaseline(r,time);
            }));
            if (baseline != null) summary.addView(button("Clear baseline",false,v->{
                baseline = null;
                render(r,time);
            }));
        }
        LinearLayout apps = card(results,"ESTIMATED APP DRAIN");
        ranked(apps,r,r.apps,true,false);
        if (!r.components.isEmpty()) ranked(card(results,"DEVICE COMPONENTS"),r,r.components,false,false);
        for (String supply:new String[]{"battery","bms","usb"}) {
            LinearLayout sensor = null;
            for (Map.Entry<String,Double> reading:r.sensors.entrySet()) {
                if (!reading.getKey().startsWith(supply+".")) continue;
                if (sensor == null) sensor = card(results,supply.toUpperCase(Locale.ROOT)+" · DRIVER READINGS");
                String name = reading.getKey().substring(supply.length()+1);
                String unit = name.startsWith("voltage") ? "%.3f V" : name.contains("current") ? "%.1f mA"
                        : name.equals("temp") ? "%.1f °C" : name.equals("cycle_count") ? "%.0f" : "%.0f mAh";
                row(sensor,name.replace('_',' '),format(reading.getValue(),unit));
            }
            Double full = r.sensors.get(supply+".charge_full");
            Double design = r.sensors.get(supply+".charge_full_design");
            if (sensor != null && full != null && design != null && full/design >= .2 && full/design <= 1.3)
                row(sensor,"Full / design",format(100*full/design,"%.1f%%"));
        }
        if (r.root) {
            LinearLayout wakes = card(results,"KERNEL WAKEUP COUNTS");
            ranked(wakes,r,r.wakes,false,true);
            wakes.addView(text("Available kernel counters may span this boot. They do not measure battery drain.",12,false));
        }
        results.addView(text("Missing fields are omitted. Driver units and polarity can vary. USB limits describe the driver configuration. These readings never change ION calibration or charging.",13,false));
    }

    private void renderBaseline(BatteryReport r, String time) {
        results.removeAllViews();
        LinearLayout saved = card(results,"BASELINE · " + time);
        saved.addView(text("Switch to another app and use your phone on battery. Return here and read again. Closing or rotating this page clears the baseline.",14,false));
        saved.addView(button("Clear baseline",false,v->{ baseline = null; render(r,time); }));
    }

    private void ranked(LinearLayout box, BatteryReport report, Map<String,Double> values, boolean uid, boolean counts) {
        if (values.isEmpty()) box.addView(text("No entries available",14,false));
        for (String key:BatteryReport.ranked(values))
            row(box,uid ? report.label(key) : key,format(values.get(key),counts ? "%.0f" : "%.2f mAh"));
    }

    private String minutes(double ms) { return format(ms/60000,"%.1f min"); }
    private String format(double n,String pattern) { return String.format(Locale.getDefault(),pattern,n); }
    private void message(String value) { status.setText(value); }
    private int dp(int value) { return MinimalStyle.dp(this,value); }
    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }
    private TextView text(String value,int size,boolean strong) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(strong ? colors.fg : colors.muted);
        if (strong) view.setTypeface(null, Typeface.BOLD);
        view.setPadding(0,dp(5),0,dp(5));
        return view;
    }
    private Button button(String label,boolean primary,View.OnClickListener action) {
        Button button = new Button(this);
        MinimalStyle.button(button,primary,false);
        button.setText(label);
        button.setOnClickListener(action);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.topMargin = dp(6);
        button.setLayoutParams(params);
        return button;
    }
    private LinearLayout card(LinearLayout parent,String title) {
        LinearLayout box = column();
        box.setBackground(MinimalStyle.card(this));
        box.setPadding(dp(14),dp(10),dp(14),dp(12));
        box.addView(text(title,12,true));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.topMargin = dp(8);
        parent.addView(box,params);
        return box;
    }
    private void row(LinearLayout box,String label,String value) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(text(label,13,false),new LinearLayout.LayoutParams(0,-2,1));
        TextView metric = text(value,14,true);
        metric.setGravity(Gravity.END);
        line.addView(metric,new LinearLayout.LayoutParams(0,-2,0.72f));
        box.addView(line);
    }
}
