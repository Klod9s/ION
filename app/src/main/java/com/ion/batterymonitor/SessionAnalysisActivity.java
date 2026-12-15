package com.ion.batterymonitor;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import android.graphics.Typeface;
import com.ion.batterymonitor.monitoring.*;
import java.util.Locale;
import static com.ion.batterymonitor.ReadingFormat.time;

/** Read-only analysis screen. Uses the existing worker and stored summaries, not live polling. */
public final class SessionAnalysisActivity extends Activity {
    static final String FIRST="first", SECOND="second";
    private LinearLayout body;
    private int generation;
    private MinimalStyle.Palette palette;
    private int dp(int n){return MinimalStyle.dp(this,n);}
    @Override public void onCreate(Bundle saved){
        MinimalStyle.apply(this);
        super.onCreate(saved);
        palette=MinimalStyle.palette(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackground(MinimalStyle.page(this));
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                root.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
            });
        }
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(8),dp(6),dp(14),dp(6));
        Button back=new Button(this);back.setText(R.string.analysis_back_glyph);back.setContentDescription("Back");MinimalStyle.button(back,false,false);
        header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));back.setOnClickListener(v->finish());
        TextView title=text(getIntent().hasExtra(SECOND)?"Session comparison":"Session analysis",20,palette.fg,true);
        title.setPadding(dp(12),0,0,0);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
        ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14),dp(4),dp(14),dp(18));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);MinimalStyle.systemBars(this);root.requestApplyInsets();
    }
    @Override protected void onResume(){
        super.onResume();int ticket=++generation;
        body.removeAllViews();body.addView(text("Loading…",14,palette.muted,false));
        String first=getIntent().getStringExtra(FIRST),second=getIntent().getStringExtra(SECOND);
        MonitoringEngine.get(this).analysis(first,second,entries->{
            if(ticket!=generation||isFinishing()||isDestroyed())return;
            SessionEntry a=null,b=null;
            if(entries!=null)for(SessionEntry e:entries){if(e.summary.uid.equals(first))a=e;if(e.summary.uid.equals(second))b=e;}
            body.removeAllViews();
            if(a==null||(second!=null&&b==null)){body.addView(text("Session unavailable. Return to history and refresh.",14,palette.muted,false));return;}
            if(b==null)single(a);else compare(a,b);
        });
    }
    @Override protected void onPause(){generation++;super.onPause();}
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private LinearLayout card(String label){return card(label,null);}
    private LinearLayout card(String label,String help){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(14),dp(12),dp(14),dp(12));
        c.setBackground(MinimalStyle.card(this));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);body.addView(c,p);
        c.addView(MinimalStyle.heading(this,label,help));return c;
    }
    private void row(LinearLayout c,String label,String value){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(8),0,dp(6));
        r.addView(text(label,13,palette.muted,false),new LinearLayout.LayoutParams(0,-2,1));
        TextView t=text(value,15,palette.fg,true);t.setGravity(Gravity.END);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));c.addView(r);
    }
    static String fmt(double v,String f){return Double.isFinite(v)?String.format(Locale.getDefault(),f,v):"—";}
    private static double ratio(double a,double b){return Double.isFinite(a)&&Double.isFinite(b)&&b>0?a/b:Double.NaN;}
    private static double avg(SessionEntry e){return ratio(e.summary.wh*3600000,e.summary.covered);}
    private static String coverage(SessionEntry e){return fmt(ratio(e.summary.covered*100.0,e.summary.duration),"%.0f%%");}
    private static String rate(double mah,double ms){return fmt(ratio(mah*3600000,ms),"%.1f mA");}
    private void single(SessionEntry e){
        SessionSummary session=e.summary;
        LinearLayout hero=card(session.mode+" · "+session.state);
        hero.addView(text(e.levels,30,palette.fg,true));
        String start=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT).format(new java.util.Date(session.start));
        hero.addView(text(start,13,palette.muted,false));
        row(hero,"Duration",time(session.duration));
        row(hero,"Level change",ReadingFormat.levelRate(ratio((e.endLevel-e.startLevel)*3600000,session.duration)));
        long eta=e.projectedMinutes();
        if(eta>0)row(hero,"Charging".equals(session.mode)?"Until full":"Time left","~"+time(eta*60000L));
        if(Double.isFinite(e.capacity))row(hero,"Est. capacity",fmt(e.capacity,"%.0f mAh"));

        LinearLayout screen=card("Activity");
        row(screen,"Screen on",time(e.onMs));
        row(screen,"Screen off",time(e.offMs));
        row(screen,"Deep sleep",time(e.sleepMs));
        Button read=new Button(this);
        read.setText(R.string.app_activity);
        MinimalStyle.button(read,false,false);
        screen.addView(read);
        read.setOnClickListener(v->BatteryUsageActivity.openApps(this,session,false));

        LinearLayout energy=card("Battery readings","Averages use only the time with valid samples. The full report includes charge-counter readings and screen coverage.");
        if(e.directional()){
            row(energy,"Average power",ReadingFormat.power(avg(e)));
            row(energy,"Average current",rate(session.mah,session.covered));
            row(energy,"Sample coverage",coverage(e));
        } else {
            row(energy,"Net counter change",ReadingFormat.counterChange(e.counterChange));
        }
        row(energy,"Peak temperature",fmt(e.maxTemp,"%.1f °C"));
        if("Charging".equals(session.mode)){
            row(energy,"Average level gain",fmt(ratio((e.endLevel-e.startLevel)*3600000,session.duration),"%.2f%%/h"));
            row(energy,"Net charge gained",ReadingFormat.counterChange(e.counterChange));
            row(energy,"Peak charging power",ReadingFormat.power(e.peakW));
        }

        Button expand=new Button(this);
        expand.setText(R.string.analysis_show_report);
        MinimalStyle.button(expand,false,false);
        energy.addView(expand);
        LinearLayout details=new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setVisibility(View.GONE);
        energy.addView(details);
        expand.setOnClickListener(v->{
            boolean open=details.getVisibility()!=View.VISIBLE;
            if(open && details.getChildCount()==0){
                if(e.directional()){
                    row(details,"Peak power",ReadingFormat.power(e.peakW));
                    row(details,"Sampled charge",fmt(session.covered>0?session.mah:Double.NaN,"%.2f mAh"));
                    row(details,"Sampled energy",fmt(session.covered>0?session.wh:Double.NaN,"%.3f Wh"));
                    row(details,"Counter change",ReadingFormat.counterChange(e.counterChange));
                    screenDetail(details,"Screen on",e.onCovered,e.onMah);
                    screenDetail(details,"Screen off",e.offCovered,e.offMah);
                }
                double unassigned=session.duration-e.onMs-e.offMs;
                if(unassigned>0)row(details,"Unknown screen time",time(unassigned));
                row(details,"Awake",time(e.awakeMs));
                row(details,"Deep sleep share",fmt(ratio(e.sleepMs*100,e.sleepMs+e.awakeMs),"%.0f%%"));
            }
            details.setVisibility(open?View.VISIBLE:View.GONE);
            expand.setText(open?R.string.analysis_hide_report:R.string.analysis_show_report);
        });
        if("Charging".equals(session.mode))showChargeCurve(e);
    }
    private void showChargeCurve(SessionEntry e){
        ChargeCurve curve;
        try{curve=e.chargeCurve();}catch(IllegalArgumentException invalid){return;}
        if(curve.count()==0)return;
        LinearLayout chart=card("Charging observations","First available reading at each battery percentage. Points are observed samples, not a continuous curve. Gaps and unverified power are omitted.");
        double[] levels=new double[101], watts=new double[101], temps=new double[101];
        int powerCount=0,tempCount=0;
        for(int i=0;i<=100;i++){
            levels[i]=i;watts[i]=curve.power(i);temps[i]=curve.temperature(i);
            if(Double.isFinite(watts[i]))powerCount++;if(Double.isFinite(temps[i]))tempCount++;
        }
        if(powerCount>0){
            chart.addView(text("Battery-side watts",13,palette.muted,false));
            chart.addView(new ObservationGraph(this,levels,watts,0,100,"W","Battery level 0–100%",false),new LinearLayout.LayoutParams(-1,dp(132)));
        }
        if(tempCount>0){
            chart.addView(text("Battery temperature · °C",13,palette.muted,false));
            chart.addView(new ObservationGraph(this,levels,temps,0,100,"°C","Battery level 0–100%",false),new LinearLayout.LayoutParams(-1,dp(132)));
        }
    }
    private void screenDetail(LinearLayout details,String label,double covered,double mah){
        details.addView(MinimalStyle.heading(this,label,null));
        row(details,"Measured time",time(covered));
        if(covered<=0 || !Double.isFinite(covered))return;
        row(details,"Charge",fmt(mah,"%.1f mAh"));
        row(details,"Average current",rate(mah,covered));
    }
    private void pair(LinearLayout c,String label,String a,String b){
        c.addView(text(label,12,palette.muted,false));
        LinearLayout values=new LinearLayout(this);values.setPadding(0,dp(3),0,dp(10));
        values.addView(text(a,16,palette.fg,true),new LinearLayout.LayoutParams(0,-2,1));
        values.addView(text(b,16,palette.fg,true),new LinearLayout.LayoutParams(0,-2,1));c.addView(values);
    }
    private void compare(SessionEntry a,SessionEntry b){
        LinearLayout metrics=card("Sessions A and B",getString(R.string.session_compare_notice));
        if(!a.summary.mode.equals(b.summary.mode))
            metrics.addView(text("Different battery states limit comparison.",13,palette.danger,false));
        java.text.DateFormat date=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT);
        pair(metrics,"Started",date.format(new java.util.Date(a.summary.start)),date.format(new java.util.Date(b.summary.start)));
        pair(metrics,"Session",a.summary.mode+" · "+a.summary.state,b.summary.mode+" · "+b.summary.state);
        pair(metrics,"Battery level",a.levels,b.levels);
        pair(metrics,"Duration",time(a.summary.duration),time(b.summary.duration));
        pair(metrics,"Sample coverage",coverage(a),coverage(b));
        pair(metrics,"Average power",fmt(avg(a),"%.2f W"),fmt(avg(b),"%.2f W"));
        pair(metrics,"Average current",rate(a.summary.mah,a.summary.covered),rate(b.summary.mah,b.summary.covered));
        pair(metrics,"Raw counter change",ReadingFormat.counterChange(a.counterChange),ReadingFormat.counterChange(b.counterChange));
        pair(metrics,"Screen on",time(a.onMs),time(b.onMs));pair(metrics,"Screen off",time(a.offMs),time(b.offMs));
        pair(metrics,"Screen-on current",rate(a.onMah,a.onCovered),rate(b.onMah,b.onCovered));
        pair(metrics,"Screen-off current",rate(a.offMah,a.offCovered),rate(b.offMah,b.offCovered));
        pair(metrics,"Deep sleep",time(a.sleepMs),time(b.sleepMs));
        pair(metrics,"Peak watts",fmt(a.peakW,"%.2f W"),fmt(b.peakW,"%.2f W"));
        pair(metrics,"Max temperature",fmt(a.maxTemp,"%.1f °C"),fmt(b.maxTemp,"%.1f °C"));
    }
}
