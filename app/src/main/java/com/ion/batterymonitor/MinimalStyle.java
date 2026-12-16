package com.ion.batterymonitor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.TextView;

/** Shared native palettes and surfaces for Minimal and Signature. */
final class MinimalStyle {
    static final String PREF="appearance", KEY="theme";
    static final int SYSTEM=0,LIGHT=1,DARK=2,SIGNATURE=3;
    static final class Palette {
        final int bg,surface,fg,muted,line,accent,onAccent,selection,danger,ripple;
        Palette(int bg,int surface,int fg,int muted,int line,int accent,int onAccent,int selection,int danger,int ripple){
            this.bg=bg;this.surface=surface;this.fg=fg;this.muted=muted;this.line=line;
            this.accent=accent;this.onAccent=onAccent;this.selection=selection;this.danger=danger;this.ripple=ripple;
        }
    }
    private static final Palette DAY=new Palette(0xffffffff,0xfffafafa,0xff000000,0xff595959,0xffd4d4d4,0xff000000,0xffffffff,0xffe6e6e6,0xffb3261e,0x16000000);
    private static final Palette NIGHT=new Palette(0xff101010,0xff191919,0xffffffff,0xffb0b0b0,0xff353535,0xffffffff,0xff101010,0xff282828,0xffff9292,0x22ffffff);
    static final Palette YELLOW=new Palette(0xff0c0b03,0xff242006,0xfffffdf2,0xffd1c58d,0xff5b5018,0xffffea00,0xff141300,0xff493e04,0xffff858e,0x29ffea00);
    static int choice(Context c){int value=c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getInt(KEY,SYSTEM);return value>=SYSTEM&&value<=SIGNATURE?value:SYSTEM;}
    static boolean requestedLight(Context c){int choice=choice(c);return choice==LIGHT||(choice==SYSTEM&&(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)!=Configuration.UI_MODE_NIGHT_YES);}
    static void apply(Activity a){a.setTheme(choice(a)==SIGNATURE?R.style.Theme_ION_Signature:requestedLight(a)?R.style.Theme_ION_Light:R.style.Theme_ION);}
    static void systemBars(Activity a){
        Palette p=palette(a);
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.view.WindowInsetsController controller=a.getWindow().getInsetsController();
            if(controller!=null){
                int mask=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(p==DAY?mask:0,mask);
            }
        }else{
            View decor=a.getWindow().getDecorView();
            int mask=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility((decor.getSystemUiVisibility()&~mask)|(p==DAY?mask:0));
        }
    }
    static Palette palette(Context c){
        TypedValue value=new TypedValue();
        if(!c.getTheme().resolveAttribute(android.R.attr.colorAccent,value,true))return NIGHT;
        return value.data==YELLOW.accent?YELLOW:value.data==DAY.accent?DAY:NIGHT;
    }
    static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable solid(Context c,int color,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));
        if(stroke!=0)d.setStroke(dp(c,1),stroke);return d;
    }
    private static GradientDrawable gradient(Context c,int radius,int outline,int... stops){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,stops);
        d.setCornerRadius(dp(c,radius));
        if(outline!=0)d.setStroke(dp(c,1),outline);
        return d;
    }
    // Let the lower-right edge pick up the accent, as on the ONYX reading cards.
    private static Drawable goldSurface(Context c,int radius,int outline,int top,int middle,int bottom){
        GradientDrawable base=gradient(c,radius,outline,top,middle,bottom);
        base.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        GradientDrawable gleam=gradient(c,radius,0,0x16ffdf00,0x00ffdf00);
        gleam.setOrientation(GradientDrawable.Orientation.BR_TL);
        return new android.graphics.drawable.LayerDrawable(new Drawable[]{base,gleam});
    }
    static Drawable page(Context c){
        Palette p=palette(c);
        return p==YELLOW?gradient(c,0,0,0xff1e1902,p.bg,0xff080702):solid(c,p.bg,0,0);
    }
    static Drawable card(Context c){
        Palette p=palette(c);
        return p==YELLOW?goldSurface(c,16,p.line,0xff322b06,p.surface,0xff171402):solid(c,p.surface,p.line,6);
    }
    static Drawable highlight(Context c){
        return gradient(c,18,0xffa68c12,0xff554703,0xff362d02,0xff211c02);
    }
    static Drawable floating(Context c,int radius){
        Palette p=palette(c);
        return p==YELLOW?goldSurface(c,18,0xff786717,0xff383006,p.surface,0xff1d1903):solid(c,p.surface,p.line,radius);
    }
    static Drawable ripple(Context c,Drawable body,int radius){
        return new RippleDrawable(ColorStateList.valueOf(palette(c).ripple),body,solid(c,Color.WHITE,0,radius));
    }
    static ImageButton icon(Context c,int drawable,String description,View.OnClickListener click) {
        ImageButton b=new ImageButton(c);
        b.setImageResource(drawable);
        b.setColorFilter(palette(c)==YELLOW?YELLOW.accent:palette(c).muted);
        b.setBackground(ripple(c,null,24));
        b.setContentDescription(description);
        b.setTooltipText(description);
        b.setPadding(dp(c,13),dp(c,13),dp(c,13),dp(c,13));
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        b.setOnClickListener(click);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(c,48),dp(c,48)));
        return b;
    }
    static LinearLayout heading(Context c,String title,String help) {
        return headingWithInfo(c,title,help==null?null:()->help);
    }
    // Resolve report details on tap, after asynchronous app data has arrived.
    static LinearLayout headingWithInfo(Context c,String title,java.util.function.Supplier<String> help) {
        LinearLayout row=new LinearLayout(c);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView label=new TextView(c);
        label.setText(title);
        label.setTextColor(palette(c).fg);
        label.setTextSize(15);
        label.setTypeface(null,Typeface.BOLD);
        row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        if(help!=null) {
            row.addView(icon(c,R.drawable.ic_setting_info,title+" information",v->
                    new Builder(c).setTitle(title).setMessage(help.get()).setPositiveButton(android.R.string.ok,null).show()));
        } else label.setPadding(0,dp(c,4),0,dp(c,6));
        return row;
    }
    static void button(Button b,boolean primary,boolean danger){
        Context c=b.getContext();Palette p=palette(c);int fill=primary?(danger?p.danger:p.selection):p.surface;
        int fg=primary?(danger?(p==DAY?Color.WHITE:0xff161616):p.accent):danger?p.danger:p.fg;
        if(p==YELLOW&&primary&&!danger){fill=p.accent;fg=p.onAccent;}
        b.setAllCaps(false);b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{p==YELLOW&&primary?p.onAccent:p.muted,fg}));
        b.setTextSize(13);b.setTypeface(Typeface.DEFAULT,primary?Typeface.BOLD:Typeface.NORMAL);b.setLetterSpacing(0);
        b.setBackgroundTintList(null);b.setStateListAnimator(null);b.setElevation(0);
        int radius=p==YELLOW?12:6;
        Drawable shape=solid(c,fill,primary?(danger?p.danger:p.accent):p.line,radius);
        b.setBackground(p==YELLOW&&primary?new RippleDrawable(ColorStateList.valueOf(0x30000000),shape,null):ripple(c,shape,radius));
        b.setMinHeight(dp(c,48));b.setMinimumHeight(dp(c,48));b.setPadding(dp(c,12),dp(c,8),dp(c,12),dp(c,8));
    }
    static void settingsAction(Button b,int iconRes,boolean destructive){
        Context c=b.getContext();Palette p=palette(c);int tint=destructive?p.danger:p.fg;
        b.setAllCaps(false);b.setTextSize(14);b.setTypeface(Typeface.DEFAULT,Typeface.NORMAL);b.setTextColor(tint);b.setLetterSpacing(0);
        b.setBackground(ripple(c,null,6));
        Drawable icon=c.getDrawable(iconRes);
        if(icon!=null){icon=icon.mutate();icon.setTint(destructive?p.danger:p==YELLOW?p.accent:p.muted);icon.setBounds(0,0,dp(c,18),dp(c,18));}
        b.setCompoundDrawablesRelative(icon,null,null,null);b.setCompoundDrawablePadding(dp(c,10));
        b.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);b.setPadding(dp(c,4),0,dp(c,4),0);
    }
    static void input(EditText e){Palette p=palette(e.getContext());e.setTextColor(p.fg);e.setHintTextColor(p.muted);e.setBackgroundTintList(ColorStateList.valueOf(p.accent));}
    static void decorate(AlertDialog d,boolean destructive){
        Context c=d.getContext();Palette p=palette(c);
        if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(floating(c,6));
        TextView message=d.findViewById(android.R.id.message);if(message!=null)message.setTextColor(p.fg);
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            Button b=d.getButton(which);if(b==null)continue;
            b.setAllCaps(false);b.setTextColor(which==AlertDialog.BUTTON_POSITIVE?(destructive?p.danger:p.accent):p.muted);
            b.setBackgroundTintList(null);b.setStateListAnimator(null);b.setElevation(0);b.setBackground(ripple(c,null,6));
        }
    }
    static final class Builder extends AlertDialog.Builder {
        private boolean destructive;
        Builder(Context c){super(c,palette(c)==YELLOW?R.style.Theme_ION_Signature_Dialog:palette(c)==DAY?R.style.Theme_ION_Light_Dialog:R.style.Theme_ION_Dialog);}
        Builder destructive(){destructive=true;return this;}
        @Override public AlertDialog show(){AlertDialog d=create();d.setOnShowListener(x->decorate(d,destructive));d.show();return d;}
    }
}
