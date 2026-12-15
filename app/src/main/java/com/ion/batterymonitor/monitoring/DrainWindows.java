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
    private final int capacity;
    private final long targetMs;
    DrainWindows(){this(true);}
    DrainWindows(boolean keepHistory){this(keepHistory?SIZE:0,30000);}
    DrainWindows(int capacity,long targetMs){this.capacity=capacity;this.targetMs=targetMs;keepHistory=capacity>0;session=new String[capacity];start=new long[capacity];duration=new int[capacity];uah=new int[capacity];}

    /** Copy only on an explicit app report, before transferring work off the sampler. */
    DrainWindows snapshot(){
        DrainWindows copy=new DrainWindows(capacity,targetMs);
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
            int last = (next + capacity - 1) % capacity;
            if (from < start[last] + duration[last]) { next = count = 0; boundary(); }
        }
        if (pendingEnd != from || !java.util.Objects.equals(pendingUid,uid)) {
            pendingStart = from;
            pendingUid=uid;
            pendingCharge = 0;
        }
        pendingCharge += drop;
        pendingEnd = to;
        if (to - pendingStart < targetMs) return null;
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
        if(count>0){int last=(next+capacity-1)%capacity;if(w.start<start[last]+duration[last]){next=count=0;}}
        session[next]=w.uid;start[next]=w.start;duration[next]=w.duration;uah[next]=w.uah;
        next = (next + 1) % capacity;
        if (count < capacity) count++;
    }

    /** Traverse once in timestamp order. Intervals crossing an app switch stay unassigned. */
    final class Cursor {
        private int remaining = count;
        private final String selected;
        Cursor(String uid) { selected = uid; }
        /** Only complete retained windows within the same report range form the denominator. */
        long[] eligible(long from,long to){
            long ms=0,charge=0;
            for(int left=count;left>0;left--){
                int i=(next+capacity-left)%capacity;
                if(start[i]>=from&&start[i]+duration[i]<=to&&(selected==null||selected.equals(session[i]))){
                    ms+=duration[i];charge+=uah[i];
                }
            }
            return new long[]{ms,charge};
        }
        void assign(long from, long to, AppUsage.Row row) {
            while (remaining > 0) {
                int i = (next + capacity - remaining) % capacity;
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
