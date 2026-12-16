package com.ion.batterymonitor.monitoring;

import android.app.Notification;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ion.batterymonitor.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Check the notification without starting or stopping a recording. */
@RunWith(AndroidJUnit4.class)
public final class MonitoringNotificationTest {
    @Test public void monitoringShowsOnlyStatusAndKeepsStopAction() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Notification notification=BatteryMonitorService.notification(context);
        assertEquals("Monitoring : On",notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString());
        assertNotNull(notification.contentIntent);
        assertTrue((notification.flags & Notification.FLAG_ONGOING_EVENT)!=0);
        assertEquals(1,notification.actions.length);
        assertEquals(context.getString(R.string.monitoring_stop),notification.actions[0].title.toString());
        assertNotNull(notification.actions[0].actionIntent);
    }
}
