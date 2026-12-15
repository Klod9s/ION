package com.ion.batterymonitor;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Tests mode visibility without executing su or changing a running session. */
@RunWith(AndroidJUnit4.class)
public final class AccessModeTest {
    @Test public void modePersistsAndGatesRootUi(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        boolean previous=AccessMode.root(c);
        try{
            AccessMode.setRoot(c,false);
            try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
                scenario.onActivity(a->{
                    ((LinearLayout)a.findViewById(R.id.ion_tabs)).getChildAt(3).performClick();
                    Button mode=a.findViewById(R.id.ion_access_mode);
                    assertTrue(mode.getText().toString().contains("Standard"));
                    assertEquals(View.GONE,a.findViewById(R.id.ion_root_insights).getVisibility());
                    AccessMode.setRoot(a,true);
                });
                scenario.recreate();
                scenario.onActivity(a->{
                    Button mode=a.findViewById(R.id.ion_access_mode);
                    assertTrue(mode.getText().toString().contains("Root"));
                    assertEquals(View.VISIBLE,a.findViewById(R.id.ion_root_insights).getVisibility());
                    AccessMode.setRoot(a,false);
                });
                scenario.recreate();
                scenario.onActivity(a->assertEquals(View.GONE,a.findViewById(R.id.ion_root_insights).getVisibility()));
            }
        }finally{AccessMode.setRoot(c,previous);}
    }
}
