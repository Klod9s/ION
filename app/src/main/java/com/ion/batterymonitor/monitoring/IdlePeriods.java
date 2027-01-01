package com.ion.batterymonitor.monitoring;

/** Elapsed-time offsets within one discharge. Never schedules a sample. */
final class IdlePeriods {
    static final long MIN_MS=3*3600000L;
    private static final long BREAK_MS=120000L;
    private static final int LIMIT=224; // At most eight three-hour blocks per day for 28 days.
    private final java.util.ArrayDeque<String> closed=new java.util.ArrayDeque<>();
    private long start,end,ms,uah;
    private String cached;

    void add(long from,long to,long drop){
        if(from<0 || to<=from || drop<0){close();return;}
        if(ms>0 && (from<end || from-end>BREAK_MS))close();
        if(ms==0)start=from;
        ms+=to-from;
        end=to;
        uah+=drop;
        cached=null;
    }
    void close(){
        if(ms==0)return;
        if(qualifies(end-start,ms,uah)){
            closed.addLast(entry());
            if(closed.size()>=LIMIT)closed.removeFirst();
        }
        ms=uah=0;
        cached=null;
    }
    private static boolean qualifies(long span,long measured,long charge){
        return measured>=MIN_MS && measured<=span && measured>=0.9*span
                && charge>0 && charge<=100_000_000L && charge<=30000.0*measured/3600+5000;
    }
    private String entry(){return start+","+end+","+ms+","+uah;}
    // Empty means measured by this version but no qualifying block. Null is legacy data.
    String encode(){
        if(cached!=null)return cached;
        String result=String.join(";",closed);
        if(qualifies(end-start,ms,uah))result+=(result.isEmpty()?"":";")+entry();
        return cached=result;
    }
    static void read(String data,long duration,long off,long wall,UsageTrends trends){
        if(data.isEmpty())return;
        if(data.length()>LIMIT*80)throw new IllegalArgumentException();
        String[] entries=data.split(";",-1);
        if(entries.length>LIMIT)throw new IllegalArgumentException();
        long last=0,total=0;
        for(String entry:entries){
            String[] f=entry.split(",",-1);
            if(f.length!=4)throw new IllegalArgumentException();
            long start=Long.parseLong(f[0]),end=Long.parseLong(f[1]);
            long ms=Long.parseLong(f[2]),uah=Long.parseLong(f[3]);
            if(start<last || end<=start || end>duration || !qualifies(end-start,ms,uah)
                    || ms>off-total)throw new IllegalArgumentException();
            total+=ms;
            last=end;
            if(trends!=null && wall+start>=trends.since())trends.idle(ms,uah/1000.0);
        }
    }
}
