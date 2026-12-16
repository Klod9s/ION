package com.ion.batterymonitor;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Adapted from Klod9s/ONYX GlassStyle. Shaders are built only when bounds change. */
final class SignatureSurface extends Drawable {
    private static final Shader.TileMode CLAMP = Shader.TileMode.CLAMP;
    private static final int LEMON = MinimalStyle.YELLOW.accent & 0x00ffffff;
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final RectF area = new RectF(), rim = new RectF();
    private final float radius, stroke;
    private final boolean featured, opaque;

    static SignatureSurface page() {
        return new SignatureSurface(0, 0, false, true);
    }

    SignatureSurface(float radius, float stroke, boolean featured, boolean opaque) {
        this.radius = radius;
        this.stroke = stroke;
        this.featured = featured;
        this.opaque = opaque;
        if (stroke > 0) {
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(stroke);
        }
    }

    @Override protected void onBoundsChange(Rect b) {
        area.set(b);
        if (b.isEmpty()) return;
        float w = b.width(), h = b.height();
        if (stroke == 0) {
            body.setShader(new LinearGradient(0, b.top, 0, b.bottom, 0xff14171e, 0xff080a10, CLAMP));
            light.setShader(new RadialGradient(b.left + w * .95f, b.top + h * .12f,
                    w * .85f, 0x23000000 | LEMON, LEMON, CLAMP));
            edge.setShader(new RadialGradient(b.left + w * .05f, b.top + h * .62f,
                    w * .9f, 0x18ffaf45, 0x00ffaf45, CLAMP));
            return;
        }
        rim.set(area);
        rim.inset(stroke / 2, stroke / 2);
        int alpha = opaque ? 0xff000000 : 0xeb000000;
        body.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                alpha | 0x25272c, alpha | 0x15171c, CLAMP));
        light.setShader(new RadialGradient(b.left + w * .88f, b.bottom,
                Math.max(w, h) * .8f, (featured ? 0x28000000 : 0x16000000) | LEMON, LEMON, CLAMP));
        edge.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{featured ? 0xb8ffed62 : 0x63d5ce93, 0x428e96a3,
                        (featured ? 0xaa000000 : 0x50000000) | LEMON},
                new float[]{0f, .55f, 1f}, CLAMP));
    }

    @Override public void draw(Canvas canvas) {
        if (area.isEmpty()) return;
        if (stroke == 0) {
            canvas.drawRect(area, body);
            canvas.drawRect(area, light);
            canvas.drawRect(area, edge);
        } else {
            canvas.drawRoundRect(area, radius, radius, body);
            canvas.drawRoundRect(area, radius, radius, light);
            float r = Math.max(0, radius - stroke / 2);
            canvas.drawRoundRect(rim, r, r, edge);
        }
    }

    @Override public void setAlpha(int alpha) {
        body.setAlpha(alpha);
        light.setAlpha(alpha);
        edge.setAlpha(alpha);
        invalidateSelf();
    }

    @Override public int getAlpha() { return body.getAlpha(); }

    @Override public void setColorFilter(ColorFilter filter) {
        body.setColorFilter(filter);
        light.setColorFilter(filter);
        edge.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() {
        return stroke == 0 && getAlpha() == 255 && body.getColorFilter() == null
                ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT;
    }
}
