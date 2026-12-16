package com.ion.batterymonitor;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.widget.Switch;
import java.util.function.Consumer;

/** Native touch, drag and accessibility support. Only the service confirms a change. */
final class MonitoringSwitch extends Switch {
    private boolean syncing;

    public MonitoringSwitch(Context context) {
        super(context);
        MinimalStyle.Palette colors=MinimalStyle.palette(context);
        setSaveEnabled(false);
        setContentDescription(context.getString(R.string.monitoring_switch));
        setTextColor(colors.fg);
        setTextSize(13);
        setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        setShowText(false);
        setSplitTrack(false);
        GradientDrawable track=MinimalStyle.solid(context,Color.WHITE,0,10);
        track.setSize(dp(36),dp(20));
        setTrackDrawable(track);
        GradientDrawable thumb=MinimalStyle.solid(context,Color.WHITE,0,8);
        thumb.setSize(dp(16),dp(16));
        setThumbDrawable(new InsetDrawable(thumb,dp(2)));
        setSwitchMinWidth(dp(36));
        setSwitchPadding(dp(8));
        int[][] states={{android.R.attr.state_checked},{}};
        setThumbTintList(new ColorStateList(states,new int[]{colors.accent,colors.muted}));
        setTrackTintList(new ColorStateList(states,new int[]{colors==MinimalStyle.YELLOW?0xff80751c:colors.bg==Color.WHITE?0xff848484:0xff828282,colors.line}));
        setPadding(dp(8),dp(1),dp(2),dp(1));
        setMinimumHeight(dp(48));
        setBackground(MinimalStyle.ripple(context,null,8));
    }

    void onRequest(Consumer<Boolean> request) {
        setOnCheckedChangeListener((button,enabled)->{
            if(!syncing) request.accept(enabled);
        });
    }

    void display(boolean recording) {
        syncing=true;
        setChecked(recording);
        setText(recording?R.string.monitor_on:R.string.monitor_off);
        syncing=false;
    }

    private int dp(int value) { return MinimalStyle.dp(getContext(),value); }
}
