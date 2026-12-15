package com.ion.batterymonitor.monitoring;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public final class SessionSummary {
    public final long id,start,duration,covered,endWall,levelMs;
    public final String mode,state,uid;
    public final double mah,wh;
    SessionSummary(long id,String mode,String state,long start,long duration,long covered,double mah,double wh,String uid){
        this(id,mode,state,start,duration,covered,mah,wh,uid,start+duration,duration);
    }
    SessionSummary(long id,String mode,String state,long start,long duration,long covered,double mah,double wh,String uid,long endWall,long levelMs){
        this.endWall=endWall;this.levelMs=levelMs;
        this.id=id;this.uid=uid;this.mode=mode;this.state=state;this.start=start;this.duration=duration;this.covered=covered;this.mah=mah;this.wh=wh;
    }
    public String label(){return mode+" · "+state+" · "+DateFormat.getDateTimeInstance().format(new Date(start));}
    public String metrics(){
        String result=String.format(Locale.getDefault(),"Duration: %.1f min\nCoverage: %.0f%%",duration/60000.0,duration>0?100.0*covered/duration:0);
        if(covered<=0)return result+"\nSampled average unavailable";
        return result+String.format(Locale.getDefault(),"\nSampled: %.2f mAh / %.3f Wh\nAverage: %.1f mA / %.2f W",mah,wh,mah*3600000.0/covered,wh*3600000.0/covered);
    }
}
