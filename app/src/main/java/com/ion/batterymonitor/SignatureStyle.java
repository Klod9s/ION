package com.ion.batterymonitor;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.Drawable;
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
        Drawable body=primary
                ? new GlassButtonDrawable(dp(c,14),dp(c,1),danger?GlassButtonDrawable.Tint.RED:GlassButtonDrawable.Tint.fromAccent(ACCENT))
                : new GlassCard(dp(c,14),dp(c,1),ACCENT,true);
        return new RippleDrawable(ColorStateList.valueOf(0x22ffffff),body,
                surface(c,Color.WHITE,Color.WHITE,0,14));
    }
    static void button(Button b,boolean primary,boolean danger){
        b.setAllCaps(primary);
        b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
                new int[]{0xff8995a4,primary?Color.WHITE:danger?DANGER:FG}));
        b.setTextSize(primary?13:12);
        b.setTypeface(Typeface.DEFAULT,primary?Typeface.BOLD:Typeface.NORMAL);
        b.setLetterSpacing(primary?.04f:0f);
        b.setBackgroundTintList(null);b.setStateListAnimator(null);b.setElevation(0);
        b.setBackground(action(b.getContext(),primary,danger));
        b.setMinHeight(dp(b.getContext(),primary?52:48));b.setMinimumHeight(dp(b.getContext(),primary?52:48));
        b.setPadding(dp(b.getContext(),12),dp(b.getContext(),8),dp(b.getContext(),12),dp(b.getContext(),8));
    }
    /** Original ONYX Settings action: compact icon, faint accent fill and bold label. */
    static void settingsAction(Button b,int iconRes,boolean destructive){
        Context c=b.getContext();int tint=destructive?DANGER:ACCENT;
        b.setAllCaps(false);b.setTextSize(13);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setTextColor(tint);b.setLetterSpacing(0);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf((tint&0xffffff)|0x28000000),
                surface(c,(tint&0xffffff)|0x14000000,(tint&0xffffff)|0x14000000,tint,12),
                surface(c,Color.WHITE,Color.WHITE,0,12)));
        Drawable icon=c.getDrawable(iconRes);
        if(icon!=null){icon=icon.mutate();icon.setTint(tint);icon.setBounds(0,0,dp(c,18),dp(c,18));}
        b.setCompoundDrawablesRelative(icon,null,null,null);b.setCompoundDrawablePadding(dp(c,8));
        b.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);
        b.setPadding(dp(c,14),0,dp(c,14),0);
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
        if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(surface(c,DIALOG,DIALOG,0xff374658,16));
        TextView message=d.findViewById(android.R.id.message);
        if(message!=null)message.setTextColor(0xffd2dce8);
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            Button b=d.getButton(which);if(b==null)continue;
            b.setTextColor(which==AlertDialog.BUTTON_POSITIVE?(destructive?DANGER:ACCENT):0xff919eaf);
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
