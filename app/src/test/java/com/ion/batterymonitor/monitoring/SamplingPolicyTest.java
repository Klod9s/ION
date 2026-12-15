package com.ion.batterymonitor.monitoring;
import org.junit.Test;
import static org.junit.Assert.*;
public class SamplingPolicyTest {
    @Test public void visibleUsesOneSecond(){assertEquals(1000,SamplingPolicy.delay(true,false,true,false));}
    @Test public void recordingUsesAdaptiveRate(){assertEquals(30000,SamplingPolicy.delay(false,true,true,false));assertEquals(5000,SamplingPolicy.delay(false,true,true,true));}
    @Test public void noPollingWhileScreenOffOrInactive(){assertEquals(-1,SamplingPolicy.delay(true,true,false,true));assertEquals(-1,SamplingPolicy.delay(false,false,true,false));}
    @Test public void hidingLiveReadingsLeavesOnlyRecordingWork(){
        for(boolean charging:new boolean[]{false,true}){
            for(boolean recording:new boolean[]{false,true}){
                assertEquals(1000,SamplingPolicy.delay(true,recording,true,charging));
                long background=recording?(charging?5000:30000):-1;
                assertEquals(background,SamplingPolicy.delay(false,recording,true,charging));
                assertEquals(-1,SamplingPolicy.delay(false,recording,false,charging));
                assertEquals(-1,SamplingPolicy.delay(true,recording,false,charging));
            }
        }
    }
    @Test public void invalidGapsAndCalibrationChangesExcluded(){assertFalse(SamplingPolicy.canIntegrate(300000,1000,true));assertFalse(SamplingPolicy.canIntegrate(1000,-1,true));assertFalse(SamplingPolicy.canIntegrate(1000,1000,false));assertFalse(SamplingPolicy.canIntegrate(0,1000,true));assertTrue(SamplingPolicy.canIntegrate(1010,1000,true));}
}
