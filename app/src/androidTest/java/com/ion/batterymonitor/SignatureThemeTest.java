package com.ion.batterymonitor;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.Gravity;
import android.util.TypedValue;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Switch;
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
        int previous=prefs.getInt(MinimalStyle.KEY,MinimalStyle.SIGNATURE);
        prefs.edit().putInt(MinimalStyle.KEY,MinimalStyle.SIGNATURE).apply();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                LinearLayout tabs=activity.findViewById(R.id.ion_tabs);
                assertTrue(activity.findViewById(R.id.ion_signature_logo) instanceof IonLogoView);
                TextView level=activity.findViewById(R.id.ion_battery_level);
                assertTrue(level.getBackground() instanceof BatteryLevelRing);
                TextView status=activity.findViewById(R.id.ion_battery_status);
                TextView power=activity.findViewById(R.id.ion_battery_power);
                LinearLayout flow=(LinearLayout)status.getParent();
                assertTrue(status.isShown() && power.isShown());
                assertSame(flow,power.getParent());
                android.content.res.Configuration config=activity.getResources().getConfiguration();
                android.util.DisplayMetrics metrics=activity.getResources().getDisplayMetrics();
                int powerSp=config.screenWidthDp/config.fontScale<325?26:34;
                assertEquals(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,16,metrics),status.getTextSize(),.5f);
                assertEquals(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,powerSp,metrics),power.getAutoSizeMaxTextSize(),1f);
                assertEquals(0,((LinearLayout.LayoutParams)level.getLayoutParams()).getMarginEnd());
                assertEquals(flow.getPaddingLeft(),flow.getPaddingRight());
                assertEquals(Gravity.CENTER_HORIZONTAL,flow.getGravity()&Gravity.HORIZONTAL_GRAVITY_MASK);
                assertEquals(Gravity.CENTER_HORIZONTAL,status.getGravity()&Gravity.HORIZONTAL_GRAVITY_MASK);
                assertEquals(Gravity.CENTER_HORIZONTAL,power.getGravity()&Gravity.HORIZONTAL_GRAVITY_MASK);
                Drawable page=((View)tabs.getParent()).getBackground();
                assertTrue(page instanceof SignatureSurface);
                Drawable backdrop=MinimalStyle.page(activity);
                Bitmap pixels=Bitmap.createBitmap(200,400,Bitmap.Config.ARGB_8888);
                backdrop.setBounds(0,0,200,400);
                backdrop.draw(new Canvas(pixels));
                int top=pixels.getPixel(190,48), side=pixels.getPixel(10,248);
                assertTrue(Color.red(top)>Color.red(pixels.getPixel(10,48))+12);
                assertTrue(Color.red(side)>Color.red(pixels.getPixel(190,248))+6);
                assertTrue(Color.red(top)>=Color.green(top) && Color.green(top)>Color.blue(top)+6);
                assertTrue(Color.red(side)>=Color.green(side) && Color.green(side)>Color.blue(side)+3);
                Drawable tile=MinimalStyle.card(activity);
                tile.setBounds(0,0,200,100);
                tile.draw(new Canvas(pixels));
                int center=pixels.getPixel(100,50);
                assertTrue(Color.red(center)>=Color.blue(center));
                assertTrue(Color.red(center)-Color.blue(center)<12);
                pixels.recycle();
                tabs.getChildAt(1).performClick();
                View importer=activity.findViewById(R.id.ion_session_import);
                View menu=activity.findViewById(R.id.ion_session_more);
                assertTrue(importer instanceof ImageButton && importer.hasOnClickListeners());
                assertTrue(menu instanceof ImageButton && menu.hasOnClickListeners());
                assertEquals("Import sessions",importer.getContentDescription().toString());
                assertEquals("More options",menu.getContentDescription().toString());
                tabs.getChildAt(3).performClick();
                assertThemePicker(activity,0);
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

    @Test public void signatureLogoFitsBothHeadersAndRemembersMotionPreference(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs=context.getSharedPreferences(MinimalStyle.PREF,Context.MODE_PRIVATE);
        boolean hadTheme=prefs.contains(MinimalStyle.KEY), hadMotion=prefs.contains(MinimalStyle.LOGO_MOTION);
        int theme=prefs.getInt(MinimalStyle.KEY,MinimalStyle.SIGNATURE);
        boolean motion=prefs.getBoolean(MinimalStyle.LOGO_MOTION,true);
        prefs.edit().putInt(MinimalStyle.KEY,MinimalStyle.SIGNATURE).remove(MinimalStyle.LOGO_MOTION).apply();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                IonLogoView logo=new IonLogoView(activity);
                int width=View.MeasureSpec.makeMeasureSpec(MinimalStyle.dp(activity,360),View.MeasureSpec.AT_MOST);
                for(int height:new int[]{479,480}){
                    logo.measure(width,View.MeasureSpec.makeMeasureSpec(MinimalStyle.dp(activity,height),View.MeasureSpec.AT_MOST));
                    assertEquals(MinimalStyle.dp(activity,height<480?78:156),logo.getMeasuredWidth());
                    assertEquals(MinimalStyle.dp(activity,height<480?40:80),logo.getMeasuredHeight(),2);
                }
                Switch toggle=activity.findViewById(R.id.ion_logo_motion);
                assertTrue(toggle.isChecked());
                toggle.performClick();
                assertFalse(prefs.getBoolean(MinimalStyle.LOGO_MOTION,true));
            });
            scenario.recreate();
            scenario.onActivity(activity->{
                Switch toggle=activity.findViewById(R.id.ion_logo_motion);
                assertFalse(toggle.isChecked());
                toggle.performClick();
                assertTrue(prefs.getBoolean(MinimalStyle.LOGO_MOTION,false));
            });
        }finally{
            SharedPreferences.Editor edit=prefs.edit();
            if(hadTheme)edit.putInt(MinimalStyle.KEY,theme);else edit.remove(MinimalStyle.KEY);
            if(hadMotion)edit.putBoolean(MinimalStyle.LOGO_MOTION,motion);else edit.remove(MinimalStyle.LOGO_MOTION);
            edit.apply();
        }
    }

    @Test public void batteryRingTracksEmptyQuarterAndFullLevels(){
        BatteryLevelRing ring=new BatteryLevelRing();
        ring.setBounds(0,0,100,100);
        Bitmap pixels=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888);
        try{
            Canvas canvas=new Canvas(pixels);
            ring.draw(canvas);
            int track=pixels.getPixel(82,17);
            assertEquals(MinimalStyle.YELLOW.line,track);
            ring.setLevel(2500);
            ring.draw(canvas);
            assertTrue(Color.red(pixels.getPixel(82,17))>220);
            assertEquals(track,pixels.getPixel(17,82));
            ring.setLevel(10000);
            ring.draw(canvas);
            assertTrue(Color.red(pixels.getPixel(17,82))>220);
            assertEquals(0,Color.alpha(pixels.getPixel(50,50)));
        }finally{pixels.recycle();}
    }

    private static void assertThemePicker(MainActivity activity,int selected){
        LinearLayout strip=activity.findViewById(R.id.ion_theme_picker);
        assertTrue(strip.isShown());
        assertEquals(LinearLayout.HORIZONTAL,strip.getOrientation());
        assertEquals(3,strip.getChildCount());
        String[] names={"ION","Light","Dark"};
        for(int i=0;i<names.length;i++){
            TextView choice=(TextView)strip.getChildAt(i);
            assertEquals(names[i],choice.getText().toString());
            assertEquals(i==selected,choice.isSelected());
            assertTrue(choice.hasOnClickListeners());
            assertEquals(1f,((LinearLayout.LayoutParams)choice.getLayoutParams()).weight,0f);
        }
    }

    @Test public void firstInstallUsesLightAndUpdatesPreserveTheOldDefault(){
        assertEquals(MinimalStyle.LIGHT,MinimalStyle.initialTheme(100,100));
        assertEquals(MinimalStyle.SIGNATURE,MinimalStyle.initialTheme(100,200));
    }

    @Test public void pickerSwitchesThemesAndMinimalSessionsKeepTextActions() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs=context.getSharedPreferences(MinimalStyle.PREF,Context.MODE_PRIVATE);
        boolean hadTheme=prefs.contains(MinimalStyle.KEY);
        int previous=prefs.getInt(MinimalStyle.KEY,0);
        try{
            prefs.edit().remove(MinimalStyle.KEY).apply();
            android.content.pm.PackageInfo app=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            int initial=MinimalStyle.initialTheme(app.firstInstallTime,app.lastUpdateTime);
            assertEquals(initial,MinimalStyle.choice(context));
            assertEquals(initial,prefs.getInt(MinimalStyle.KEY,0));
            prefs.edit().putInt(MinimalStyle.KEY,0).apply();
            int migrated=MinimalStyle.choice(context);
            assertTrue(migrated==MinimalStyle.LIGHT || migrated==MinimalStyle.DARK);
            assertEquals(migrated,prefs.getInt(MinimalStyle.KEY,0));
            prefs.edit().putInt(MinimalStyle.KEY,MinimalStyle.LIGHT).apply();
            try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
                for(int i=1;i<=2;i++){
                    int selected=i;
                    scenario.onActivity(activity->{
                        assertNull(activity.findViewById(R.id.ion_signature_logo));
                        assertNull(activity.findViewById(R.id.ion_logo_motion));
                        LinearLayout tabs=activity.findViewById(R.id.ion_tabs);
                        tabs.getChildAt(1).performClick();
                        TextView importer=activity.findViewById(R.id.ion_session_import);
                        TextView menu=activity.findViewById(R.id.ion_session_more);
                        assertEquals("Import",importer.getText().toString());
                        assertEquals("More",menu.getText().toString());
                        tabs.getChildAt(3).performClick();
                        assertThemePicker(activity,selected);
                        LinearLayout strip=activity.findViewById(R.id.ion_theme_picker);
                        strip.getChildAt((selected+1)%3).performClick();
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                }
                scenario.onActivity(activity->{
                    assertSame(MinimalStyle.YELLOW,MinimalStyle.palette(activity));
                    assertThemePicker(activity,0);
                });
            }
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
                assertEquals(0xff0e0e0e,colors.bg);
                assertEquals(0xff262625,colors.surface);
                assertEquals(0xff41403b,colors.line);
                assertEquals(0xffb8b7b1,colors.muted);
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
