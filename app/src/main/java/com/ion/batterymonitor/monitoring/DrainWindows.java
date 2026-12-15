package com.ion.batterymonitor.monitoring;

/**
 * Worker-only ring of recent, uninterrupted screen-on discharge measurements.
 * No app identifiers, files, extra reads or timers. Match against Usage Access only on request.
 */
final class DrainWindows {
    private static final int SIZE = 2048;
    private final String[] session = new String[SIZE];
    private final long[] start = new long[SIZE];
    private final int[] duration = new int[SIZE], uah = new int[SIZE];
    private int next, count;
    private long pendingStart, pendingEnd, pendingCharge;

    /** Copy only on an explicit app report, before transferring work off the sampler. */
    DrainWindows snapshot(){
        DrainWindows copy=new DrainWindows();
        System.arraycopy(session,0,copy.session,0,SIZE);
        System.arraycopy(start,0,copy.start,0,SIZE);
        System.arraycopy(duration,0,copy.duration,0,SIZE);
        System.arraycopy(uah,0,copy.uah,0,SIZE);
        copy.next=next;copy.count=count;
        return copy;
    }
    void boundary() { pendingStart = pendingEnd = pendingCharge = 0; }

    void add(String uid, long from, long to, long elapsed, long drop) {
        long dt = to - from;
        if (from <= 0 || elapsed <= 0 || elapsed > 35000 || dt <= 0
                || Math.abs(dt - elapsed) > 1000 || drop < 0 || drop > 30000.0 * elapsed / 3600 + 5000) {
            boundary();
            return;
        }
        if (count > 0) {
            int last = (next + SIZE - 1) % SIZE;
            if (from < start[last] + duration[last]) { next = count = 0; boundary(); }
        }
        if (pendingEnd != from) {
            pendingStart = from;
            pendingCharge = 0;
        }
        pendingCharge += drop;
        pendingEnd = to;
        if (to - pendingStart < 30000) return;
        session[next] = uid;
        start[next] = pendingStart;
        duration[next] = (int)(to - pendingStart);
        uah[next] = (int)pendingCharge;
        next = (next + 1) % SIZE;
        if (count < SIZE) count++;
        boundary();
    }

    /** Traverse once in timestamp order. Intervals crossing an app switch stay unassigned. */
    final class Cursor {
        private int remaining = count;
        private final String selected;
        Cursor(String uid) { selected = uid; }
        void assign(long from, long to, AppUsage.Row row) {
            while (remaining > 0) {
                int i = (next + SIZE - remaining) % SIZE;
                if (start[i] + duration[i] > to) return;
                if (start[i] >= from && (selected == null || selected.equals(session[i]))) {
                    row.coveredMs += duration[i];
                    row.drainUah += uah[i];
                }
                remaining--;
            }
        }
    }
}
