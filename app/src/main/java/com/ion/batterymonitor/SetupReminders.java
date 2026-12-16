package com.ion.batterymonitor;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Dismissing a suggestion never changes or substitutes for an Android permission. */
final class SetupReminders extends LinearLayout {
    private static final String BATTERY = "dismiss_battery_setup";
    private static final String USAGE = "dismiss_usage_setup";
    private final SharedPreferences prefs;
    private final View battery, usage, divider;

    SetupReminders(Context context, SharedPreferences prefs, Runnable openBattery, Runnable openUsage) {
        super(context);
        this.prefs = prefs;
        setOrientation(VERTICAL);
        setBackground(MinimalStyle.card(context));
        setVisibility(GONE);
        battery = row(R.string.setup_battery, R.string.setup_battery_detail, openBattery,
                BATTERY, R.string.dismiss_battery, R.id.ion_dismiss_battery);
        addView(battery);
        divider = new View(context);
        divider.setBackgroundColor(MinimalStyle.palette(context).line);
        LayoutParams line = new LayoutParams(-1, dp(1));
        line.setMargins(dp(14), 0, dp(14), 0);
        addView(divider, line);
        usage = row(R.string.setup_usage, R.string.setup_usage_detail, openUsage,
                USAGE, R.string.dismiss_usage, R.id.ion_dismiss_usage);
        addView(usage);
    }

    private View row(int title, int detail, Runnable open, String key, int description, int id) {
        Context c = getContext();
        MinimalStyle.Palette colors = MinimalStyle.palette(c);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout copy = new LinearLayout(c);
        copy.setOrientation(VERTICAL);
        copy.setBackground(MinimalStyle.ripple(c, null, 10));
        copy.setPaddingRelative(dp(14), dp(10), 0, dp(10));
        copy.setMinimumHeight(dp(48));
        copy.setFocusable(true);
        copy.setOnClickListener(v -> open.run());
        TextView label = new TextView(c);
        label.setText(title);
        label.setTextSize(13);
        label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        label.setTextColor(colors.fg);
        copy.addView(label);
        TextView hint = new TextView(c);
        hint.setText(detail);
        hint.setTextSize(11);
        hint.setTextColor(colors.muted);
        copy.addView(hint);
        row.addView(copy, new LayoutParams(0, -2, 1));
        ImageButton close = MinimalStyle.icon(c, R.drawable.ic_dismiss, c.getString(description), v -> {
            prefs.edit().putBoolean(key, true).apply();
            row.setVisibility(GONE);
            updateContainer();
        });
        close.setId(id);
        row.addView(close);
        return row;
    }

    void update(boolean needsBattery, boolean needsUsage) {
        battery.setVisibility(needsBattery && !prefs.getBoolean(BATTERY, false) ? VISIBLE : GONE);
        usage.setVisibility(needsUsage && !prefs.getBoolean(USAGE, false) ? VISIBLE : GONE);
        updateContainer();
    }

    private void updateContainer() {
        boolean first = battery.getVisibility() == VISIBLE;
        boolean second = usage.getVisibility() == VISIBLE;
        divider.setVisibility(first && second ? VISIBLE : GONE);
        setVisibility(first || second ? VISIBLE : GONE);
    }

    boolean hasDismissals() {
        return prefs.getBoolean(BATTERY, false) || prefs.getBoolean(USAGE, false);
    }

    void restore() { prefs.edit().remove(BATTERY).remove(USAGE).apply(); }

    private int dp(int value) { return MinimalStyle.dp(getContext(), value); }
}
