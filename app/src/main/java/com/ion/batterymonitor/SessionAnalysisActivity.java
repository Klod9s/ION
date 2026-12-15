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
    private LinearLayout card(String label){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(14),dp(12),dp(14),dp(12));
        c.setBackground(MinimalStyle.card(this));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);body.addView(c,p);
        c.addView(text(label,12,palette.accent,true));return c;
    }
    private void row(LinearLayout c,String label,String value){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(8),0,dp(6));
        r.addView(text(label,13,palette.muted,false),new LinearLayout.LayoutParams(0,-2,1));
        TextView t=text(value,15,palette.fg,true);t.setGravity(Gravity.END);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));c.addView(r);
    }
    static String fmt(double v,String f){return Double.isFinite(v)?String.format(Locale.getDefault(),f,v):"—";}
    private static String minutes(double v){return fmt(v/60000,"%.1f min");}
    private static double ratio(double a,double b){return Double.isFinite(a)&&Double.isFinite(b)&&b>0?a/b:Double.NaN;}
    private static double avg(SessionEntry e){return ratio(e.summary.wh*3600000,e.summary.covered);}
    private static String coverage(SessionEntry e){return fmt(ratio(e.summary.covered*100.0,e.summary.duration),"%.0f%%");}
    private static String rate(double mah,double ms){return fmt(ratio(mah*3600000,ms),"%.1f mA");}
    private void single(SessionEntry e){
        LinearLayout hero=card(e.summary.mode.toUpperCase(Locale.ROOT));
        hero.addView(text(e.levels,32,palette.fg,true));hero.addView(text(e.summary.label(),12,palette.muted,false));
        row(hero,"Duration",minutes(e.summary.duration));row(hero,"Sample coverage",coverage(e));
        LinearLayout energy=card("BATTERY-SIDE ENERGY");
        row(energy,"Average power",fmt(avg(e),"%.2f W"));
        row(energy,"Average current",rate(e.summary.mah,e.summary.covered));
        row(energy,"Sampled charge",fmt(e.summary.covered>0?e.summary.mah:Double.NaN,"%.2f mAh"));
        row(energy,"Sampled energy",fmt(e.summary.covered>0?e.summary.wh:Double.NaN,"%.3f Wh"));
        row(energy,"Raw counter change",fmt(e.counterChange,"%+.1f mAh"));
        row(energy,"Observed peak",fmt(e.peakW,"%.2f W"));row(energy,"Max temperature",fmt(e.maxTemp,"%.1f °C"));
        row(energy,"Level change / hour",fmt(ratio((e.endLevel-e.startLevel)*3600000,e.summary.duration),"%+.2f%%/h"));
        LinearLayout screen=card("SCREEN ACTIVITY");
        row(screen,"Screen on",minutes(e.onMs));row(screen,"Screen off",minutes(e.offMs));
        row(screen,"Unassigned",minutes(Double.isFinite(e.onMs+e.offMs)?Math.max(0,e.summary.duration-e.onMs-e.offMs):Double.NaN));
        row(screen,"On counter rate",rate(e.onMah,e.onCovered));row(screen,"On counter coverage",minutes(e.onCovered));
        row(screen,"Off counter rate",rate(e.offMah,e.offCovered));row(screen,"Off counter coverage",minutes(e.offCovered));
        LinearLayout sleep=card("SLEEP / AWAKE");
        row(sleep,"Deep sleep",minutes(e.sleepMs));row(sleep,"Awake",minutes(e.awakeMs));
        double share=ratio(e.sleepMs,e.sleepMs+e.awakeMs);
        row(sleep,"Deep sleep share",fmt(share*100,"%.0f%%"));
        if(Double.isFinite(share)){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);bar.setProgress((int)Math.round(Math.max(0,Math.min(1,share))*100));sleep.addView(bar);}
        if(Double.isFinite(e.capacity))row(card("CAPACITY ESTIMATE"),"Gauge estimate",fmt(e.capacity,"%.0f mAh"));
        LinearLayout activity=card("APP ACTIVITY");
        TextView usage=text("Show foreground time on this device during the session, up to 24 hours. Requires Usage Access. App time does not measure energy use.",13,palette.muted,false);
        activity.addView(usage);
        Button read=new Button(this);
        read.setText(UsageHistory.allowed(this)?"Show app activity":"Open Usage Access");
        MinimalStyle.button(read,false,false);
        activity.addView(read);
        read.setOnClickListener(v->{
            if(!UsageHistory.allowed(this)){
                try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
                catch(RuntimeException unavailable){usage.setText("Usage Access settings unavailable.");}
                return;
            }
            int ticket=generation;
            read.setEnabled(false);
            MonitoringEngine.get(this).usageHistory(e.summary,result->{
                if(ticket!=generation||isFinishing()||isDestroyed())return;
                read.setEnabled(true);
                usage.setText(UsageHistory.allowed(this)?result:"Usage Access revoked.");
            });
        });
        LinearLayout raw=card("MEASUREMENT DETAILS");
        TextView details=text(e.detail,13,palette.muted,false);details.setVisibility(View.GONE);
        Button expand=new Button(this);expand.setText(R.string.analysis_show_report);MinimalStyle.button(expand,false,false);raw.addView(expand);raw.addView(details);
        expand.setOnClickListener(v->{boolean open=details.getVisibility()!=View.VISIBLE;details.setVisibility(open?View.VISIBLE:View.GONE);expand.setText(open?R.string.analysis_hide_report:R.string.analysis_show_report);});
    }
    private void pair(LinearLayout c,String label,String a,String b){
        c.addView(text(label,12,palette.muted,false));
        LinearLayout values=new LinearLayout(this);values.setPadding(0,dp(3),0,dp(10));
        values.addView(text(a,16,palette.fg,true),new LinearLayout.LayoutParams(0,-2,1));
        values.addView(text(b,16,palette.fg,true),new LinearLayout.LayoutParams(0,-2,1));c.addView(values);
    }
    private void compare(SessionEntry a,SessionEntry b){
        LinearLayout identities=card("A / B");
        pair(identities,"Sessions",a.summary.label(),b.summary.label());
        LinearLayout metrics=card("COMPARISON");
        pair(metrics,"Battery level",a.levels,b.levels);
        pair(metrics,"Duration",minutes(a.summary.duration),minutes(b.summary.duration));
        pair(metrics,"Sample coverage",coverage(a),coverage(b));
        pair(metrics,"Average power",fmt(avg(a),"%.2f W"),fmt(avg(b),"%.2f W"));
        pair(metrics,"Average current",rate(a.summary.mah,a.summary.covered),rate(b.summary.mah,b.summary.covered));
        pair(metrics,"Raw counter change",fmt(a.counterChange,"%+.1f mAh"),fmt(b.counterChange,"%+.1f mAh"));
        pair(metrics,"Screen on",minutes(a.onMs),minutes(b.onMs));pair(metrics,"Screen off",minutes(a.offMs),minutes(b.offMs));
        pair(metrics,"On counter rate",rate(a.onMah,a.onCovered),rate(b.onMah,b.onCovered));
        pair(metrics,"Off counter rate",rate(a.offMah,a.offCovered),rate(b.offMah,b.offCovered));
        pair(metrics,"Deep sleep",minutes(a.sleepMs),minutes(b.sleepMs));
        pair(metrics,"Peak watts",fmt(a.peakW,"%.2f W"),fmt(b.peakW,"%.2f W"));
        pair(metrics,"Max temperature",fmt(a.maxTemp,"%.1f °C"),fmt(b.maxTemp,"%.1f °C"));
        LinearLayout note=card("INTERPRETATION");
        note.addView(text(getString(R.string.session_compare_notice),13,palette.muted,false));
        if(!a.summary.mode.equals(b.summary.mode))note.addView(text("Different battery states; do not interpret this as an efficiency improvement.",13,palette.muted,false));
    }
}
