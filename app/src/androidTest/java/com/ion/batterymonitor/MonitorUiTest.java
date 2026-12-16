package com.ion.batterymonitor;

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
    @Test public void switchOnlyRequestsChangesForUserActions() {
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                MonitoringSwitch toggle=new MonitoringSwitch(activity);
                List<Boolean> requests=new ArrayList<>();
                toggle.onRequest(requests::add);
                toggle.display(false);
                toggle.performClick();
                toggle.display(false); // Permission denied.
                assertFalse(toggle.isChecked());
                assertEquals("Off",toggle.getText().toString());
                toggle.display(true); // Service confirmed a start.
                assertTrue(toggle.isChecked());
                assertEquals("On",toggle.getText().toString());
                toggle.performClick();
                toggle.display(false);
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

    @Test public void onlyLivePagesSubscribeAndRecreationKeepsTheSelectedTab(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                LinearLayout nav=activity.findViewById(R.id.ion_tabs);
                assertEquals(MinimalStyle.dp(activity,52),nav.getLayoutParams().height);
                assertEquals(4,nav.getChildCount());
                android.view.View usage=activity.findViewById(R.id.ion_battery_usage);
                UsagePanel cards=activity.findViewById(R.id.ion_monitor_cards);
                assertTrue(cards.isShown());
                assertEquals(6,cards.getChildCount());
                assertEquals("Screen on · estimates",((android.widget.TextView)cards.getChildAt(2)).getText().toString());
                LinearLayout offHeader=(LinearLayout)cards.getChildAt(4);
                assertEquals("Screen off · estimates",((android.widget.TextView)offHeader.getChildAt(0)).getText().toString());
                for(int index:new int[]{0,1,3,5})
                    assertEquals(2,((LinearLayout)cards.getChildAt(index)).getChildCount());
                assertFalse(usage.isShown());
                assertTrue(usage.hasOnClickListeners());
                assertTrue(activity.observingLiveReadings());
                for(int i=1;i<4;i++){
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
            });
        }
    }
}
