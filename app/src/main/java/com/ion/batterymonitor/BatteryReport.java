package com.ion.batterymonitor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Partial, vendor-dependent snapshot. Quantities remain separate from recorded sessions. */
final class BatteryReport {
    final Map<String, Double> sensors = new LinkedHashMap<>();
    final Map<String, Double> apps = new HashMap<>(), components = new HashMap<>(), wakes = new HashMap<>();
    private final Map<String, String> names = new HashMap<>();
    double totalMah = Double.NaN, batteryMs = Double.NaN, offMs = Double.NaN, offAwakeMs = Double.NaN;
    long since = -1;
    boolean root;
    private int wakeColumn = -1;

    static BatteryReport parse(String raw, boolean requireRoot) throws IOException {
        if (raw == null || raw.length() > ProbeCommand.LIMIT) throw new IOException("Missing data");
        String data = raw.replace("\r", "").trim();
        BatteryReport report = new BatteryReport();
        report.root = data.startsWith("ION_UID=0\n");
        if ((!report.root && (requireRoot || !data.startsWith("ION_UID=2000\n")))
                || !data.endsWith("\n" + ProbeCommand.END)) throw new IOException("Incomplete probe");
        boolean wake = false,statsFailed=false;
        for (String line : data.split("\n")) {
            if (line.length() > 512 || line.isEmpty()) continue;
            if (line.equals("ION_STATS_FAILED")) {statsFailed=true;continue;}
            if (line.equals("ION_WAKE")) { wake = report.root; continue; }
            if (wake) report.wakeup(line);
            else if (line.indexOf(',') >= 0) report.stat(line.split(",", -1));
            else report.sensor(line);
        }
        if(statsFailed){
            report.apps.clear();report.components.clear();report.names.clear();
            report.totalMah=report.batteryMs=report.offMs=report.offAwakeMs=Double.NaN;report.since=-1;
        }
        if (report.apps.isEmpty() && report.components.isEmpty() && report.sensors.isEmpty()
                && report.wakes.isEmpty() && !Double.isFinite(report.totalMah)
                && !Double.isFinite(report.batteryMs)) throw new IOException("No supported data");
        return report;
    }

    private static double number(String value, double min, double max) {
        if (value.length() > 20 || !value.matches("-?[0-9]+(\\.[0-9]+)?")) return Double.NaN;
        double n = Double.parseDouble(value);
        return n >= min && n <= max ? n : Double.NaN;
    }

    private void sensor(String line) {
        int eq = line.indexOf('=');
        if (eq < 0) return;
        String key = line.substring(0, eq), value = line.substring(eq + 1);
        if (!key.matches("(battery|bms|usb)\\.[a-z_]+") || !value.matches("-?[0-9]+")) return;
        double n;
        switch (key.substring(key.indexOf('.') + 1)) {
            case "charge_full": case "charge_full_design":
                n = number(value, 500000, 30000000) / 1000; break;
            case "charge_counter": n = number(value, 1, 100000000) / 1000; break;
            case "cycle_count": n = number(value, 0, 100000); break;
            case "temp": n = number(value, -400, 1200) / 10; break;
            case "voltage_now": case "voltage_max":
                n = number(value, 500000, 60000000) / 1000000; break;
            case "current_now": n = number(value, -30000000, 30000000) / 1000; break;
            case "current_max": case "input_current_limit":
                n = number(value, 1, 30000000) / 1000; break;
            default: return;
        }
        if (Double.isFinite(n)) sensors.put(key, n);
    }

    private void stat(String[] f) {
        if (f.length < 6 || !f[0].matches("[0-9]+") || !f[1].matches("[0-9]{1,10}")) return;
        if ("i".equals(f[2]) && "uid".equals(f[3]) && f[4].matches("[0-9]{1,10}")
                && f[5].matches("[a-zA-Z0-9_.]+")) {
            names.merge(f[4], f[5], (a,b) -> a.equals(b) ? a : "Shared UID " + f[4]);
            return;
        }
        if (!"l".equals(f[2])) return;
        switch (f[3]) {
            case "bt":
                if (!"0".equals(f[1])) break;
                batteryMs = number(f[5], 0, 1e12);
                if (f.length >= 12) {
                    double start = number(f[9], 1, 1e14);
                    if (Double.isFinite(start)) since = (long) start;
                    offMs = number(f[10], 0, batteryMs);
                    offAwakeMs = number(f[11], 0, offMs);
                }
                break;
            case "pws":
                if ("0".equals(f[1])) totalMah = number(f[5], 0, 1e8);
                break;
            case "pwi":
                double mah = number(f[5], 0, 1e8);
                if (!(mah > 0)) break;
                if ("uid".equals(f[4])) apps.put(f[1], mah);
                else if ("0".equals(f[1]) && f[4].matches("[a-zA-Z0-9_ -]+")) components.put(f[4], mah);
                break;
            default: break;
        }
    }

    private void wakeup(String line) {
        String[] columns = line.trim().split("\\s+");
        if ("name".equals(columns[0])) {
            wakeColumn = java.util.Arrays.asList(columns).indexOf("wakeup_count");
        } else if (wakeColumn > 0 && columns.length > wakeColumn && columns[0].matches("[a-zA-Z0-9_.:/-]+")) {
            double count = number(columns[wakeColumn], 1, 1e12);
            if (Double.isFinite(count)) wakes.put(columns[0], count);
        }
    }

    String label(String uid) { return names.getOrDefault(uid, "UID " + uid); }

    static List<String> ranked(Map<String, Double> values) {
        List<String> keys = new ArrayList<>(values.keySet());
        keys.sort((a,b) -> {
            int result = Double.compare(values.get(b), values.get(a));
            return result != 0 ? result : a.compareTo(b);
        });
        return keys.subList(0, Math.min(keys.size(), 12));
    }

    boolean comparable(BatteryReport base) {
        return base != null && since > 0 && since == base.since && batteryMs > base.batteryMs
                && totalMah >= base.totalMah;
    }

    Map<String, Double> componentChanges(BatteryReport base) {
        Map<String,Double> delta=new HashMap<>();
        if(comparable(base))components.forEach((name,mah)->{
            Double old=base.components.get(name);
            if(old!=null&&mah>old)delta.put(name,mah-old);
        });
        return delta;
    }
    double averageCurrentSince(BatteryReport base){
        return comparable(base)?(totalMah-base.totalMah)*3600000/(batteryMs-base.batteryMs):Double.NaN;
    }
    Map<String, Double> changes(BatteryReport base) {
        Map<String, Double> delta = new HashMap<>();
        if (comparable(base)) apps.forEach((uid, mah) -> {
            Double old = base.apps.get(uid);
            if (old != null && mah > old && label(uid).equals(base.label(uid)))
                delta.put(uid, mah - old);
        });
        return delta;
    }
}
