package com.ion.batterymonitor;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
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
    private PairingSession pairing;
    private static final String LAN="android.permission.ACCESS_LOCAL_NETWORK";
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
        controls = card(page, "Read-only access", "ION requests access when you pair or take a snapshot. Regular monitoring runs separately.");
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
        while (controls.getChildCount() > 1) controls.removeViewAt(1);
        if(Build.VERSION.SDK_INT>=30 && pairing!=null){
            controls.addView(button("Cancel pairing",false,v->{if(pairing!=null)pairing.finish("Pairing cancelled.");}));
            return;
        }
        controls.addView(button(source.label + "  ▾", false, v ->
                new MinimalStyle.Builder(this).setTitle("Read using")
                        .setSingleChoiceItems(new String[]{"Shizuku","Wireless ADB","Root"},source.ordinal(),(d,i)->{
                            d.dismiss();
                            if (source == Source.values()[i]) return;
                            source = Source.values()[i];
                            baseline = null;
                            results.removeAllViews();
                            message("");
                            showControls();
                        }).setNegativeButton(android.R.string.cancel,null).show()));
        if (source == Source.WIRELESS) {
            if (Build.VERSION.SDK_INT < 30) {
                controls.addView(text("Wireless ADB requires Android 11 or later.", 14, false));
                return;
            }
            controls.addView(button("Pair this phone",false,v->beginPairing()));
            controls.addView(button("Manual pairing",false,v->pairDialog()));
            port = input("Connection port (auto)", 5, false);
            controls.addView(port);
        } else {
            controls.addView(text(source == Source.ROOT
                    ? "Allow root to read battery stats and kernel wakeups."
                    : "Start Shizuku and allow ION to read battery stats.", 14, false));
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

    private void beginPairing(){
        if(Build.VERSION.SDK_INT<30||pairing!=null||source!=Source.WIRELESS||worker!=null)return;
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},41);return;
        }
        if(Build.VERSION.SDK_INT>=37 && checkSelfPermission(LAN)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{LAN},42);return;
        }
        pairing=new PairingSession(this,note->{
            pairing=null;
            if(!isFinishing()&&!isDestroyed()){showControls();message(note);}
        });
        showControls();
        message("Choose Wireless debugging → Pair device with pairing code. Reply to ION’s notification.");
        pairing.start();
        if(pairing!=null)try{startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}
        catch(RuntimeException missing){message("Open Wireless debugging in Developer options.");}
    }

    @Override public void onRequestPermissionsResult(int request,String[] names,int[] grants){
        super.onRequestPermissionsResult(request,names,grants);
        if(request!=41&&request!=42)return;
        if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)beginPairing();
        else message("Use manual pairing in split screen.");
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
        new MinimalStyle.Builder(this).setTitle("Manual pairing").setMessage("Keep Android’s pairing dialog open in split screen.").setView(fields)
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
        if (selected == Source.WIRELESS && number < 0 && port.length()!=0) {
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
                        case WIRELESS:
                            int connection=number>0?number:WirelessAdbDiscovery.readCurrentPort();
                            if(connection<0)connection=WirelessAdbDiscovery.findPort(context,
                                    Thread.currentThread()::isInterrupted,ignored->{},candidate->candidate>1024);
                            data=WirelessProbe.readLocal(context,connection);
                            break;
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
        if(Build.VERSION.SDK_INT>=30&&pairing!=null)pairing.finish("Pairing cancelled.");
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
