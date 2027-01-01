package com.ion.batterymonitor;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import static com.ion.batterymonitor.ReadingFormat.time;
import android.widget.ScrollView;
import android.widget.TextView;
import com.ion.batterymonitor.monitoring.BatteryUsage;
import com.ion.batterymonitor.monitoring.DrainSummary;
import com.ion.batterymonitor.monitoring.UsageTrends;
import com.ion.batterymonitor.monitoring.ChargeWear;
import com.ion.batterymonitor.monitoring.MonitoringEngine;
import com.ion.batterymonitor.monitoring.SessionSummary;
import java.util.Locale;

/** On-demand views. Selecting a range or reordering apps reuses the same report. */
public final class BatteryUsageActivity extends Activity {
    private static final String APPS="apps", UID="session", DAY="day";
    private MinimalStyle.Palette palette;
    private LinearLayout body;
    private MonitoringEngine engine;
    private int generation, range;
    private boolean apps;
    private ImageButton refresh;

    static void openApps(Activity host, SessionSummary session, boolean day) {
        Intent intent=new Intent(host,BatteryUsageActivity.class).putExtra(APPS,true).putExtra(DAY,day);
        if(session!=null) intent.putExtra(UID,session.uid);
        host.startActivity(intent);
    }

    @Override protected void onCreate(Bundle saved) {
        MinimalStyle.apply(this);
        super.onCreate(saved);
        palette=MinimalStyle.palette(this);
        engine=MonitoringEngine.get(this);
        apps=getIntent().getBooleanExtra(APPS,false);
        if(saved!=null) { range=saved.getInt("range"); }
        LinearLayout root=column();
        root.setBackground(MinimalStyle.page(this));
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
                return insets;
            });
        }
        LinearLayout head=line();
        head.setPadding(dp(10),dp(6),dp(10),dp(6));
        head.addView(MinimalStyle.icon(this,R.drawable.ic_back_chevron,"Back",v->finish()));
        TextView title=text(apps?"App usage":"Battery usage",20,true);
        title.setPadding(dp(12),0,dp(4),0);
        head.addView(title,weight(1));
        refresh=MinimalStyle.icon(this,R.drawable.ic_action_refresh,"Refresh",v->load());
        if(!apps)head.addView(refresh);
        root.addView(head);
        ScrollView scroll=new ScrollView(this);
        body=column();
        body.setPadding(dp(14),0,dp(14),dp(24));
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        MinimalStyle.systemBars(this);
        root.requestApplyInsets();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("range",range);
        super.onSaveInstanceState(state);
    }
    @Override protected void onResume() { super.onResume(); load(); }
    @Override protected void onPause() {
        generation++;
        if(apps) body.removeAllViews();
        super.onPause();
    }
    private boolean valid(int ticket) {
        return ticket==generation && !isFinishing() && !isDestroyed();
    }
    private void load() {
        int ticket=++generation;
        refresh.setEnabled(false);
        body.removeAllViews();
        body.addView(text("Loading…",14,false));
        String uid=getIntent().getStringExtra(UID);
        if(!apps) {
            engine.batteryUsage(HardwareHealth.designFor(this),HardwareHealth.usageEstimate(),report->{
                if(!valid(ticket))return;
                refresh.setEnabled(true);
                body.removeAllViews();
                if(report==null) body.addView(text("Battery usage unavailable",14,false));
                else overview(report);
            });
        } else if(uid!=null) {
            engine.analysis(uid,null,entries->{
                if(!valid(ticket))return;
                if(entries==null || entries.isEmpty()) {
                    refresh.setEnabled(true);
                    body.removeAllViews();
                    body.addView(text("Session unavailable",14,false));
                } else showUnifiedApps(ticket,entries.get(0).summary);
            });
        } else showUnifiedApps(ticket,null);
    }
    private void showUnifiedApps(int ticket,SessionSummary session){
        if(!valid(ticket))return;
        body.removeAllViews();refresh.setEnabled(true);
        SessionAppsPanel panel=new SessionAppsPanel(this,session,getIntent().getBooleanExtra(DAY,false),()->valid(ticket));
        card("Apps",panel::reportInfo).addView(panel);
    }

    private void overview(BatteryUsage report) {
        body.removeAllViews();
        SessionSummary session=report.session;
        String label=session!=null && "Recording".equals(session.state) ? "Current" : "Latest";
        segments(new String[]{label,"24 hours","7 days"},range,index->{ range=index; overview(report); });
        DrainSummary data=range==0 ? report.recent : range==1 ? report.day : report.week;
        String capacity=Double.isFinite(report.capacity)
                ? report.capacitySource+" · "+format(HardwareHealth.cells(this).capacity(report.capacity),"%.0f mAh","—")
                : "Set design capacity in Health or record longer charges or discharges for screen estimates.";
        String period=range==0 && session!=null ? session.label()
                : data.count()+" recorded sessions. Only discharges that started in this period count, including an active session.";
        LinearLayout box=card("Time on battery",()->usageInfo(data,period,capacity));
        if(data.count()>0) {
            LinearLayout totals=line();
            totals.addView(text(time(data.duration()),28,true),weight(1));
            totals.addView(text(format(data.points(),"%.1f%% used","—"),15,false));
            box.addView(totals);
            long on=data.screen(true), off=data.screen(false);
            split(box,on,off,data.duration());
            table(box,"","Screen on","Screen off",false);
            table(box,"Duration",time(on),time(off),true);
            double scale=report.screenScale(data);
            table(box,"Battery used",DrainDisplay.estimatedUse(data.charge(true),scale),
                    DrainDisplay.estimatedUse(data.charge(false),scale),true);
            table(box,"Per hour",DrainDisplay.estimatedRate(report.screenRate(data,true)),
                    DrainDisplay.estimatedRate(report.screenRate(data,false)),true);
            if(data.duration()>on+off)metric(box,"Unknown time",time(data.duration()-on-off));
            double sleepPercent=data.sleepPercent();
            metric(box,"Deep sleep",time(data.sleep())+
                    (Double.isFinite(sleepPercent)?"  ·  "+TimeSplit.percent(sleepPercent):""));
        } else {
            box.addView(text(range==0?"Turn on monitoring while unplugged.":"No discharge sessions in this period.",14,false));
        }

        LinearLayout actions=line();
        if(range==0 && session!=null) {
            LinearLayout.LayoutParams lp=weight(1);
            lp.setMarginEnd(dp(8));
            actions.addView(button("Session analysis",false,v->startActivity(new Intent(this,SessionAnalysisActivity.class).putExtra(SessionAnalysisActivity.FIRST,session.uid))),lp);
        }
        actions.addView(button("Apps · last 24 h",false,v->openApps(this,null,true)),weight(1));
        LinearLayout.LayoutParams actionLayout=new LinearLayout.LayoutParams(-1,-2);
        actionLayout.topMargin=dp(10);
        body.addView(actions,actionLayout);

        LinearLayout forecast=card("Estimated runtime",()->
                "Each row is a separate forecast using the past seven days, regardless of the selected period. A dash means more data is needed.\n\n"
                +"Mixed use needs 30 minutes and a three-point drop. Screen estimates need 15 minutes on or an hour off, with readings covering half the time and at least 0.5% of capacity.\n\n"
                +capacity+"\n\nIf both charge estimates and design capacity are missing, ION can use discharges of at least 30 minutes and 10 points each, with 20 points total.");
        String[] types={"Mixed use","Screen on","Screen off"};
        boolean ready=false;
        for(int i=0;i<types.length;i++) {
            long now=report.remaining(i,false), full=report.remaining(i,true);
            if(now<0 && full<0) continue;
            if(!ready) table(forecast,"",format(report.level,"At %.0f%%","Now"),"At 100%",false);
            ready=true;
            table(forecast,types[i],eta(now),eta(full),true);
        }
        if(!ready) forecast.addView(text("Learning from your discharge sessions…",14,false));

        int ticket=++generation;
        Button trends=button("Battery trends · 28 days",false,v->{
            v.setEnabled(false);
            engine.trends(result->{
                if(!valid(ticket))return;
                v.setEnabled(true);
                if(result==null){android.widget.Toast.makeText(this,"Trends unavailable",android.widget.Toast.LENGTH_SHORT).show();return;}
                showTrends(result);
            });
        });
        addAction(trends);
        if(AccessMode.root(this))body.addView(new RootStatsPanel(this));
    }

    private void addAction(Button action){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(10);
        body.addView(action,lp);
    }

    private void showTrends(UsageTrends trends){
        ScrollView scroll=new ScrollView(this);
        LinearLayout chart=column();
        chart.setPadding(dp(18),dp(8),dp(18),dp(8));
        scroll.addView(chart);
        LinearLayout plots=column();
        chart.addView(plots);
        trendRange(plots,trends,0);
        chart.addView(MinimalStyle.heading(this,"Last 28 days",
                "Tap a bar to read its value. A dash means no reading. A dot means zero. Days and weeks group finished sessions by their local start date. Weekly labels show the first day of each period."
                +"\n\nDrain uses recorded discharge time. Peak temperature includes all modes."
                +"\n\nEquivalent cycles count each 100 percentage points of recorded discharge."
                +"\n\nOvernight idle estimates average current during long unplugged rests at any hour. It needs at least 3 measured screen-off hours, with the screen off at least 90% of the time. Breaks up to 2 minutes can join readings. A dash means there are no qualifying readings yet."
                +"\n\n"+trends.idleSessions()+" idle periods · "+time(trends.idleTime())+" measured"));
        metric(chart,"Equivalent cycles",format(trends.equivalentCycles(),"%.2f","—"));
        metric(chart,"Overnight idle",ReadingFormat.current(trends.idleCurrent()));
        if(trends.idleSessions()==0)chart.addView(text(
                "No long rest measured yet. Leave monitoring on with the phone unplugged and the screen off for at least 3 hours. Check again after waking the screen.",12,false));
        ChargeWear wear=trends.charging();
        if(wear.count()>0){
            chart.addView(MinimalStyle.heading(this,"Charging habits · 28 days",
                    "Every 100 percentage points gained adds one full charge equivalent. The share above 80% uses only the part of each recorded gain above that level. High charge and heat can contribute to aging. These figures describe exposure and cannot measure permanent damage."));
            metric(chart,"Full charge equivalents",format(wear.fullCharges(),"%.2f","—"));
            metric(chart,"Charge added above 80%",format(wear.highShare(),"%.1f%%","—"));
            metric(chart,"Ended above 80%",wear.highFinishes()+" of "+wear.count());
        }
        new MinimalStyle.Builder(this).setTitle("Battery trends").setView(scroll)
                .setPositiveButton(android.R.string.ok,null).show();
    }
    private void trendRange(LinearLayout plots,UsageTrends trends,int selected){
        plots.removeAllViews();
        plots.addView(new ChoiceStrip(this,new String[]{"7 days","4 weeks"},selected,
                index->trendRange(plots,trends,index)));
        plots.addView(new TrendCharts(this,trends,selected==1));
    }

    private static String eta(long min){return min<0 ? "—" : time(min*60000);}
    private static String format(double v,String pattern,String missing){
        return Double.isFinite(v)?String.format(Locale.getDefault(),pattern,v):missing;
    }
    private static String usageInfo(DrainSummary data,String period,String capacity){
        String guide="The bar shows screen-on and screen-off time. Gaps mean the screen state was unknown. The phone can stay awake while the screen is off. Deep sleep counts recorded suspend time with the screen off. Its percentage uses screen-off time and appears only when all of that time is classified.";
        if(data.count()==0)return guide+"\n\n"+capacity;
        return period+"\nAverage drain  "+ReadingFormat.levelRate(data.levelRate())
                +"\n\n"+guide
                +"\n\nThe total uses battery level changes and can exceed 100% across charges. "
                +(Double.isFinite(data.dischargeReference())
                        ?"The columns divide the battery level drop in proportion to the charge recorded in each screen state."
                        :"The columns estimate battery use from measured charge and battery capacity. Missing readings and rounding can make them differ from the total.")
                +" Hourly rates use measured time only. A dash means unavailable."
                +"\n\n"+screenInfo("Screen on",data,true)
                +"\n\n"+screenInfo("Screen off",data,false)
                +(Double.isFinite(data.dischargeReference())?"":"\n\n"+capacity);
    }

    private static String screenInfo(String label,DrainSummary data,boolean on){
        long covered=data.covered(on),duration=data.screen(on);
        return label+"\nMeasured  "+time(covered)+" of "+time(duration)
                +(duration>0?" ("+DrainDisplay.percent(100.0*covered/duration)+")":"")
                +"\nCharge used  "+ReadingFormat.counterChange(data.charge(on))
                +"\nAverage current  "+ReadingFormat.current(data.screenRate(on));
    }

    private void segments(String[] labels,int selected,java.util.function.IntConsumer onSelect) {
        body.addView(new ChoiceStrip(this,labels,selected,onSelect));
    }
    private void split(LinearLayout box,long on,long off,long duration){
        if(duration>0)bar(box,(double)on/duration,(double)off/duration);
    }
    private void bar(LinearLayout box,double a,double b){
        LinearLayout track=line();
        track.setWeightSum(1);
        track.setBackgroundColor(palette.line);
        View dark=new View(this),gray=new View(this);
        dark.setBackgroundColor(palette.accent); gray.setBackgroundColor(palette.muted);
        track.addView(dark,new LinearLayout.LayoutParams(0,-1,(float)a));
        track.addView(gray,new LinearLayout.LayoutParams(0,-1,(float)b));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(4));
        lp.topMargin=dp(5); lp.bottomMargin=dp(6);
        box.addView(track,lp);
    }
    private void metric(LinearLayout box,String label,String value){
        LinearLayout row=line();
        row.addView(text(label,13,false),weight(1));
        row.addView(text(value,14,true));
        box.addView(row);
    }
    private void table(LinearLayout box,String title,String a,String b,boolean strong) {
        LinearLayout row=line();
        row.addView(text(title,13,false),weight(.95f));
        for(String v:new String[]{a,b}){
            TextView cell=text(v,strong?14:12,strong);
            cell.setGravity(Gravity.END);
            row.addView(cell,weight(1));
        }
        box.addView(row);
    }
    private LinearLayout.LayoutParams weight(float w) { return new LinearLayout.LayoutParams(0,-2,w); }
    private int dp(int n){return MinimalStyle.dp(this,n);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout line(){LinearLayout v=new LinearLayout(this);v.setGravity(Gravity.CENTER_VERTICAL);v.setBaselineAligned(false);return v;}
    private LinearLayout card(String title,java.util.function.Supplier<String> help){
        LinearLayout box=column();
        box.setPadding(dp(14),dp(4),dp(14),dp(12));
        box.setBackground(MinimalStyle.card(this));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(10); body.addView(box,lp);
        box.addView(MinimalStyle.headingWithInfo(this,title,help));
        return box;
    }
    private TextView text(String s,int size,boolean strong){
        TextView v=new TextView(this);
        v.setText(s);v.setTextSize(size);v.setTextColor(strong?palette.fg:palette.muted);
        if(strong)v.setTypeface(null,Typeface.BOLD);
        v.setPadding(0,dp(5),0,dp(5));
        return v;
    }
    private Button button(String label,boolean selected,View.OnClickListener click){
        Button b=new Button(this);
        b.setText(label);MinimalStyle.button(b,selected,false);b.setOnClickListener(click);
        return b;
    }
}
