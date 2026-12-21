package com.ion.batterymonitor;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Static gauge behind the accessible percentage text. Uses Android's 0–10000 drawable level. */
public final class BatteryLevelRing extends Drawable {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();

    /** RemoteViews accepts images but cannot instantiate the in-app drawable. */
    public static android.graphics.Bitmap widgetRing(android.content.Context context,double level){
        int px=Math.max(1,Math.min(320,MinimalStyle.dp(context,88)));
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(px,px,android.graphics.Bitmap.Config.ARGB_8888);
        BatteryLevelRing ring=new BatteryLevelRing();
        ring.setBounds(0,0,px,px);
        ring.setLevel(Double.isFinite(level)?(int)Math.round(100*level):0);
        ring.draw(new Canvas(bitmap));
        return bitmap;
    }

    BatteryLevelRing() {
        track.setStyle(Paint.Style.STROKE);
        track.setColor(MinimalStyle.YELLOW.line);
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override protected void onBoundsChange(Rect bounds) {
        if (bounds.isEmpty()) {
            arc.setEmpty();
            return;
        }
        float size = Math.min(bounds.width(), bounds.height());
        float stroke = size * .065f;
        float radius = (size - stroke) / 2 - 1;
        float x = bounds.exactCenterX(), y = bounds.exactCenterY();
        arc.set(x - radius, y - radius, x + radius, y + radius);
        track.setStrokeWidth(stroke);
        fill.setStrokeWidth(stroke);
        fill.setShader(new LinearGradient(arc.left, arc.bottom, arc.right, arc.top,
                0xffffc936, MinimalStyle.YELLOW.accent, Shader.TileMode.CLAMP));
    }

    @Override protected boolean onLevelChange(int level) {
        invalidateSelf();
        return true;
    }

    @Override public void draw(Canvas canvas) {
        if (arc.isEmpty()) return;
        canvas.drawOval(arc, track);
        if (getLevel() >= 10000) canvas.drawOval(arc, fill);
        else if (getLevel() > 0) canvas.drawArc(arc, -90, 360f * getLevel() / 10000, false, fill);
    }

    @Override public void setAlpha(int alpha) {
        track.setAlpha(alpha);
        fill.setAlpha(alpha);
        invalidateSelf();
    }
    @Override public int getAlpha() { return fill.getAlpha(); }
    @Override public void setColorFilter(ColorFilter filter) {
        track.setColorFilter(filter);
        fill.setColorFilter(filter);
        invalidateSelf();
    }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
