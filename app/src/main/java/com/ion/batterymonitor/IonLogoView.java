package com.ion.batterymonitor;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

/** Signature header. Adapted from Klod9s/ONYX OnyxLogoView for ION's yellow artwork. */
final class IonLogoView extends View {
    private static final float ART_HEIGHT_RATIO = .41f;
    private static volatile Layers cached;

    private static final class Layers {
        final Bitmap metal, glow;

        Layers(Resources resources) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inScaled = false;
            options.inSampleSize = 2;
            Bitmap source = BitmapFactory.decodeResource(resources, R.drawable.ion_signature, options);
            // Leave room for the halo and the BATTERY MANAGER subtitle, trimming black margins.
            int x = Math.round(source.getWidth() * .14f);
            int y = Math.round(source.getHeight() * .05f);
            int w = source.getWidth() - 2 * x, h = source.getHeight() - 2 * y;
            int[] pixels = new int[w * h], neon = new int[w * h];
            source.getPixels(pixels, 0, w, x, y, w, h);
            source.recycle();
            LogoMotion.split(pixels, neon);
            metal = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
            glow = Bitmap.createBitmap(neon, w, h, Bitmap.Config.ARGB_8888);
        }
    }

    private static synchronized Layers artwork(Resources resources) {
        if (cached == null) cached = new Layers(resources);
        return cached;
    }

    private final Rect dst = new Rect();
    private final Paint metal = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint glow = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint band = new Paint();
    private final Matrix matrix = new Matrix();
    private Layers layers;
    private LinearGradient shine;
    private boolean motionEnabled = true;
    private boolean resumed, visible, running;
    private long startedAt, position;

    IonLogoView(Context context) {
        super(context);
        setContentDescription(context.getString(R.string.ion_name));
        band.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        layers = cached;
        if (layers == null) {
            // Decode once off the UI thread, including across activity recreation.
            Resources resources = context.getApplicationContext().getResources();
            Handler main = new Handler(Looper.getMainLooper());
            new Thread(() -> {
                Layers result = artwork(resources);
                main.post(() -> {
                    layers = result;
                    invalidate();
                    updateMotion();
                });
            }, "ION-logo").start();
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // ION's artwork is taller than ONYX's. Match the visual height and header gutters.
        boolean compact = MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED
                && MeasureSpec.getSize(heightSpec) < MinimalStyle.dp(getContext(), 480);
        int w = resolveSize(MinimalStyle.dp(getContext(), compact ? 78 : 156), widthSpec);
        int gutters = 2 * MinimalStyle.dp(getContext(), compact ? 4 : 8);
        int h = resolveSize(Math.round(w * ART_HEIGHT_RATIO) + gutters, heightSpec);
        setMeasuredDimension(w, h);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        int artHeight = Math.min(h, Math.round(w * ART_HEIGHT_RATIO));
        int top = (h - artHeight) / 2;
        dst.set(0, top, w, top + artHeight);
        if (w <= 0 || h <= 0) return;
        shine = new LinearGradient(0, 0, w * LogoMotion.BAND_WIDTH, 0,
                new int[]{0x00fff8aa, 0x78fff8aa, 0xf0fffbd3, 0x78fff8aa, 0x00fff8aa},
                new float[]{0, .35f, .5f, .65f, 1}, Shader.TileMode.CLAMP);
        band.setShader(shine);
    }

    void setMotionEnabled(boolean enabled) {
        if (motionEnabled == enabled) return;
        motionEnabled = enabled;
        updateMotion();
        invalidate();
    }

    void setResumed(boolean value) {
        resumed = value;
        updateMotion();
    }

    @Override public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        visible = isVisible;
        updateMotion();
    }

    @Override protected void onDetachedFromWindow() {
        visible = false;
        updateMotion();
        super.onDetachedFromWindow();
    }

    private void updateMotion() {
        // Like ONYX, use the in-app switch and an unscaled clock, even at 0x animator scale.
        boolean play = motionEnabled && resumed && visible && isAttachedToWindow() && layers != null;
        if (play == running) return;
        running = play;
        if (play) {
            startedAt = SystemClock.uptimeMillis() - position;
            postOnAnimation(tick);
        } else {
            removeCallbacks(tick);
            invalidate();
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            position = (SystemClock.uptimeMillis() - startedAt) % LogoMotion.PERIOD_MS;
            invalidate();
            // Avoid refreshing at the panel's full rate for a small decorative element.
            postDelayed(this, position < LogoMotion.SWEEP_MS ? 32 : 80);
        }
    };

    @Override protected void onDraw(Canvas canvas) {
        if (layers == null || dst.isEmpty()) return;
        boolean sweeping = running && position < LogoMotion.SWEEP_MS;
        int save = sweeping ? canvas.saveLayer(dst.left, dst.top, dst.right, dst.bottom, null) : 0;
        canvas.drawBitmap(layers.metal, null, dst, metal);
        glow.setAlpha(motionEnabled ? LogoMotion.glowAlpha(position) : 142);
        canvas.drawBitmap(layers.glow, null, dst, glow);
        if (sweeping) {
            matrix.setSkew(LogoMotion.SKEW, 0, 0, dst.exactCenterY());
            matrix.postTranslate(LogoMotion.bandLeft(position, dst.width(), dst.height()), 0);
            shine.setLocalMatrix(matrix);
            canvas.drawRect(dst, band);
            canvas.restoreToCount(save);
        }
    }
}
