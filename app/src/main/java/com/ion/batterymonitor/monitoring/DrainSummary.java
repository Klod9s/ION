package com.ion.batterymonitor.monitoring;

import java.util.Locale;

/** Aggregates only recorded discharge. Missing data never counts as measured zero. */
final class DrainSummary {
    private int count;
    private long duration, levelMs, on, off, onCovered, offCovered, awake, sleep;
    private double drop, onMah, offMah;

    void add(long ms, double start, double end, long onMs, long offMs, long onCounterMs,
             long offCounterMs, double onCharge, double offCharge, long awakeMs, long sleepMs) {
        if (ms <= 0) return;
        count++;
        duration += ms;
        if (Double.isFinite(start) && Double.isFinite(end) && start >= end && end >= 0 && start <= 100) {
            drop += start - end;
            levelMs += ms;
        }
        if (onMs >= 0 && offMs >= 0 && onMs + offMs <= ms) {
            on += onMs;
            off += offMs;
            if (onCounterMs > 0 && onCounterMs <= onMs && Double.isFinite(onCharge) && onCharge >= 0) {
                onCovered += onCounterMs;
                onMah += onCharge;
            }
            if (offCounterMs > 0 && offCounterMs <= offMs && Double.isFinite(offCharge) && offCharge >= 0) {
                offCovered += offCounterMs;
                offMah += offCharge;
            }
        }
        if (awakeMs >= 0 && sleepMs >= 0 && awakeMs + sleepMs <= ms) {
            awake += awakeMs;
            sleep += sleepMs;
        }
    }

    double levelRate() { return levelMs > 0 ? drop * 3600000 / levelMs : Double.NaN; }
    double screenRate(boolean interactive) {
        long covered = interactive ? onCovered : offCovered;
        return covered > 0 ? (interactive ? onMah : offMah) * 3600000 / covered : Double.NaN;
    }
    private static String time(long ms) {
        return String.format(Locale.getDefault(), "%d h %02d min",ms/3600000,ms/60000%60);
    }
    private String screen(boolean interactive) {
        if (on + off == 0) return "—";
        long covered = interactive ? onCovered : offCovered;
        return time(interactive ? on : off) + (covered > 0
                ? String.format(Locale.getDefault(), " · %.1f mA over %s",screenRate(interactive),time(covered))
                : " · rate unavailable");
    }
    String describe() {
        if (count == 0) return "No finished discharge sessions fully inside this period.";
        StringBuilder out = new StringBuilder(count + " discharge sessions · " + time(duration));
        if (levelMs > 0) out.append(String.format(Locale.getDefault(),
                "\n%.1f points used · %.2f%%/h over %s", drop,levelRate(),time(levelMs)));
        out.append("\nScreen on   ").append(screen(true)).append("\nScreen off   ").append(screen(false));
        if (awake + sleep > 0) out.append(String.format(Locale.getDefault(),
                "\nDeep sleep   %s · %.0f%% of tracked time",time(sleep),100.0*sleep/(awake+sleep)));
        return out.toString();
    }
}
