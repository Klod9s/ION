package com.ion.batterymonitor;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.LinearLayout;
import androidx.test.platform.app.InstrumentationRegistry;
import android.view.ContextThemeWrapper;
import android.widget.Button;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SignatureThemeTest {
    @Test public void signatureBackdropHasTwoVisibleLightsAndSettingsStayOpen(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs=context.getSharedPreferences(MinimalStyle.PREF,Context.MODE_PRIVATE);
        boolean hadTheme=prefs.contains(MinimalStyle.KEY);
        int previous=prefs.getInt(MinimalStyle.KEY,MinimalStyle.SYSTEM);
        prefs.edit().putInt(MinimalStyle.KEY,MinimalStyle.SIGNATURE).apply();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                LinearLayout tabs=activity.findViewById(R.id.ion_tabs);
                Drawable page=((View)tabs.getParent()).getBackground();
                assertTrue(page instanceof SignatureSurface);
                Drawable backdrop=MinimalStyle.page(activity);
                Bitmap pixels=Bitmap.createBitmap(200,400,Bitmap.Config.ARGB_8888);
                backdrop.setBounds(0,0,200,400);
                backdrop.draw(new Canvas(pixels));
                assertTrue(Color.green(pixels.getPixel(190,48)) > Color.green(pixels.getPixel(10,48))+15);
                assertTrue(Color.red(pixels.getPixel(10,248)) > Color.red(pixels.getPixel(190,248))+10);
                pixels.recycle();
                tabs.getChildAt(3).performClick();
                View alerts=activity.findViewById(R.id.ion_alerts);
                View access=activity.findViewById(R.id.ion_access_mode);
                assertTrue(alerts.isShown());
                assertTrue(access.isShown());
                View card=(View)alerts.getParent().getParent();
                assertTrue(card.getBackground() instanceof SignatureSurface);
                assertSame(card,access.getParent().getParent());
            });
        }finally{
            if(hadTheme)prefs.edit().putInt(MinimalStyle.KEY,previous).apply();
            else prefs.edit().remove(MinimalStyle.KEY).apply();
        }
    }

    @Test public void signatureControlsAndDialogsUseTheSamePalette(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                ContextThemeWrapper themed=new ContextThemeWrapper(activity,R.style.Theme_ION_Signature);
                MinimalStyle.Palette colors=MinimalStyle.palette(themed);
                assertEquals(0xffffea00,colors.accent);
                assertEquals(0xff0b0b09,colors.bg);
                assertEquals(0xff1a1a16,colors.surface);
                assertEquals(0xff393932,colors.line);
                assertEquals(0xffaaa99f,colors.muted);
                Button selected=new Button(themed);
                MinimalStyle.button(selected,true,false);
                assertEquals(colors.accent,selected.getCurrentTextColor());
                for(boolean destructive:new boolean[]{false,true}){
                    MinimalStyle.Builder b=new MinimalStyle.Builder(themed);
                    if(destructive)b.destructive();
                    AlertDialog dialog=b.setTitle("Test").setPositiveButton(android.R.string.ok,null).create();
                    try{
                        dialog.show();
                        MinimalStyle.decorate(dialog,destructive);
                        assertSame(colors,MinimalStyle.palette(dialog.getContext()));
                        assertEquals(destructive?colors.danger:colors.accent,
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).getCurrentTextColor());
                    }finally{dialog.dismiss();}
                }
            });
        }
    }
}
