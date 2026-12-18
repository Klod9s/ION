package com.ion.batterymonitor;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.concurrent.FutureTask;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.ion.batterymonitor.monitoring.MonitoringEngine;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** No service starts or permission changes. Safe to run with a session in progress. */
@RunWith(AndroidJUnit4.class)
public final class MonitorUiTest {
    @Test public void remindersStayDismissedWhenAndroidStillReportsRestrictions(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                android.content.SharedPreferences prefs=activity.getSharedPreferences("test_setup_reminders",0);
                prefs.edit().clear().apply();
                try{
                    List<String> opened=new ArrayList<>();
                    SetupReminders first=new SetupReminders(activity,prefs,()->opened.add("battery"),()->opened.add("usage"));
                    first.update(true,true);
                    assertEquals(View.VISIBLE,first.getChildAt(1).getVisibility());
                    first.findViewById(R.id.ion_dismiss_battery).performClick();
                    assertTrue(opened.isEmpty());
                    assertEquals(View.GONE,first.getChildAt(0).getVisibility());
                    assertEquals(View.GONE,first.getChildAt(1).getVisibility());
                    assertEquals(View.VISIBLE,first.getChildAt(2).getVisibility());
                    SetupReminders next=new SetupReminders(activity,prefs,()->opened.add("battery"),()->opened.add("usage"));
                    next.update(true,true);
                    assertTrue(next.hasDismissals());
                    assertEquals(View.GONE,next.getChildAt(0).getVisibility());
                    ((LinearLayout)next.getChildAt(2)).getChildAt(0).performClick();
                    next.findViewById(R.id.ion_dismiss_usage).performClick();
                    assertEquals(Arrays.asList("usage"),opened);
                    next.update(true,true);
                    assertEquals(View.GONE,next.getVisibility());
                    next.restore();
                    assertFalse(next.hasDismissals());
                    next.update(false,false);
                    assertEquals(View.GONE,next.getVisibility());
                    next.update(true,false);
                    assertEquals(View.VISIBLE,next.getVisibility());
                    assertEquals(View.VISIBLE,next.getChildAt(0).getVisibility());
                    assertEquals(View.GONE,next.getChildAt(2).getVisibility());
                    ((LinearLayout)next.getChildAt(0)).getChildAt(0).performClick();
                    assertEquals(Arrays.asList("usage","battery"),opened);
                }finally{prefs.edit().clear().apply();}
            });
        }
    }

    @Test public void switchOnlyRequestsChangesForUserActions() {
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                MonitoringSwitch toggle=new MonitoringSwitch(activity);
                List<Boolean> requests=new ArrayList<>();
                toggle.onRequest(requests::add);
                toggle.display(false);
                assertNotNull(toggle.getCompoundDrawablesRelative()[0]);
                assertEquals(android.widget.Switch.class.getName(),toggle.getAccessibilityClassName());
                toggle.performClick();
                assertFalse(toggle.isChecked());
                toggle.display(false); // Permission denied.
                assertFalse(toggle.isChecked());
                assertEquals("Off",toggle.getText().toString());
                toggle.display(true); // Service confirmed a start.
                assertTrue(toggle.isChecked());
                assertEquals("On",toggle.getText().toString());
                toggle.performClick();
                assertTrue(toggle.isChecked());
                toggle.display(false);
                toggle.setEnabled(false);
                toggle.toggle();
                assertEquals(Arrays.asList(true,false),requests);
            });
        }
    }

    @Test public void alertsAreIndependentBoundedAndDisabledUntilEnabled(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                LinearLayout fields=new LinearLayout(activity);
                MainActivity.AlertControl high=activity.new AlertControl(fields,R.string.alert_high_hint,"%",50,100,80,0);
                MainActivity.AlertControl hot=activity.new AlertControl(fields,R.string.alert_hot_hint," °C",35,60,45,42);
                assertEquals(0,high.value());
                assertFalse(high.slider.isEnabled());
                assertEquals(activity.getString(R.string.alert_off),high.label.getText().toString());
                high.toggle.performClick();
                assertEquals(80,high.value());
                high.up.performClick();
                assertEquals(81,high.value());
                assertTrue(high.label.getText().toString().endsWith("%"));
                high.slider.setProgress(100);
                assertFalse(high.up.isEnabled());
                high.down.performClick();
                assertEquals(99,high.value());
                high.slider.setProgress(50);
                assertFalse(high.down.isEnabled());
                high.toggle.performClick();
                assertEquals(0,high.value());
                assertEquals(42,hot.value());
                assertTrue(hot.label.getText().toString().endsWith("°C"));
            });
        }
    }

    private static BatterySnapshot reading(long time){
        return new BatterySnapshot(time,-100000,4000000,50,-100,4,30,"Discharging","test","µA");
    }

    private static Bitmap render(LiveGraph graph){
        Bitmap image=Bitmap.createBitmap(graph.getWidth(),graph.getHeight(),Bitmap.Config.ARGB_8888);
        graph.draw(new Canvas(image));
        return image;
    }

    @Test public void graphStartsFreshAndIgnoresReadingsQueuedBeforeReturn(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                LiveGraph graph=new LiveGraph(activity,Color.GRAY,Color.RED);
                graph.layout(0,0,360,144);
                Bitmap empty=render(graph);
                graph.add(reading(1000));
                graph.add(reading(2000));
                assertFalse(empty.sameAs(render(graph)));
                graph.reset(3000);
                graph.add(reading(2999));
                assertTrue(empty.sameAs(render(graph)));
                graph.add(reading(3000));
                assertFalse(empty.sameAs(render(graph)));
            });
        }
    }

    @Test
    public void usagePairsUseBothEdgesAndStackWhenCrowded() throws Exception {
        // Propagate layout assertion failures to JUnit without crashing the UI thread.
        FutureTask<Void> check=new FutureTask<>(this::checkUsagePairs,null);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(check);
        check.get();
    }

    private void checkUsagePairs(){
        Context context=new ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                R.style.Theme_ION_Signature);
        UsagePanel cards=new UsagePanel(context,new TextView(context));
        LinearLayout top=(LinearLayout)cards.getChildAt(0),screen=(LinearLayout)cards.getChildAt(1);
        LinearLayout split=(LinearLayout)top.getChildAt(1);
        View[] pairs={split.getChildAt(1),split.getChildAt(3),
                ((LinearLayout)top.getChildAt(0)).getChildAt(2),
                ((LinearLayout)screen.getChildAt(0)).getChildAt(2),
                ((LinearLayout)screen.getChildAt(1)).getChildAt(2)};
        for(int index=0;index<pairs.length;index++){
            LinearLayout row=(LinearLayout)pairs[index];
            TextView left=(TextView)row.getChildAt(0),right=(TextView)row.getChildAt(1);
            assertEquals(index<2?DrainDisplay.percent(0):ReadingFormat.counterChange(0),left.getText().toString());
            assertEquals(index<2?ReadingFormat.counterChange(0):ReadingFormat.time(0),right.getText().toString());
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            int gap=MinimalStyle.dp(context,8);
            int textWidth=(int)Math.ceil(android.text.Layout.getDesiredWidth(left.getText(),left.getPaint()))
                    +(int)Math.ceil(android.text.Layout.getDesiredWidth(right.getText(),right.getPaint()));
            for(int width:new int[]{textWidth+gap*3,textWidth,textWidth+gap*3}){
                row.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                row.layout(0,0,width,row.getMeasuredHeight());
                if(width==textWidth){
                    assertEquals(LinearLayout.VERTICAL,row.getOrientation());
                    assertTrue(right.getTop()>=left.getBottom());
                }else{
                    assertEquals(LinearLayout.HORIZONTAL,row.getOrientation());
                    assertEquals(0,left.getLeft());
                    assertEquals(width,right.getRight());
                    assertTrue(right.getPaddingStart()>=gap);
                }
            }
        }
    }

    @Test public void hourlyCardsMatchTheTwoColumnTotalsOnNarrowScreens(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                UsagePanel cards=new UsagePanel(activity,new TextView(activity));
                LinearLayout row=(LinearLayout)cards.getChildAt(3);
                assertEquals(2,row.getChildCount());
                for(int i=0;i<2;i++){
                    LinearLayout cell=(LinearLayout)row.getChildAt(i);
                    TextView rate=(TextView)cell.getChildAt(1);
                    assertEquals(ReadingFormat.levelRate(0),rate.getText().toString());
                    rate.setText(DrainDisplay.estimatedRate(123.45));
                }
                for(int screenDp:new int[]{320,360,412}){
                    int width=MinimalStyle.dp(activity,screenDp-36);
                    cards.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                    cards.layout(0,0,width,cards.getMeasuredHeight());
                    LinearLayout first=(LinearLayout)cards.getChildAt(0);
                    for(int j=0;j<2;j++){
                        View cell=row.getChildAt(j);
                        assertEquals(first.getChildAt(j).getLeft(),cell.getLeft());
                        assertEquals(first.getChildAt(j).getRight(),cell.getRight());
                        assertTrue(cell.getHeight()>=MinimalStyle.dp(activity,84));
                    }
                }
            });
        }
    }

    @Test public void onlyLivePagesSubscribeAndRecreationKeepsTheSelectedTab(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                LinearLayout nav=activity.findViewById(R.id.ion_tabs);
                assertEquals(MinimalStyle.dp(activity,52),nav.getLayoutParams().height);
                String[] expectedTabs={"Monitor","Sessions","Health","Settings","About"};
                assertEquals(expectedTabs.length,nav.getChildCount());
                for(int i=0;i<expectedTabs.length;i++){
                    assertEquals(expectedTabs[i],nav.getChildAt(i).getContentDescription().toString());
                }
                android.view.View usage=activity.findViewById(R.id.ion_battery_usage);
                UsagePanel cards=activity.findViewById(R.id.ion_monitor_cards);
                assertTrue(cards.isShown());
                assertEquals(4,cards.getChildCount());
                LinearLayout top=(LinearLayout)cards.getChildAt(0);
                assertEquals(2,top.getChildCount());
                LinearLayout total=(LinearLayout)top.getChildAt(0);
                assertEquals("Total",((TextView)total.getChildAt(0)).getText().toString());
                assertTrue(total.hasOnClickListeners());
                LinearLayout split=(LinearLayout)top.getChildAt(1);
                assertEquals(4,split.getChildCount());
                assertEquals("Awake (screen off)",((TextView)split.getChildAt(0)).getText().toString());
                assertEquals("Deep sleep",((TextView)split.getChildAt(2)).getText().toString());
                assertTrue("Estimates".equalsIgnoreCase(((TextView)cards.getChildAt(2)).getText().toString()));
                String[] labels={"Screen on","Screen off (combined)"};
                for(int index:new int[]{1,3}){
                    LinearLayout row=(LinearLayout)cards.getChildAt(index);
                    assertEquals(2,row.getChildCount());
                    for(int i=0;i<labels.length;i++){
                        LinearLayout card=(LinearLayout)row.getChildAt(i);
                        assertEquals(labels[i],((TextView)card.getChildAt(0)).getText().toString());
                        assertEquals(index==1?3:2,card.getChildCount());
                        LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)card.getLayoutParams();
                        assertEquals(0,params.width);
                        assertEquals(1f,params.weight,0f);
                    }
                }
                assertFalse(usage.isShown());
                assertTrue(usage.hasOnClickListeners());
                assertTrue(activity.observingLiveReadings());
                for(int i=1;i<expectedTabs.length;i++){
                    nav.getChildAt(i).performClick();
                    assertTrue(nav.getChildAt(i).isSelected());
                    assertEquals(i==2,usage.isShown());
                    assertFalse(cards.isShown());
                    assertFalse(activity.observingLiveReadings());
                }
                nav.getChildAt(0).performClick();
                assertTrue(activity.observingLiveReadings());
                nav.getChildAt(3).performClick();
                android.widget.Button alerts=activity.findViewById(R.id.ion_alerts);
                assertTrue(alerts.isShown());
                assertTrue(alerts.hasOnClickListeners());
                assertEquals(activity.getString(R.string.alerts_title),alerts.getText().toString());
                assertFalse(activity.observingLiveReadings());
                nav.getChildAt(2).performClick();
                assertFalse(activity.observingLiveReadings());
            });
            scenario.recreate();
            scenario.onActivity(activity->{
                LinearLayout nav=activity.findViewById(R.id.ion_tabs);
                assertTrue(nav.getChildAt(2).isSelected());
                assertTrue(activity.findViewById(R.id.ion_battery_usage).isShown());
                assertFalse(activity.findViewById(R.id.ion_monitor_cards).isShown());
                assertFalse(activity.observingLiveReadings());
                nav.getChildAt(0).performClick();
                MonitoringSwitch toggle=activity.findViewById(R.id.ion_monitoring);
                assertEquals(MonitoringEngine.get(activity).isRecording(),toggle.isChecked());
                nav.getChildAt(4).performClick();
            });
            scenario.recreate();
            scenario.onActivity(activity->{
                LinearLayout nav=activity.findViewById(R.id.ion_tabs);
                assertTrue(nav.getChildAt(4).isSelected());
                assertFalse(activity.findViewById(R.id.ion_monitor_cards).isShown());
                assertFalse(activity.observingLiveReadings());
            });
        }
    }
}
