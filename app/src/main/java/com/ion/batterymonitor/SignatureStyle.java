package com.ion.batterymonitor;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** Static ONYX-inspired visual tokens. No animations or monitoring dependencies. */
final class SignatureStyle {
    static final int BG=0xff0d121a, FG=0xffeef3f8, MUTED=0xff9baec2,
            ACCENT=0xffeaff00, DANGER=0xfff08787, DIALOG=0xff19212d;
    private SignatureStyle(){}
    static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable surface(Context c,int top,int bottom,int stroke,int radius){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{top,bottom});
        d.setCornerRadius(dp(c,radius)); if(stroke!=0)d.setStroke(dp(c,1),stroke);return d;
    }
    static Drawable page(Context c){
        return surface(c,0xff070c14,0xff04080e,0,0);
    }
    static Drawable card(Context c){
        return new GlassCard(dp(c,16),dp(c,1),ACCENT,false);
    }
    static Drawable action(Context c,boolean primary,boolean danger){
        if(!primary&&!danger)return new RippleDrawable(ColorStateList.valueOf(0x22ffffff),
                new GlassCard(dp(c,12),dp(c,1),ACCENT,true),null);
        int tint=danger?DANGER:ACCENT;
        GradientDrawable body=surface(c,danger?0xff48232e:primary?0xff41491d:0xff202c39,
                danger?0xff301b26:primary?0xff292f18:0xff141e2b,
                primary||danger?(danger?0x99f08787:0x99eaff00):0xff455567,12);
        return new RippleDrawable(ColorStateList.valueOf(danger?0x30f08787:0x30eaff00),body,null);
    }
    static void button(Button b,boolean primary,boolean danger){
        b.setAllCaps(false);b.setTextColor(danger?DANGER:primary?ACCENT:FG);
        b.setBackgroundTintList(null);b.setStateListAnimator(null);b.setElevation(0);
        b.setBackground(action(b.getContext(),primary,danger));
        b.setMinHeight(dp(b.getContext(),48));b.setMinimumHeight(dp(b.getContext(),48));
        b.setPadding(dp(b.getContext(),12),dp(b.getContext(),8),dp(b.getContext(),12),dp(b.getContext(),8));
    }
    static void input(EditText e){
        e.setTextColor(FG);e.setHintTextColor(MUTED);
        e.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
    }
    static AlertDialog.Builder dialog(Context c){
        return new AlertDialog.Builder(c,R.style.Theme_ION_Dialog);
    }
    static void decorate(AlertDialog d,boolean destructive){
        Context c=d.getContext();
        if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(new android.graphics.drawable.InsetDrawable(
                surface(c,0xff202b39,0xff171f2b,0xff374658,16),dp(c,12),dp(c,8),dp(c,12),dp(c,8)));
        TextView message=d.findViewById(android.R.id.message);
        if(message!=null)message.setTextColor(0xffd2dce8);
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            Button b=d.getButton(which);if(b==null)continue;
            b.setAllCaps(false);b.setTextColor(which==AlertDialog.BUTTON_POSITIVE?(destructive?DANGER:ACCENT):MUTED);
            b.setStateListAnimator(null);b.setElevation(0);
        }
    }
    /** Builder.show routes through one styling path; custom validated dialogs call decorate in onShow. */
    static final class Builder extends AlertDialog.Builder {
        private boolean destructive;
        Builder(Context c){super(c,R.style.Theme_ION_Dialog);}
        Builder destructive(){destructive=true;return this;}
        @Override public AlertDialog show(){
            AlertDialog d=create();d.setOnShowListener(x->decorate(d,destructive));d.show();return d;
        }
    }
}
