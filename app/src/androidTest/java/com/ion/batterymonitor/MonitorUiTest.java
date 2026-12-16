package com.ion.batterymonitor;

import android.view.View;
import android.widget.LinearLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.ion.batterymonitor.monitoring.MonitoringEngine;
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

    @Test public void estimatesFitOneRowOnNarrowScreens(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                UsagePanel cards=new UsagePanel(activity);
                LinearLayout row=(LinearLayout)cards.getChildAt(3);
                for(int i=0;i<3;i++){
                    LinearLayout cell=(LinearLayout)row.getChildAt(i);
                    assertEquals(2,cell.getChildCount());
                    android.widget.TextView rate=(android.widget.TextView)cell.getChildAt(1);
                    assertEquals(ReadingFormat.levelRate(0),rate.getText().toString());
                    rate.setText(DrainDisplay.estimatedRate(12.34));
                }
                for(int screenDp:new int[]{320,360,412}){
                    int width=MinimalStyle.dp(activity,screenDp-36);
                    cards.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                    cards.layout(0,0,width,cards.getMeasuredHeight());
                    assertEquals(width,row.getWidth());
                    assertEquals(3,row.getChildCount());
                    for(int i=0;i<3;i++){
                        View cell=row.getChildAt(i);
                        assertTrue(cell.getWidth()>0 && cell.getLeft()>=0 && cell.getRight()<=width);
                        assertEquals(row.getChildAt(0).getTop(),cell.getTop());
                        assertEquals(row.getChildAt(0).getBottom(),cell.getBottom());
                        assertTrue(Math.abs(row.getChildAt(0).getWidth()-cell.getWidth())<=1);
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
                String[] totals={"Total","In deep sleep","Screen on","Screen off"};
                for(int i=0;i<totals.length;i++){
                    LinearLayout row=(LinearLayout)cards.getChildAt(i/2);
                    assertEquals(2,row.getChildCount());
                    LinearLayout card=(LinearLayout)row.getChildAt(i%2);
                    assertEquals(totals[i],((android.widget.TextView)card.getChildAt(0)).getText().toString());
                    assertEquals(3,card.getChildCount());
                }
                LinearLayout heading=(LinearLayout)cards.getChildAt(2);
                assertEquals("Estimates",((android.widget.TextView)heading.getChildAt(0)).getText().toString());
                LinearLayout estimates=(LinearLayout)cards.getChildAt(3);
                assertEquals(LinearLayout.HORIZONTAL,estimates.getOrientation());
                assertEquals(3,estimates.getChildCount());
                String[] labels={"Screen on","Screen off (awake)","Deep sleep"};
                for(int i=0;i<labels.length;i++){
                    LinearLayout card=(LinearLayout)estimates.getChildAt(i);
                    assertEquals(labels[i],((android.widget.TextView)card.getChildAt(0)).getText().toString());
                    LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)card.getLayoutParams();
                    assertEquals(0,params.width);
                    assertEquals(1f,params.weight,0f);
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
