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

    @Test public void onlyLivePagesSubscribeAndRecreationKeepsTheSelectedTab(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                LinearLayout nav=activity.findViewById(R.id.ion_tabs);
                assertEquals(MinimalStyle.dp(activity,52),nav.getLayoutParams().height);
                assertEquals(4,nav.getChildCount());
                assertTrue(activity.observingLiveReadings());
                for(int i=1;i<4;i++){
                    nav.getChildAt(i).performClick();
                    assertTrue(nav.getChildAt(i).isSelected());
                    assertFalse(activity.observingLiveReadings());
                }
                nav.getChildAt(0).performClick();
                assertTrue(activity.observingLiveReadings());
                nav.getChildAt(3).performClick();
                activity.findViewById(R.id.ion_calibration).performClick();
                assertTrue(nav.getChildAt(3).isSelected());
                assertTrue(activity.observingLiveReadings());
                nav.getChildAt(2).performClick();
                assertFalse(activity.observingLiveReadings());
            });
            scenario.recreate();
            scenario.onActivity(activity->{
                LinearLayout nav=activity.findViewById(R.id.ion_tabs);
                assertTrue(nav.getChildAt(2).isSelected());
                assertFalse(activity.observingLiveReadings());
                nav.getChildAt(0).performClick();
                MonitoringSwitch toggle=activity.findViewById(R.id.ion_monitoring);
                assertEquals(MonitoringEngine.get(activity).isRecording(),toggle.isChecked());
            });
        }
    }
}
