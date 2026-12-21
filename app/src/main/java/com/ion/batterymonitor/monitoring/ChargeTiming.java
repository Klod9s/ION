package com.ion.batterymonitor.monitoring;

import java.util.Arrays;

/** Observed whole-percentage boundaries. No interpolated timestamps or new reads. */
public final class ChargeTiming {
    private final long[] times=new long[101];
    private int last=-1;
    private boolean stopped;
    private String encoded;
    ChargeTiming(){Arrays.fill(times,-1);}
    void resume(double percent){
        // A changed level while paused is not a timed crossing. Leave a gap in the series.
        if(!(percent>=0 && percent<=100)){if(last>=0)stopped=true;return;}
        if((int)percent<last)stopped=true;
        else last=(int)percent;
    }
    void add(double percent,long elapsed){
        if(stopped||elapsed<0||!Double.isFinite(percent)||percent<0||percent>100)return;
        int level=(int)percent;
        if(level==last)return;
        if(level<last || (last>=0&&elapsed<=times[last])){stopped=true;return;}
        // The first sample can be anywhere within its level. Use subsequent crossings only.
        if(last>=0)times[level]=elapsed;
        last=level;encoded=null;
    }
    /** Elapsed milliseconds at an observed crossing, or -1 for an unobserved level. */
    public long observedAt(int level){return times[level];}
    public double rate(int start){
        if(start<0||start>=100)return Double.NaN;
        int end=Math.min(100,start+10);
        int first=start;
        while(first<end&&times[first]<0)first++;
        while(end>first&&times[end]<0)end--;
        if(end-first<3)return Double.NaN;
        for(int i=first+1;i<=end;i++){
            if(times[i]<0||times[i]-times[i-1]>BatteryAnalysis.MAX_COUNTER_GAP)return Double.NaN;
        }
        return (end-first)*3600000.0/(times[end]-times[first]);
    }
    String encode(){
        if(encoded!=null)return encoded;
        StringBuilder b=new StringBuilder();
        for(int i=0;i<=100;i++)if(times[i]>=0){
            if(b.length()>0)b.append(';');
            b.append(i).append(':').append(times[i]);
        }
        return encoded=b.toString();
    }
    static ChargeTiming decode(String data,long duration){
        ChargeTiming t=new ChargeTiming();
        if(data==null||data.isEmpty())return t;
        if(data.length()>2400)throw new IllegalArgumentException();
        long previous=-1;
        for(String entry:data.split(";",-1)){
            if(!entry.matches("[0-9]{1,3}:[0-9]{1,16}"))throw new IllegalArgumentException();
            int split=entry.indexOf(':');
            int level=Integer.parseInt(entry.substring(0,split));
            long at=Long.parseLong(entry.substring(split+1));
            if(level>100||level<=t.last||at>duration||at<=previous)throw new IllegalArgumentException();
            t.times[level]=at;t.last=level;previous=at;
        }
        return t;
    }
}
