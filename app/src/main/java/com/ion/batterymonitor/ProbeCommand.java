package com.ion.batterymonitor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** The complete elevated interface. No commands, paths or arguments from the UI or IPC. */
final class ProbeCommand {
    static final int LIMIT = 128 * 1024;
    static final String END = "ION_END_1";
    static final String SCRIPT =
            "export PATH=/system/bin:/system/xbin; export LC_ALL=C; "
            + "u=$(id -u); echo ION_UID=$u; case $u in 0) ;; *) exit 1;; esac; "
            + "for d in battery bms usb; do "
            + "for n in charge_full charge_full_design cycle_count current_now voltage_now "
            + "voltage_max current_max input_current_limit temp charge_counter; do "
            + "f=/sys/class/power_supply/$d/$n; if [ -r \"$f\" ]; then "
            + "v=; read -r v 2>/dev/null < \"$f\"; echo \"$d.$n=$v\"; fi; done; done; "
            + "(dumpsys -t 8 batterystats -c --charged 2>/dev/null || echo ION_STATS_FAILED) "
            + "| grep -E '^[0-9]+,[0-9]+,(i,uid|l,(bt|pws|pwi)),|^ION_STATS_FAILED"
            + "if [ \"$u\" = 0 ]; then for f in /sys/kernel/debug/wakeup_sources /d/wakeup_sources; do "
            + "if [ -r \"$f\" ]; then echo ION_WAKE; cat \"$f\" 2>/dev/null; break; fi; done; fi; "
            + "echo; echo " + END;

    private ProbeCommand() {}

    static String read() throws Exception {
        ProcessBuilder builder = new ProcessBuilder("su", "-c", SCRIPT);
        Process process = builder.redirectErrorStream(true).start();
        try (InputStream input = process.getInputStream()) {
            process.getOutputStream().close();
            long start = System.nanoTime();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(25)) {
                int ready = input.available();
                if (ready == 0) {
                    if (!process.isAlive() && input.available() == 0) break;
                    Thread.sleep(25);
                    continue;
                }
                int n = input.read(buffer, 0, Math.min(buffer.length, ready));
                if (n <= 0) break;
                if (output.size() + n > LIMIT) throw new IOException("Snapshot limit exceeded");
                output.write(buffer, 0, n);
            }
            if (process.isAlive() || process.exitValue() != 0) throw new IOException("Probe failed");
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            process.destroyForcibly();
        }
    }
}
; echo; "
            + "if [ \"$u\" = 0 ]; then for f in /sys/kernel/debug/wakeup_sources /d/wakeup_sources; do "
            + "if [ -r \"$f\" ]; then echo ION_WAKE; head -c 24576 \"$f\" 2>/dev/null; break; fi; done; fi; "
            + "echo; echo " + END;

    private ProbeCommand() {}

    static String read() throws Exception {
        ProcessBuilder builder = new ProcessBuilder("su", "-c", SCRIPT);
        Process process = builder.redirectErrorStream(true).start();
        try (InputStream input = process.getInputStream()) {
            process.getOutputStream().close();
            long start = System.nanoTime();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(25)) {
                int ready = input.available();
                if (ready == 0) {
                    if (!process.isAlive() && input.available() == 0) break;
                    Thread.sleep(25);
                    continue;
                }
                int n = input.read(buffer, 0, Math.min(buffer.length, ready));
                if (n <= 0) break;
                if (output.size() + n > LIMIT) throw new IOException("Snapshot limit exceeded");
                output.write(buffer, 0, n);
            }
            if (process.isAlive() || process.exitValue() != 0) throw new IOException("Probe failed");
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            process.destroyForcibly();
        }
    }
}
