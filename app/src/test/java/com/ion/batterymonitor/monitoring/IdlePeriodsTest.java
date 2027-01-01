package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;

public class IdlePeriodsTest {
    private static final long H=3600000;
    private static BatterySnapshot sample(long t,long q){
        return new BatterySnapshot(t,0,q,70,-10,4,30,"Discharging","test","test",0);
    }
    @Test public void daytimeRestWithinMixedSessionUsesPromptWakeWithoutChangingStrictCharge(){
        BatterySnapshot a=sample(0,4000000),b=sample(30000,3999000),c=sample(30000+5*H+80,3949000);
        BatteryAnalysis stats=new BatteryAnalysis(a,0,true);
        stats.add(a,b,30000,false,30000L);
        stats.add(b,c,31000,true,c.elapsedMs-80);
        UsageTrends t=new UsageTrends(System.currentTimeMillis());
        IdlePeriods.read(stats.idle.encode(),c.elapsedMs,stats.offMs,t.day(2).start+10*H,t);
        assertEquals(5*H,t.idleTime());
        assertEquals(10,t.idleCurrent(),0);
        assertEquals(0,stats.offCounterMs);
        assertEquals(-1,SamplingPolicy.delay(false,true,false,false));
    }
    @Test public void repeatedBriefWakesExcludeInteractiveTimeAndLongBreaksSeparatePeriods(){
        IdlePeriods idle=new IdlePeriods();
        idle.add(0,2*H,20000);
        idle.add(2*H+60000,4*H+60000,20000);
        idle.add(5*H,8*H,60000);
        UsageTrends t=new UsageTrends(System.currentTimeMillis());
        IdlePeriods.read(idle.encode(),8*H,7*H,t.day(3).start,t);
        assertEquals(2,t.idleSessions());
        assertEquals(100.0/7,t.idleCurrent(),1e-8);
        assertEquals(7*H,t.idleTime());
    }
    @Test public void shortUnreliableOrFragmentedPeriodsStayUnavailable(){
        IdlePeriods idle=new IdlePeriods();
        idle.add(0,2*H,10000);
        idle.add(2*H+120001,4*H,10000);
        assertEquals("",idle.encode());
        idle.close();
        for(int i=0;i<180;i++)idle.add(5*H+i*120000L,5*H+i*120000L+60000,100);
        assertEquals("",idle.encode());
        for(long q:new long[]{0,4000000,4001000,3900000}){
            BatterySnapshot a=sample(0,4000000),b=sample(4*H,q);
            BatteryAnalysis stats=new BatteryAnalysis(a,0,false);
            stats.add(a,b,2000,true,4*H-1000);
            assertEquals("",stats.idle.encode());
        }
    }
    @Test public void invalidCounterOrAmbiguousTransitionsCannotJoinShortStretches(){
        for(long q:new long[]{0,4000000,4001000}){
            BatterySnapshot a=sample(0,4000000),b=sample(4*H,q);
            BatteryAnalysis stats=new BatteryAnalysis(a,0,false);
            stats.add(a,b,1000,false,-1L);
            assertEquals("",stats.idle.encode());
        }
        BatterySnapshot a=sample(0,4000000),b=sample(4*H,3960000);
        BatteryAnalysis stats=new BatteryAnalysis(a,0,false);
        stats.add(a,b,1000,true,-2L);
        assertEquals("",stats.idle.encode());
        assertNull(new BatteryAnalysis(a,0,false,"Charging").idle);
    }
    @Test public void restStartsInsideRollingWindowEvenWhenSessionIsOlder(){
        UsageTrends t=new UsageTrends(System.currentTimeMillis());
        IdlePeriods idle=new IdlePeriods();
        idle.add(0,4*H,40000);
        idle.add(30*H,34*H,80000);
        IdlePeriods.read(idle.encode(),34*H,8*H,t.since()-24*H,t);
        assertEquals(1,t.idleSessions());assertEquals(20,t.idleCurrent(),0);
    }
    @Test public void rejectOverlapsAndImpossibleImportedCoverage(){
        String data="0,10800000,10800000,30000";
        assertThrows(IllegalArgumentException.class,()->IdlePeriods.read(data+";"+data,7*H,7*H,0,null));
        assertThrows(IllegalArgumentException.class,()->IdlePeriods.read(data,3*H,2*H,0,null));
        assertThrows(IllegalArgumentException.class,()->IdlePeriods.read(data,2*H,3*H,0,null));
    }
}
