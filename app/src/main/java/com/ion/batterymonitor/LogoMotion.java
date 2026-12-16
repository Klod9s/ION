package com.ion.batterymonitor;

/** Geometry and timing shared by the Signature logo's metal, neon and reflection. */
final class LogoMotion {
    static final int PERIOD_MS = 5200;
    static final int SWEEP_MS = PERIOD_MS / 2;
    static final float BAND_WIDTH = .40f, SKEW = -.35f;

    private LogoMotion() {}

    static int glowAlpha(long positionMs) {
        double angle = (positionMs % PERIOD_MS) * (2 * Math.PI / PERIOD_MS);
        return (int) Math.round(255 * (.01 + .495 * (1 - Math.cos(angle))));
    }

    static float bandLeft(long positionMs, float width, float height) {
        // Clear both corners of the slanted band at the start and finish.
        float overhang = -SKEW * height * .5f;
        float band = BAND_WIDTH * width;
        return -band - overhang + (width + band + 2 * overhang) * positionMs / SWEEP_MS;
    }

    // The supplied artwork is a single black-backed image. Keep silver reflections
    // steady and move just the warm part of the edge lights into the breathing layer.
    static void split(int[] pixels, int[] glow) {
        for (int i = 0; i < pixels.length; i++) {
            int rgb = pixels[i];
            int r = (rgb >>> 16) & 255, g = (rgb >>> 8) & 255, b = rgb & 255;
            int peak = Math.max(r, Math.max(g, b));
            int opacity = Math.max(0, Math.min(255, (peak - 9) * 3));
            int gold = Math.max(0, Math.min(r, g + 24) - b - 6);
            int dim = gold / 2;
            pixels[i] = (opacity << 24) | ((r - dim) << 16)
                    | (Math.max(0, g - dim * 4 / 5) << 8) | b;
            int strength = Math.min(255, gold * 3 / 2);
            glow[i] = (strength << 24) | 0xff0000
                    | (Math.max(224, Math.min(255, g + 26)) << 8) | Math.min(255, b + 14);
        }
    }
}
