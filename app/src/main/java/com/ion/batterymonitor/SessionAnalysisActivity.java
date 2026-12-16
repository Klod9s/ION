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
import java.util.function.Supplier;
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
        header.addView(MinimalStyle.icon(this,R.drawable.ic_back_chevron,"Back",v->finish()));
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
    private LinearLayout card(String label,Supplier<String> help){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(14),dp(12),dp(14),dp(12));
        c.setBackground(MinimalStyle.card(this));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);body.addView(c,p);
        c.addView(MinimalStyle.headingWithInfo(this,label,help));return c;
    }
    private TextView row(LinearLayout c,String label,String value){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(8),0,dp(6));
        r.addView(text(label,13,palette.muted,false),new LinearLayout.LayoutParams(0,-2,1));
        TextView t=text(value,15,palette.fg,true);t.setGravity(Gravity.END);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));c.addView(r);return t;
    }
    static String fmt(double v,String f){return Double.isFinite(v)?String.format(Locale.getDefault(),f,v):"—";}
    private static double ratio(double a,double b){return Double.isFinite(a)&&Double.isFinite(b)&&b>0?a/b:Double.NaN;}
    private static double avg(SessionEntry e){return ratio(e.summary.wh*3600000,e.summary.covered);}
    private static String coverage(SessionEntry e){return fmt(ratio(e.summary.covered*100.0,e.summary.duration),"%.0f%%");}
    private static String rate(double mah,double ms){return fmt(ratio(mah*3600000,ms),"%.1f mA");}
    private LinearLayout section(String title,Supplier<String> help){
        LinearLayout shell=card(title,help);
        LinearLayout header=(LinearLayout)shell.getChildAt(0);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);shell.addView(content);
        ImageButton arrow=MinimalStyle.icon(this,R.drawable.ic_setting_chevron,"Collapse "+title,v->{});
        arrow.setRotation(180);
        View.OnClickListener toggle=v->{
            boolean open=content.getVisibility()!=View.VISIBLE;
            content.setVisibility(open?View.VISIBLE:View.GONE);arrow.setRotation(open?180:0);
            arrow.setContentDescription((open?"Collapse ":"Expand ")+title);
        };
        arrow.setOnClickListener(toggle);header.getChildAt(0).setOnClickListener(toggle);header.addView(arrow);
        return content;
    }
    private void breakdown(LinearLayout card,TimeSplit split,String first,String second){
        TimeSplitBar bar=new TimeSplitBar(this,split,first,second);
        card.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout labels=new LinearLayout(this);
        labels.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        labels.setPadding(0,dp(4),0,dp(6));
        labels.addView(text(first,12,palette.muted,false),new LinearLayout.LayoutParams(0,-2,1));
        TextView right=text(second,12,palette.muted,false);
        right.setGravity(Gravity.END);
        labels.addView(right,new LinearLayout.LayoutParams(0,-2,1));
        card.addView(labels);
        if(split.unknown>0)row(card,"Unknown screen time",split.gap+" · "+time(split.unknown));
    }
    private void coverageBar(LinearLayout c,SessionSummary s){
        long gap=Math.max(0,s.duration-s.covered);
        TextView title=text("Sample coverage",13,palette.muted,false);
        title.setPadding(0,dp(8),0,dp(6));
        c.addView(title);
        breakdown(c,new TimeSplit(s.duration,s.covered,gap),"Measured · "+time(s.covered),"Unmeasured · "+time(gap));
    }
    private void drainRows(LinearLayout hero,SessionEntry e){
        double on=e.drainMah(true),off=e.drainMah(false);
        TextView onTotal=row(hero,"Screen on drain"+partial(on,e.onCovered,e.onMs),DrainDisplay.amount(on,Double.NaN));
        TextView offTotal=row(hero,"Screen off drain"+partial(off,e.offCovered,e.offMs),DrainDisplay.amount(off,Double.NaN));
        if(!Double.isFinite(on)&&!Double.isFinite(off))return;
        int ticket=generation;
        MonitoringEngine.get(this).monitorCapacity(e.summary,HardwareHealth.designFor(this),capacity->{
            if(ticket!=generation || isFinishing() || isDestroyed() || !(capacity>0))return;
            onTotal.setText(DrainDisplay.amount(on,capacity));
            offTotal.setText(DrainDisplay.amount(off,capacity));
        });
    }
    private static String partial(double amount,double covered,double duration){
        return Double.isFinite(amount)&&covered<duration?" (partial)":"";
    }
    private void single(SessionEntry e){
        SessionSummary session=e.summary;
        boolean charging="Charging".equals(session.mode),discharging="Discharging".equals(session.mode);
        LinearLayout hero=card(session.mode+" · "+session.state);
        hero.addView(text(e.levels,30,palette.fg,true));
        String start=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT).format(new java.util.Date(session.start));
        hero.addView(text(start,13,palette.muted,false));
        row(hero,"Duration",time(session.duration));
        breakdown(hero,new TimeSplit(session.duration,e.onMs,e.offMs),"Screen on","Screen off");
        double levelRate=ratio((e.endLevel-e.startLevel)*3600000,session.levelMs);
        row(hero,charging?"Charging speed":discharging?"Overall drain":"Level change",ReadingFormat.levelRate(discharging?-levelRate:levelRate));
        if(discharging)drainRows(hero,e);
        long eta=e.projectedMinutes();
        if(eta>0)row(hero,charging?"Until full":"Time left","~"+time(eta*60000L));
        if(Double.isFinite(e.capacity))row(hero,"Est. capacity",fmt(HardwareHealth.cells(this).capacity(e.capacity),"%.0f mAh"));

        LinearLayout screen=section("Activity",()->"Awake (screen off) counts time the phone was running with the display off. Deep sleep shows suspended time as a percentage of screen-off time. A dash means the split is unavailable or incomplete.");
        row(screen,"Screen on",time(e.onMs));
        row(screen,"Screen off",time(e.offMs));
        row(screen,"Awake (screen off)",time(e.offAwakeMs));
        String sleep=fmt(e.offSleepPercent(),"%.0f%%");
        row(screen,"Deep sleep",time(e.offSleepMs)+("—".equals(sleep)?"":" ("+sleep+")"));

        int ticket=generation;
        SessionAppsPanel apps=new SessionAppsPanel(this,session,()->ticket==generation&&!isFinishing()&&!isDestroyed());
        section(getString(R.string.app_activity),apps::reportInfo).addView(apps);

        LinearLayout energy=section("Battery readings",()->readingInfo(e));
        if(e.directional()){
            coverageBar(energy,session);
            row(energy,"Average power",ReadingFormat.power(avg(e)));
            row(energy,"Avg. current (sampled)",rate(session.mah,session.covered));
            row(energy,"Peak power",ReadingFormat.power(e.peakW));
        }
        row(energy,"Peak temperature",fmt(e.maxTemp,"%.1f °C"));
        chargeRow(energy,e);
        if(e.directional()){
            row(energy,charging?"Measured energy gained":"Measured energy used",fmt(session.covered>0?session.wh:Double.NaN,"%.3f Wh"));
        }
        if(charging)showChargeCurve(e,energy);
    }
    private void showChargeCurve(SessionEntry e,LinearLayout chart){
        ChargeCurve curve=e.chargeCurve();
        ChargeTiming timing=e.timing();
        boolean heading=false;
        for(int i=0;i<100;i+=10){
            double speed=timing.rate(i);
            if(!Double.isFinite(speed))continue;
            if(!heading){
                chart.addView(MinimalStyle.heading(this,"Charging speed by level",
                        "Average percentage points per hour between observed level crossings in each range. Requires at least three consecutive steps. Partial ranges can qualify."));
                heading=true;
            }
            row(chart,i+"–"+(i+10)+"%",ReadingFormat.levelRate(speed));
        }
        if(curve.count()==0)return;
        chart.addView(MinimalStyle.heading(this,"Charging observations","First valid readings by battery percentage. Gaps are not interpolated."));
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
    private void chargeRow(LinearLayout energy,SessionEntry e){
        boolean charging="Charging".equals(e.summary.mode);
        double change=e.counterChange;
        if(!e.directional() || (charging?change<0:change>0)){
            row(energy,"Counter change",ReadingFormat.counterChange(change));
        }else if(!Double.isFinite(change)&&e.summary.covered>0){
            row(energy,"Sampled charge",ReadingFormat.counterChange(e.summary.mah));
        }else{
            row(energy,charging?"Charge gained":"Charge used",ReadingFormat.counterChange(Math.abs(change)));
        }
    }
    private static String readingInfo(SessionEntry e){
        String counter="Counter change  "+ReadingFormat.counterChange(e.counterChange)
                +"\nThe phone reports how much charge remains. The difference between the first and last readings gives the net change.";
        if(!e.directional())return counter;
        SessionSummary s=e.summary;
        return counter+"\n\nSample coverage  "+coverage(e)
                +"\nMeasured  "+time(s.covered)+"\nUnmeasured  "+time(Math.max(0,s.duration-s.covered))
                +"\nSampled charge  "+fmt(s.covered>0?s.mah:Double.NaN,"%.2f mAh")
                +"\n\nCoverage counts time with valid current and power samples. Scheduled sampling pauses when the screen turns off, so coverage often matches screen-on time. Delayed or invalid readings can reduce it."
                +"\n\nScreen drain uses the charge counter, which can still measure changes while the screen is off. ION skips readings spanning both states. Partial totals include only measured time. The percentage estimates how much of a full battery that charge represents."
                +"\n\n"+screenInfo("Screen on",e.onCovered,e.onMah)
                +"\n\n"+screenInfo("Screen off",e.offCovered,e.offMah);
    }
    private static String screenInfo(String label,double covered,double mah){
        if(!(covered>0)||!Double.isFinite(covered))return label+"  —";
        return label+"  ·  "+time(covered)+" measured"
                +"\nCharge  "+ReadingFormat.counterChange(mah)
                +"\nAverage current  "+rate(mah,covered);
    }
    private void pair(LinearLayout c,String label,String a,String b){
        c.addView(text(label,12,palette.muted,false));
        LinearLayout values=new LinearLayout(this);values.setPadding(0,dp(3),0,dp(10));
        values.addView(text(a,16,palette.fg,true),new LinearLayout.LayoutParams(0,-2,1));
        values.addView(text(b,16,palette.fg,true),new LinearLayout.LayoutParams(0,-2,1));c.addView(values);
    }
    private String chargeRate(SessionEntry entry){
        return ReadingFormat.levelRate(ratio((entry.endLevel-entry.startLevel)*3600000,entry.summary.levelMs));
    }
    private void compare(SessionEntry a,SessionEntry b){
        LinearLayout metrics=card("Sessions A and B",()->getString(R.string.session_compare_notice));
        if(!a.summary.mode.equals(b.summary.mode))
            metrics.addView(text("Different battery states limit comparison.",13,palette.danger,false));
        java.text.DateFormat date=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT);
        pair(metrics,"Started",date.format(new java.util.Date(a.summary.start)),date.format(new java.util.Date(b.summary.start)));
        pair(metrics,"Session",a.summary.mode+" · "+a.summary.state,b.summary.mode+" · "+b.summary.state);
        pair(metrics,"Battery level",a.levels,b.levels);
        pair(metrics,"Duration",time(a.summary.duration),time(b.summary.duration));
        if("Charging".equals(a.summary.mode)&&"Charging".equals(b.summary.mode)){
            pair(metrics,"Charging speed",chargeRate(a),chargeRate(b));
            pair(metrics,"Estimated capacity",fmt(HardwareHealth.cells(this).capacity(a.capacity),"%.0f mAh"),fmt(HardwareHealth.cells(this).capacity(b.capacity),"%.0f mAh"));
            ChargeTiming ta=a.timing(),tb=b.timing();
            for(int i=0;i<100;i+=10){
                if(Double.isFinite(ta.rate(i))&&Double.isFinite(tb.rate(i)))
                    pair(metrics,"Speed in "+i+"–"+(i+10)+"%",ReadingFormat.levelRate(ta.rate(i)),ReadingFormat.levelRate(tb.rate(i)));
            }
            ChargeCurve ca=a.chargeCurve(),cb=b.chargeCurve();
            for(int level=0;level<=100;level+=10){
                if(Double.isFinite(ca.power(level))&&Double.isFinite(cb.power(level)))
                    pair(metrics,"Power at "+level+"%",ReadingFormat.power(ca.power(level)),ReadingFormat.power(cb.power(level)));
            }
        }
        pair(metrics,"Sample coverage",coverage(a),coverage(b));
        pair(metrics,"Average power",fmt(avg(a),"%.2f W"),fmt(avg(b),"%.2f W"));
        pair(metrics,"Average current",rate(a.summary.mah,a.summary.covered),rate(b.summary.mah,b.summary.covered));
        pair(metrics,"Counter change",ReadingFormat.counterChange(a.counterChange),ReadingFormat.counterChange(b.counterChange));
        pair(metrics,"Screen on",time(a.onMs),time(b.onMs));pair(metrics,"Screen off",time(a.offMs),time(b.offMs));
        pair(metrics,"Screen-on current",rate(a.onMah,a.onCovered),rate(b.onMah,b.onCovered));
        pair(metrics,"Screen-off current",rate(a.offMah,a.offCovered),rate(b.offMah,b.offCovered));
        pair(metrics,"Awake (screen off)",time(a.offAwakeMs),time(b.offAwakeMs));
        pair(metrics,"Deep sleep",time(a.offSleepMs),time(b.offSleepMs));
        pair(metrics,"Peak power",fmt(a.peakW,"%.2f W"),fmt(b.peakW,"%.2f W"));
        pair(metrics,"Peak temperature",fmt(a.maxTemp,"%.1f °C"),fmt(b.maxTemp,"%.1f °C"));
    }
}
