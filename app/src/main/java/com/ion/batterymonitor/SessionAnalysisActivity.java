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
    private ScrollView scroll;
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
        scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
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
    private static String coverage(SessionEntry e){return fmt(ratio(e.summary.covered*100.0,e.summary.samplingDuration()),"%.1f%%");}
    private static String rate(double mah,double ms){return fmt(ratio(mah*3600000,ms),"%.1f mA");}
    private void section(String title,Runnable info,boolean expanded,java.util.function.Consumer<LinearLayout> populate){
        LinearLayout shell=card(title);
        LinearLayout header=(LinearLayout)shell.getChildAt(0);
        header.addView(MinimalStyle.icon(this,R.drawable.ic_setting_info,title+" information",v->info.run()));
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);shell.addView(content);
        ImageButton arrow=MinimalStyle.icon(this,R.drawable.ic_setting_chevron,(expanded?"Collapse ":"Expand ")+title,v->{});
        content.setVisibility(expanded?View.VISIBLE:View.GONE);
        arrow.setRotation(expanded?180:0);
        if(expanded)populate.accept(content);
        View.OnClickListener toggle=v->{
            boolean open=content.getVisibility()!=View.VISIBLE;
            if(open && content.getChildCount()==0)populate.accept(content);
            content.setVisibility(open?View.VISIBLE:View.GONE);arrow.setRotation(open?180:0);
            arrow.setContentDescription((open?"Collapse ":"Expand ")+title);
            arrow.setTooltipText(arrow.getContentDescription());
            if(open)content.post(()->{
                if(shell.getParent()==body && shell.getBottom()>scroll.getScrollY()+scroll.getHeight())
                    scroll.smoothScrollTo(0,shell.getTop()-dp(8));
            });
        };
        arrow.setOnClickListener(toggle);header.getChildAt(0).setOnClickListener(toggle);header.addView(arrow);
    }
    private LinearLayout gridRow(LinearLayout parent){
        LinearLayout grid=new LinearLayout(this);grid.setBaselineAligned(false);
        grid.setPadding(0,dp(10),0,dp(3));parent.addView(grid);
        return grid;
    }
    private TextView metric(LinearLayout grid,String label,String value){
        LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);
        if(grid.getChildCount()>0)p.setMarginStart(dp(10));
        grid.addView(cell,p);
        cell.addView(text(label,13,palette.muted,false));
        TextView number=text(value,18,palette.fg,true);number.setPadding(0,dp(2),0,0);
        cell.addView(number);return number;
    }
    private void showTotal(TextView view,SessionTotal total,double capacity){
        String value=total.value(capacity);
        int second=value.indexOf('\n')+1;
        android.text.SpannableString styled=new android.text.SpannableString(value);
        if(second>0){
            styled.setSpan(new android.text.style.RelativeSizeSpan(.74f),second,value.length(),0);
            styled.setSpan(new android.text.style.ForegroundColorSpan(palette.muted),second,value.length(),0);
        }
        view.setTextColor(palette.accent);view.setText(styled);
    }
    private void resolveCapacity(SessionEntry e,SessionTotal total,TextView totalView,SessionBreakdown breakdown){
        if(!total.needsCapacity() && !breakdown.needsCapacity())return;
        int ticket=generation;
        // The current phone may now be below the gauge threshold. Prefer this session's own reading.
        double gauge=HardwareHealth.gaugeMah(e.startChargeUah,e.startLevel);
        MonitoringEngine.get(this).monitorCapacity(e.summary,HardwareHealth.designFor(this),
                Double.isFinite(gauge)?gauge:HardwareHealth.usageEstimate(),capacity->{
            if(ticket!=generation || isFinishing() || isDestroyed() || !(capacity>0))return;
            if(total.needsCapacity())showTotal(totalView,total,capacity);
            if(breakdown.needsCapacity())breakdown.setReference(capacity);
        });
    }
    private void levelRange(LinearLayout hero,SessionEntry e){
        if(!Double.isFinite(e.startLevel)||!Double.isFinite(e.endLevel)){
            hero.addView(text(e.levels,18,palette.fg,true));return;
        }
        LinearLayout range=new LinearLayout(this);range.setGravity(Gravity.CENTER_VERTICAL);
        range.setPadding(0,dp(8),0,dp(2));
        range.addView(text(fmt(e.startLevel,"%.0f%%"),30,palette.fg,true));
        View rule=new View(this);rule.setBackgroundColor(palette.line);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(2),1);
        p.setMargins(dp(14),0,dp(14),0);range.addView(rule,p);
        range.addView(text(fmt(e.endLevel,"%.0f%%"),30,palette.accent,true));
        range.setContentDescription("Battery level: "+e.levels);
        hero.addView(range);
    }
    private void single(SessionEntry e){
        SessionSummary session=e.summary;
        boolean charging="Charging".equals(session.mode),discharging="Discharging".equals(session.mode);
        LinearLayout hero=card(session.mode);
        ((LinearLayout)hero.getChildAt(0)).addView(text(session.state,13,palette.muted,false));
        String start=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT).format(new java.util.Date(session.start));
        hero.addView(text(start,13,palette.muted,false));
        levelRange(hero,e);
        SessionTotal total=e.directional()?new SessionTotal(e):null;
        LinearLayout first=gridRow(hero);
        TextView totalView=total==null?null:metric(first,total.label,"");
        if(total!=null)showTotal(totalView,total,Double.NaN);
        boolean full="Full".equals(session.mode);
        metric(first,full?"Time plugged in at full":"Duration",time(session.duration));
        if(full && !"Recording".equals(session.state))row(hero,"Ended",java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT).format(new java.util.Date(session.endWall)));
        LinearLayout second=total==null?first:gridRow(hero);
        double levelRate=e.levelRate();
        if(!full)metric(second,charging?"Charging speed":discharging?"Average drain":"Level change",ReadingFormat.levelRate(discharging?-levelRate:levelRate));
        if(total!=null)metric(second,"Deep sleep",TimeSplit.percent(e.offSleepPercent()));
        if(session.plug!=null){
            LinearLayout times=gridRow(hero);
            metric(times,"Charging time",time(session.plug.chargingMs));
            metric(times,"At full or charge limit",time(session.plug.fullMs));
            long paused=session.plug.pausedMs(session.duration);
            if(paused>0)row(hero,"Paused or unknown",time(paused));
        }
        long eta=e.projectedMinutes();
        if(eta>0)row(hero,charging?"Until full":"Time left",time(eta*60000L));
        if(Double.isFinite(e.capacity))row(hero,"Est. capacity",fmt(HardwareHealth.cells(this).capacity(e.capacity),"%.0f mAh"));

        SessionBreakdown breakdown=new SessionBreakdown(this,e);
        section("Battery breakdown",()->info("Battery breakdown",breakdown.info()),true,c->c.addView(breakdown.content));
        if(total!=null)resolveCapacity(e,total,totalView,breakdown);

        if(charging)showWear(e);
        int ticket=generation;
        SessionAppsPanel apps=new SessionAppsPanel(this,session,()->ticket==generation&&!isFinishing()&&!isDestroyed());
        String appTitle=getString(R.string.app_activity);
        section(appTitle,()->info(appTitle,apps.reportInfo()),true,c->c.addView(apps));
        section("Battery readings",()->readingInfo(e),false,c->readings(c,e));
    }
    private static String wearNote(SessionEntry e,ChargeWear wear){
        if(wear.count()==0)return "";
        String note=wear.highPoints()>0
                ?fmt(wear.highPoints(),"%.1f")+" percentage points added above 80%."
                :"All recorded gain was at or below 80%.";
        if(e.summary.plug==null && e.summary.levelMs<e.summary.duration)note+=" Based on the observed part of the session.";
        return note+"\n\n";
    }
    private void showWear(SessionEntry e){
        ChargeWear wear=ChargeWear.forSession(e);
        section("Charging wear",()->info("Charging wear",
                wearNote(e,wear)+"Every 100 percentage points gained equals one full charge equivalent. For example, 40% to 90% adds 0.50 equivalents. The last 10 points are above 80%, or 20% of that gain.\n\nHeat and time at high charge can contribute to aging. Each charging run counts time from 80% separately. Pauses, time at full and charging below 80% are excluded. A dash means the time is unavailable. A single session cannot reveal permanent capacity loss. See Health for estimated wear and Battery trends for 28 days of charging habits."),true,c->{
            if(wear.count()==0){
                c.addView(text("No measurable gain in battery level yet.",13,palette.muted,false));
                return;
            }
            row(c,"Full charge equivalents",fmt(wear.fullCharges(),"%.2f"));
            row(c,"Share added above 80%",fmt(wear.highShare(),"%.1f%%"));
            row(c,"Time from 80%",time(ChargeWear.timeFrom80(e)));
            row(c,"Peak battery temperature",fmt(e.maxTemp,"%.1f °C"));
        });
    }
    private void readings(LinearLayout energy,SessionEntry e){
        SessionSummary session=e.summary;
        if(e.directional()){
            LinearLayout average=gridRow(energy);
            metric(average,"Average power",ReadingFormat.power(avg(e)));
            metric(average,"Average current",ReadingFormat.current(e.averageCurrentMa()));
            LinearLayout peaks=gridRow(energy);
            metric(peaks,"Peak power",ReadingFormat.power(e.peakW));
            metric(peaks,"Peak temperature",fmt(e.maxTemp,"%.1f °C"));
        }else{
            LinearLayout readings=gridRow(energy);
            metric(readings,"Peak temperature",fmt(e.maxTemp,"%.1f °C"));
            metric(readings,"Counter change",ReadingFormat.counterChange(e.counterChange));
        }
        if("Charging".equals(session.mode))showChargeCurve(e,energy);
    }
    private void showChargeCurve(SessionEntry e,LinearLayout chart){
        ChargeCurve curve=e.chargeCurve();
        ChargeTiming timing=e.timing();
        double[] elapsed=new double[101],percent=new double[101];
        int observations=0;
        for(int i=0;i<=100;i++){
            elapsed[i]=timing.observedAt(i);
            percent[i]=elapsed[i]>=0?i:Double.NaN;
            if(elapsed[i]>=0)observations++;
        }
        if(observations>=3){
            chart.addView(MinimalStyle.heading(this,"Battery level · %","Each dot marks an observed level change. The clock excludes pauses and time at full."));
            chart.addView(new ObservationGraph(this,elapsed,percent,0,e.rateTime(),"%",ObservationGraph.Axis.TIME),
                    new LinearLayout.LayoutParams(-1,dp(148)));
        }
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
            chart.addView(new ObservationGraph(this,levels,watts,0,100,"W",ObservationGraph.Axis.LEVEL),new LinearLayout.LayoutParams(-1,dp(148)));
        }
        if(tempCount>0){
            chart.addView(text("Battery temperature · °C",13,palette.muted,false));
            chart.addView(new ObservationGraph(this,levels,temps,0,100,"°C",ObservationGraph.Axis.LEVEL),new LinearLayout.LayoutParams(-1,dp(148)));
        }
    }
    private void info(String title,String message){
        new MinimalStyle.Builder(this).setTitle(title).setMessage(message).setPositiveButton(android.R.string.ok,null).show();
    }
    private void readingInfo(SessionEntry e){
        SessionSummary s=e.summary;
        ScrollView scroll=new ScrollView(this);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22),dp(12),dp(22),dp(8));scroll.addView(content);
        if(e.directional()){
            long gap=Math.max(0,s.samplingDuration()-s.covered);
            content.addView(MinimalStyle.heading(this,e.limitedSampling()?"Limited sampling":"Sample coverage",null));
            content.addView(new TimeSplitBar(this,new TimeSplit(s.samplingDuration(),s.covered,gap),"Measured","Unmeasured"),
                    new LinearLayout.LayoutParams(-1,-2));
            row(content,"Power sample coverage",coverage(e));
            row(content,"Measured",time(s.covered));
            row(content,"Unmeasured",time(gap));
            row(content,"Sampled charge",fmt(s.covered>0?s.mah:Double.NaN,"%.2f mAh"));
            row(content,"Measured energy",fmt(s.covered>0?s.wh:Double.NaN,"%.3f Wh"));
            String source=Double.isFinite(e.counterCurrentMa())
                    ?(e.counterTime()<e.rateTime()
                        ?"Charge counter (partial). Average current covers "+time(e.counterTime())+" out of "+time(e.rateTime())+"."
                        :"Average current uses the charge counter over "+time(e.rateTime())+".")
                    :Double.isFinite(e.averageCurrentMa())?"Average current uses only the sampled intervals because the counter was unavailable or unreliable."
                    :"There are no reliable readings for average current.";
            content.addView(text(source+" Power, sampled charge and measured energy cover only valid samples. Scheduled power sampling pauses while the screen is off. Limited sampling means less than half the time was sampled.",14,palette.muted,false));
        }
        if(s.plug!=null)content.addView(text("New recordings start a separate Full session at 100%. Speed excludes pauses and time reported as full. Health requires a continuous stretch of reliable readings.",14,palette.muted,false));
        if("Full".equals(s.mode))content.addView(text("Full starts when ION sees 100% while plugged in. A dip to 99% stays in the same session. The phone may still top up the battery.",14,palette.muted,false));
        row(content,"Counter change",ReadingFormat.counterChange(e.counterChange));
        if(e.directional())content.addView(text("The total uses the net counter change or, if unavailable, Monitor’s fully covered counter readings. Est. uses the level change and battery capacity. A partial total ends at the last observation.",14,palette.muted,false));
        new MinimalStyle.Builder(this).setTitle("Battery readings").setView(scroll).setPositiveButton(android.R.string.ok,null).show();
    }
    private static String currentSource(SessionEntry e){
        if(Double.isFinite(e.counterCurrentMa()))return e.counterTime()<e.rateTime()?"Charge counter (partial)":"Charge counter";
        return Double.isFinite(e.averageCurrentMa())?"Power samples":"—";
    }

    private void pair(LinearLayout c,String label,String a,String b){
        c.addView(text(label,12,palette.muted,false));
        LinearLayout values=new LinearLayout(this);values.setPadding(0,dp(3),0,dp(10));
        values.addView(text(a,16,palette.fg,true),new LinearLayout.LayoutParams(0,-2,1));
        values.addView(text(b,16,palette.fg,true),new LinearLayout.LayoutParams(0,-2,1));c.addView(values);
    }
    private String chargeRate(SessionEntry entry){
        return ReadingFormat.levelRate(entry.levelRate());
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
            PlugTimes x=a.summary.plug,y=b.summary.plug;
            if(x!=null || y!=null){
                pair(metrics,"Charging time",x==null?"—":time(x.chargingMs),y==null?"—":time(y.chargingMs));
                pair(metrics,"At full or charge limit",x==null?"—":time(x.fullMs),y==null?"—":time(y.fullMs));
                if((x!=null && x.pausedMs(a.summary.duration)>0)||(y!=null && y.pausedMs(b.summary.duration)>0))
                    pair(metrics,"Paused or unknown",x==null?"—":time(x.pausedMs(a.summary.duration)),
                            y==null?"—":time(y.pausedMs(b.summary.duration)));
            }
            pair(metrics,"Charging speed",chargeRate(a),chargeRate(b));
            pair(metrics,"Estimated capacity",fmt(HardwareHealth.cells(this).capacity(a.capacity),"%.0f mAh"),fmt(HardwareHealth.cells(this).capacity(b.capacity),"%.0f mAh"));
            ChargeWear wa=ChargeWear.forSession(a),wb=ChargeWear.forSession(b);
            pair(metrics,"Full charge equivalents",fmt(wa.fullCharges(),"%.2f"),fmt(wb.fullCharges(),"%.2f"));
            pair(metrics,"Share added above 80%",fmt(wa.highShare(),"%.1f%%"),fmt(wb.highShare(),"%.1f%%"));
            pair(metrics,"Time from 80%",time(ChargeWear.timeFrom80(a)),time(ChargeWear.timeFrom80(b)));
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
        pair(metrics,"Average current",ReadingFormat.current(a.averageCurrentMa()),ReadingFormat.current(b.averageCurrentMa()));
        pair(metrics,"Current source",currentSource(a),currentSource(b));
        pair(metrics,"Counter change",ReadingFormat.counterChange(a.counterChange),ReadingFormat.counterChange(b.counterChange));
        pair(metrics,"Screen on",time(a.onMs),time(b.onMs));pair(metrics,"Screen off",time(a.offMs),time(b.offMs));
        pair(metrics,"Screen-on current",rate(a.screenMah(true),a.screenCovered(true)),rate(b.screenMah(true),b.screenCovered(true)));
        pair(metrics,"Screen-off current",rate(a.screenMah(false),a.screenCovered(false)),rate(b.screenMah(false),b.screenCovered(false)));
        pair(metrics,"Awake (screen off)",time(a.offAwakeMs),time(b.offAwakeMs));
        pair(metrics,"Deep sleep",time(a.offSleepMs),time(b.offSleepMs));
        pair(metrics,"Peak power",fmt(a.peakW,"%.2f W"),fmt(b.peakW,"%.2f W"));
        pair(metrics,"Peak temperature",fmt(a.maxTemp,"%.1f °C"),fmt(b.maxTemp,"%.1f °C"));
    }
}
