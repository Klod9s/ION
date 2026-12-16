package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.widget.CompoundButton;
import java.util.function.Consumer;

/** The whole status pill is tappable. Only the service can confirm the checked state. */
final class MonitoringSwitch extends CompoundButton {
    private final MinimalStyle.Palette colors;
    private final GradientDrawable dot = new GradientDrawable();
    private Consumer<Boolean> request;
    private boolean initialized;

    public MonitoringSwitch(Context context) {
        super(context, null, 0);
        colors = MinimalStyle.palette(context);
        setButtonDrawable((Drawable) null);
        setSaveEnabled(false);
        setClickable(true);
        setFocusable(true);
        setContentDescription(context.getString(R.string.monitoring_switch));
        setTypeface(Typeface.DEFAULT_BOLD);
        setTextSize(10);
        setLetterSpacing(.08f);
        setSingleLine(true);
        setAllCaps(true);
        setGravity(Gravity.CENTER);
        setMinWidth(dp(80));
        setMinHeight(dp(48));
        setStateListAnimator(null);
        setBackgroundTintList(null);
        dot.setShape(GradientDrawable.OVAL);
        dot.setBounds(0, 0, dp(7), dp(7));
        setCompoundDrawablePadding(dp(8));
        setCompoundDrawablesRelative(dot, null, null, null);
        display(false);
    }

    void onRequest(Consumer<Boolean> request) { this.request = request; }

    @Override public void toggle() {
        if (isEnabled() && request != null) request.accept(!isChecked());
    }

    @Override public CharSequence getAccessibilityClassName() {
        return android.widget.Switch.class.getName();
    }

    void display(boolean recording) {
        if (initialized && isChecked() == recording) return;
        initialized = true;
        setChecked(recording);
        boolean signature = colors == MinimalStyle.YELLOW;
        setText(recording ? R.string.monitor_on : R.string.monitor_off);
        setTextColor(recording ? colors.accent : signature ? 0xffe3e1d9 : colors.fg);
        dot.setColor(recording ? colors.accent : colors.muted);
        Drawable body = signature
                ? new SignatureSurface(dp(50), dp(1), recording, false)
                : MinimalStyle.solid(getContext(), recording ? colors.selection : colors.surface,
                        recording ? colors.accent : colors.line, 50);
        // A compact ONYX-style face inside a full-height touch target.
        setBackground(new InsetDrawable(MinimalStyle.ripple(getContext(), body, 50),
                0, dp(10), 0, dp(10)));
        setPadding(dp(14), dp(16), dp(14), dp(16));
    }

    private int dp(int value) { return MinimalStyle.dp(getContext(), value); }
}
