package com.ion.batterymonitor.monitoring;

/**
 * Worker-only ring of recent, uninterrupted screen-on discharge measurements.
 * No app identifiers, files, extra reads or timers. Match against Usage Access only on request.
 */
final class DrainWindows {
    private static final int SIZE = 2048;
    private final String[] session;
    private final long[] start;
    private final int[] duration,uah;
    private long lastEmittedEnd;
    private int next, count;
    private long pendingStart, pendingEnd, pendingCharge;
    private String pendingUid;
    private final boolean keepHistory;
    DrainWindows(){this(true);}
    DrainWindows(boolean keepHistory){this.keepHistory=keepHistory;int size=keepHistory?SIZE:0;session=new String[size];start=new long[size];duration=new int[size];uah=new int[size];}

    /** Copy only on an explicit app report, before transferring work off the sampler. */
    DrainWindows snapshot(){
        DrainWindows copy=new DrainWindows();
        System.arraycopy(session,0,copy.session,0,session.length);
        System.arraycopy(start,0,copy.start,0,start.length);
        System.arraycopy(duration,0,copy.duration,0,duration.length);
        System.arraycopy(uah,0,copy.uah,0,uah.length);
        copy.next=next;copy.count=count;
        return copy;
    }
    void boundary() { pendingStart = pendingEnd = pendingCharge = 0; pendingUid=null; }

    static final class Window {
        final String uid;final long start;final int duration,uah;
        Window(String uid,long start,int duration,int uah){this.uid=uid;this.start=start;this.duration=duration;this.uah=uah;}
    }
    Window add(String uid, long from, long to, long elapsed, long drop) {
        long dt = to - from;
        if ((!keepHistory&&from<lastEmittedEnd) || from <= 0 || elapsed <= 0 || elapsed > 35000 || dt <= 0
                || Math.abs(dt - elapsed) > 1000 || drop < 0 || drop > 30000.0 * elapsed / 3600 + 5000) {
            boundary();
            return null;
        }
        if (count > 0) {
            int last = (next + SIZE - 1) % SIZE;
            if (from < start[last] + duration[last]) { next = count = 0; boundary(); }
        }
        if (pendingEnd != from || !java.util.Objects.equals(pendingUid,uid)) {
            pendingStart = from;
            pendingUid=uid;
            pendingCharge = 0;
        }
        pendingCharge += drop;
        pendingEnd = to;
        if (to - pendingStart < 30000) return null;
        return flush();
    }
    Window flush(){
        if(pendingUid==null||pendingEnd<=pendingStart)return null;
        Window completed=new Window(pendingUid,pendingStart,(int)(pendingEnd-pendingStart),(int)pendingCharge);
        if(keepHistory)restore(completed);
        lastEmittedEnd=pendingEnd;
        boundary();return completed;
    }
    void restore(Window w){
        if(!keepHistory||w.uid==null||w.start<=0||w.duration<=0||w.duration>66000||w.uah<0)return;
        if(count>0){int last=(next+SIZE-1)%SIZE;if(w.start<start[last]+duration[last]){next=count=0;}}
        session[next]=w.uid;start[next]=w.start;duration[next]=w.duration;uah[next]=w.uah;
        next = (next + 1) % SIZE;
        if (count < SIZE) count++;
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
