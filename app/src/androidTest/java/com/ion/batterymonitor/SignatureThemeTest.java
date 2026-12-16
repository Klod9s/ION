package com.ion.batterymonitor;

import android.app.AlertDialog;
import android.view.ContextThemeWrapper;
import android.widget.Button;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SignatureThemeTest {
    @Test public void signatureControlsAndDialogsUseTheSamePalette(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                ContextThemeWrapper themed=new ContextThemeWrapper(activity,R.style.Theme_ION_Signature);
                MinimalStyle.Palette colors=MinimalStyle.palette(themed);
                assertEquals(0xffffea00,colors.accent);
                assertEquals(0xff0c0b03,colors.bg);
                assertEquals(0xff242006,colors.surface);
                assertEquals(0xff5b5018,colors.line);
                assertEquals(0xffd1c58d,colors.muted);
                Button selected=new Button(themed);
                MinimalStyle.button(selected,true,false);
                assertEquals(colors.onAccent,selected.getCurrentTextColor());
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
