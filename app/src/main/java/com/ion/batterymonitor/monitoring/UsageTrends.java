package com.ion.batterymonitor.monitoring;

import java.util.Calendar;

/** Finished sessions grouped by local start date. Never split energy across midnight. */
public final class UsageTrends {
    public static final class Period {
        public final long start;
        private double points, peak=Double.NaN;
        private long measured;
        Period(long start){this.start=start;}
        void add(double drop,long ms,double temperature){
            if(Double.isFinite(drop)&&drop>=0&&ms>0){points+=drop;measured+=ms;}
            if(Double.isFinite(temperature)&&(!Double.isFinite(peak)||temperature>peak))peak=temperature;
        }
        public double points(){return measured>0?points:Double.NaN;}
        public double rate(){return measured>0?points*3600000/measured:Double.NaN;}
        public double peak(){return peak;}
    }
    private final Period[] days=new Period[7],weeks=new Period[4];
    private final ChargeWear charging=new ChargeWear();
    public ChargeWear charging(){return charging;}
    private final Calendar clock=Calendar.getInstance();
    private long idleMs;
    private double idleMah;
    private int nights;
    UsageTrends(long now){
        clock.setTimeInMillis(now);
        clock.set(Calendar.HOUR_OF_DAY,0);clock.set(Calendar.MINUTE,0);
        clock.set(Calendar.SECOND,0);clock.set(Calendar.MILLISECOND,0);
        for(int i=0;i<28;i++){
            if(i<7)days[i]=new Period(clock.getTimeInMillis());
            if(i%7==6)weeks[i/7]=new Period(clock.getTimeInMillis());
            clock.add(Calendar.DATE,-1);
        }
    }
    public Period day(int index){return days[index];}
    public Period week(int index){return weeks[index];}
    long since(){return weeks[3].start;}
    public double equivalentCycles(){
        double total=Double.NaN;
        for(Period week:weeks)if(Double.isFinite(week.points()))
            total=Double.isFinite(total)?total+week.points():week.points();
        return total/100;
    }
    public double idleCurrent(){return idleMs>0?idleMah*3600000/idleMs:Double.NaN;}
    public long idleTime(){return idleMs;}
    public int idleSessions(){return nights;}
    void add(long start,long end,double drop,long measured,double peak,long off,long covered,double mah){
        if(start<since()||end<=start)return;
        for(Period p:days)if(start>=p.start){p.add(drop,measured,peak);break;}
        for(Period p:weeks)if(start>=p.start){p.add(drop,measured,peak);break;}
        // Only sessions entirely inside one local 21:00–09:00 window.
        if(off<.9*(end-start)||covered<3*3600000L||covered>off||covered<.5*off||!(mah>0))return;
        clock.setTimeInMillis(start);
        int hour=clock.get(Calendar.HOUR_OF_DAY);
        if(hour>=9&&hour<21)return;
        if(hour>=21)clock.add(Calendar.DATE,1);
        clock.set(Calendar.HOUR_OF_DAY,9);clock.set(Calendar.MINUTE,0);
        clock.set(Calendar.SECOND,0);clock.set(Calendar.MILLISECOND,0);
        if(end>clock.getTimeInMillis())return;
        idleMs+=covered;idleMah+=mah;nights++;
    }
}
