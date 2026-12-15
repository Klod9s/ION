package com.ion.batterymonitor;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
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
    private final Handler main = new Handler(Looper.getMainLooper());
    private MinimalStyle.Palette colors;
    private LinearLayout page, controls, results;
    private TextView status;
    private Thread worker;
    private BatteryReport baseline;
    private String baselineTime;
    private int generation;

    @Override public void onCreate(Bundle state) {
        MinimalStyle.apply(this);
        super.onCreate(state);
        if(!AccessMode.root(this)){finish();return;}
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
        controls = card(page, "Read-only access", "Root is requested only when you explicitly read a snapshot. Regular monitoring runs separately.");
        status = text("", 13, false);
        status.setVisibility(View.GONE);
        page.addView(status);
        results = column();
        page.addView(results);
        showControls();
        setContentView(scroll);
        MinimalStyle.systemBars(this);
        scroll.requestApplyInsets();
    }

    private void showControls() {
        controls.addView(text("Root · Read-only diagnostics",14,false));
        controls.addView(button("Read snapshot",true,v->snapshot()));
    }

    @Override protected void onResume(){
        super.onResume();
        if(!AccessMode.root(this)){cancel();finish();}
    }

    private void snapshot() {
        if(!AccessMode.root(this)){finish();return;}
        run("Reading via Root…","Root","No snapshot. Check superuser authorization and device support.",
                ()->BatteryReport.parse(ProbeCommand.read(),true));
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
        main.postDelayed(()->complete(ticket,"Request timed out. Check access and try again.",null), 30000);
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
        LinearLayout summary = card(results, "Android battery estimates", "Android tracks its own time period independently of ION sessions. App and component totals overlap.");
        if (Double.isFinite(r.totalMah)) summary.addView(text(format(r.totalMah,"%.1f mAh"),32,true));
        if (r.since > 0) row(summary,"Since",DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(r.since)));
        if (Double.isFinite(r.batteryMs)) row(summary,"On battery",minutes(r.batteryMs));
        if (Double.isFinite(r.offMs)) row(summary,"Screen off",minutes(r.offMs));
        if (Double.isFinite(r.offAwakeMs)) {
            row(summary,"Awake with screen off",minutes(r.offAwakeMs));
            if(r.offMs>0)row(summary,"Estimated suspend while off",format(100*(r.offMs-r.offAwakeMs)/r.offMs,"%.1f%%"));
        }
        if (baseline != null) {
            if (r.comparable(baseline)) {
                LinearLayout change = card(results, "Since " + baselineTime, "Only apps present in both snapshots with a positive change are shown.");
                row(change,"Estimated change",format(r.totalMah-baseline.totalMah,"%.2f mAh"));
                row(change,"Additional battery time",minutes(r.batteryMs-baseline.batteryMs));
                row(change,"Estimated average drain",format(r.averageCurrentSince(baseline),"%.1f mA"));
                ranked(change,r,r.changes(baseline),true,false);
                Map<String,Double> components=r.componentChanges(baseline);
                if(!components.isEmpty())ranked(card(results,"Component changes","Only positive increases of matching components. App and component estimates overlap."),r,components,false,false);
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
        LinearLayout apps = card(results,"Estimated app drain by UID","Android BatteryStats estimates over the shown system window. Shared UIDs remain grouped. This is not exclusive measured energy or the selected ION session.");
        ranked(apps,r,r.apps,true,false);
        if (!r.components.isEmpty()) ranked(card(results,"Device components"),r,r.components,false,false);
        for (String supply:new String[]{"battery","bms","usb"}) {
            LinearLayout sensor = null;
            for (Map.Entry<String,Double> reading:r.sensors.entrySet()) {
                if (!reading.getKey().startsWith(supply+".")) continue;
                if (sensor == null) sensor = card(results,supply.toUpperCase(Locale.ROOT)+" readings",
                        "Driver units and polarity vary. USB limits describe driver settings. These readings never change calibration or charging.");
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
            LinearLayout wakes = card(results,"Kernel wakeups","These counts may span the entire boot. They do not measure battery drain.");
            ranked(wakes,r,r.wakes,false,true);
        }
    }

    private void renderBaseline(BatteryReport r, String time) {
        results.removeAllViews();
        LinearLayout saved = card(results,"Baseline · " + time);
        saved.addView(text("Use your phone unplugged, then read again. Closing or rotating clears the baseline.",14,false));
        saved.addView(button("Clear baseline",false,v->{ baseline = null; render(r,time); }));
    }

    private void ranked(LinearLayout box, BatteryReport report, Map<String,Double> values, boolean uid, boolean counts) {
        if (values.isEmpty()) box.addView(text("No entries available",14,false));
        for (String key:BatteryReport.ranked(values))
            row(box,uid ? report.label(key) : key,format(values.get(key),counts ? "%.0f" : "%.2f mAh"),uid);
    }

    private String minutes(double ms) { return ReadingFormat.time(ms); }
    private String format(double n,String pattern) { return String.format(Locale.getDefault(),pattern,n); }
    private void message(String value) { status.setText(value); status.setVisibility(value.isEmpty()?View.GONE:View.VISIBLE); }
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
    private LinearLayout card(LinearLayout parent,String title) { return card(parent,title,null); }
    private LinearLayout card(LinearLayout parent,String title,String help) {
        LinearLayout box = column();
        box.setBackground(MinimalStyle.card(this));
        box.setPadding(dp(14),dp(10),dp(14),dp(12));
        box.addView(MinimalStyle.heading(this,title,help));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.topMargin = dp(8);
        parent.addView(box,params);
        return box;
    }
    private void row(LinearLayout box,String label,String value) {row(box,label,value,false);}
    private void row(LinearLayout box,String label,String value,boolean app) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView name=text(label,13,false);
        if(app){AppIcons.add(line,label,name);line.setMinimumHeight(dp(44));}
        line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView metric = text(value,14,true);
        metric.setGravity(Gravity.END);
        line.addView(metric,new LinearLayout.LayoutParams(0,-2,0.72f));
        box.addView(line);
    }
}
