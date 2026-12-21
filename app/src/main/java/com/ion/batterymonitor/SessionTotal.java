package com.ion.batterymonitor;

import com.ion.batterymonitor.monitoring.SessionEntry;

/** Net battery change between observations, independent of screen and power sample coverage. */
final class SessionTotal {
    final String label;
    final double points,mah;

    SessionTotal(SessionEntry e){
        this("Charging".equals(e.summary.mode),e.summary.plug==null?e.endLevel-e.startLevel:e.summary.plug.gain,e.totalChange(),
                e.summary.plug==null && e.summary.levelMs<e.summary.duration);
    }

    SessionTotal(boolean charging,double delta,double counter,boolean partial){
        boolean gained=Double.isFinite(delta) && delta!=0 ? delta>0
                : Double.isFinite(counter) && counter!=0 ? counter>0 : charging;
        label=(gained?"Total gained":"Total used")+(partial?" (partial)":"");
        points=Math.abs(delta);
        // An opposite counter movement is not a measurement of the displayed direction.
        mah=(gained?counter>=0:counter<=0)?Math.abs(counter):Double.NaN;
    }

    boolean needsCapacity(){
        return !Double.isFinite(mah) && points>0;
    }

    String value(double capacity){
        String percent=DrainDisplay.percent(points);
        if(Double.isFinite(mah))
            return (Double.isFinite(points)?percent+"\n":"")+DrainDisplay.charge(mah);
        if(needsCapacity() && capacity>=500 && capacity<=30000)
            return percent+"\nEst. "+DrainDisplay.charge(points*capacity/100);
        return percent;
    }
}
