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
            engine.batteryUsage(HardwareHealth.designFor(this),report->{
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
        LinearLayout list=card("Apps","Foreground and observed background service time come from Usage Access. Session/usage drain is whole-device drain during exclusive foreground use. Percentages include unassigned retained eligible screen-on drain. Coverage is matched time divided by eligible measured time; missing or expired readings are excluded. System estimates use Android's own window and may overlap; activity durations include charging. A dash means unavailable.");
        list.addView(new SessionAppsPanel(this,session,getIntent().getBooleanExtra(DAY,false),()->valid(ticket)));
    }

    private void overview(BatteryUsage report) {
        body.removeAllViews();
        SessionSummary session=report.session;
        String label=session!=null && "Recording".equals(session.state) ? "Current" : "Latest";
        segments(new String[]{label,"24 hours","7 days"},range,index->{ range=index; overview(report); });
        DrainSummary data=range==0 ? report.recent : range==1 ? report.day : report.week;
        String period=range==0 && session!=null ? session.label()
                : "Only recorded discharge sessions fully inside this period count, including an active session.";
        if(range!=0)period=data.count()+" recorded sessions. "+period;
        LinearLayout box=card("Time on battery",period+"\n\nThe bar shows screen-on and screen-off time. Gaps mean screen state was unknown. Deep sleep can overlap screen-off time."
                +"\n\nBattery used adds the percentage points lost across these sessions. The total can exceed 100% after recharging.");
        if(data.count()>0) {
            LinearLayout totals=line();
            totals.addView(text(time(data.duration()),28,true),weight(1));
            totals.addView(text(format(data.points(),"%.1f%% used","—"),15,false));
            box.addView(totals);
            long on=data.screen(true), off=data.screen(false);
            split(box,on,off,data.duration());
            values(box,"Screen on","Screen off",time(on),time(off));
            if(data.duration()>on+off) metric(box,"Unknown",time(data.duration()-on-off));
            metric(box,"Deep sleep",time(data.sleep())+format(data.sleepPercent(),"  ·  %.0f%%",""));
            metric(box,"Average drain",format(data.levelRate(),"%.2f%%/h","—"));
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

        String capacity=Double.isFinite(report.capacity)
                ? report.capacitySource+" · "+format(report.capacity,"%.0f mAh","—")
                : "Set design capacity in Health or record longer charges or discharges for screen estimates.";
        LinearLayout forecast=card("Estimated runtime",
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

        if(data.covered(true)>0 || data.covered(false)>0) {
            LinearLayout drain=card("Drain by screen state",
                    "Only time with usable charge-counter readings is included. Estimated percentages use the available battery capacity.\n\n"+capacity);
            table(drain,"","Screen on","Screen off",false);
            table(drain,"Charge",charge(data,true),charge(data,false),true);
            table(drain,"Avg. current",current(data,true),current(data,false),true);
            if(Double.isFinite(report.capacity)){
                table(drain,"Est. used",used(data,true,report.capacity),used(data,false,report.capacity),true);
                table(drain,"Drain rate",ReadingFormat.levelRate(report.screenRate(data,true)),
                        ReadingFormat.levelRate(report.screenRate(data,false)),true);
            }
            table(drain,"Measured duration",time(data.covered(true)),time(data.covered(false)),true);
        }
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
        body.addView(trends);
        if(AccessMode.root(this))body.addView(new RootStatsPanel(this));
    }

    private void showTrends(UsageTrends trends){
        ScrollView scroll=new ScrollView(this);
        LinearLayout chart=column();chart.setPadding(dp(18),dp(8),dp(18),dp(8));scroll.addView(chart);
        chart.addView(text("Finished sessions grouped by local start date. Rates use observed discharge time. Peak temperature includes all recording modes.",13,false));
        java.text.DateFormat date=new java.text.SimpleDateFormat("MMM d",Locale.getDefault());
        for(int group=0;group<2;group++){
            chart.addView(text(group==0?"Last 7 days":"7-day periods starting",15,true));
            table(chart,"Start","Drain","Peak",false);
            for(int i=0;i<(group==0?7:4);i++){
                UsageTrends.Period p=group==0?trends.day(i):trends.week(i);
                table(chart,date.format(new java.util.Date(p.start)),ReadingFormat.levelRate(p.rate()),format(p.peak(),"%.1f °C","—"),true);
            }
        }
        metric(chart,"Equivalent cycles",format(trends.equivalentCycles(),"~%.2f","—"));
        chart.addView(text("Recorded percentage points lost over 28 days divided by 100. This excludes unrecorded use.",12,false));
        metric(chart,"Overnight idle",ReadingFormat.current(trends.idleCurrent()));
        chart.addView(text(trends.idleSessions()+" qualifying sessions · "+time(trends.idleTime())+" measured. Requires a discharge entirely between 9 PM and 9 AM, at least 90% screen off and 3 hours covering at least half of screen-off time.",12,false));
        new MinimalStyle.Builder(this).setTitle("Battery trends").setView(scroll)
                .setPositiveButton(android.R.string.ok,null).show();
    }


    private static String eta(long min){return min<0 ? "—" : time(min*60000);}
    private static String format(double v,String pattern,String missing){
        return Double.isFinite(v)?String.format(Locale.getDefault(),pattern,v):missing;
    }
    private String charge(DrainSummary d,boolean on) { return format(d.charge(on),"%.1f mAh","—"); }
    private String current(DrainSummary d,boolean on) { return format(d.screenRate(on),"%.1f mA","—"); }
    private String used(DrainSummary d,boolean on,double capacity) { return format(d.charge(on)*100/capacity,"%.1f%%","—"); }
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
        dark.setBackgroundColor(palette.fg); gray.setBackgroundColor(palette.muted);
        track.addView(dark,new LinearLayout.LayoutParams(0,-1,(float)a));
        track.addView(gray,new LinearLayout.LayoutParams(0,-1,(float)b));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(4));
        lp.topMargin=dp(5); lp.bottomMargin=dp(6);
        box.addView(track,lp);
    }
    private void values(LinearLayout box,String left,String right,String a,String b){
        LinearLayout row=line();
        for(int i=0;i<2;i++){
            LinearLayout col=column();
            col.addView(text(i==0?left:right,12,false));
            col.addView(text(i==0?a:b,20,true));
            row.addView(col,weight(1));
        }
        box.addView(row);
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
    private LinearLayout card(String title){return card(title,null);}
    private LinearLayout card(String title,String help){
        LinearLayout box=column();
        box.setPadding(dp(14),dp(4),dp(14),dp(12));
        box.setBackground(MinimalStyle.card(this));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(10); body.addView(box,lp);
        box.addView(MinimalStyle.heading(this,title,help));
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
