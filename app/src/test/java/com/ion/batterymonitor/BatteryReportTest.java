package com.ion.batterymonitor;

import java.io.IOException;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public final class BatteryReportTest {
    private static final String SHELL = "ION_UID=2000\n";
    private static final String ROOT = "ION_UID=0\n";
    private static final String STATS = "9,0,i,uid,10123,example.app\n"
            + "9,0,i,uid,1000,android\n9,0,i,uid,1000,com.example.shared\n"
            + "9,0,l,bt,2,90000,60000,120000,90000,1700000000000,60000,30000\n"
            + "9,0,l,pws,7550,122.3,100,150\n"
            + "9,10123,l,pwi,uid,18.75,0,0,0\n9,1000,l,pwi,uid,7.5,1,0,0\n"
            + "9,0,l,pwi,screen,81.45,0,0,0\n";
    private static BatteryReport parse(String body) throws IOException {
        return BatteryReport.parse(SHELL+body+ProbeCommand.END+"\n",false);
    }

    @Test public void appEstimatesAndComponentsAreIndependent() throws Exception {
        BatteryReport report = parse(STATS);
        assertEquals(122.3,report.totalMah,0);
        assertEquals(90000,report.batteryMs,0);
        assertEquals(60000,report.offMs,0);
        assertEquals(30000,report.offAwakeMs,0);
        assertEquals(1700000000000L,report.since);
        assertEquals("example.app",report.label("10123"));
        assertEquals("Shared UID 1000",report.label("1000"));
        assertEquals("UID 9999",report.label("9999"));
        assertEquals("10123",BatteryReport.ranked(report.apps).get(0));
        assertEquals(81.45,report.components.get("screen"),0);
        assertEquals(2,report.apps.size());
        assertEquals(1,report.components.size());
    }

    @Test public void comparesOnlyStablePositiveMatches() throws Exception {
        BatteryReport before = parse(STATS);
        BatteryReport next = parse(STATS.replace("90000,60000","180000,60000")
                .replace("122.3","128.0").replace("18.75","21.0").replace("7.5,1","6.0,1")
                +"9,10222,l,pwi,uid,4.4\n");
        assertTrue(next.comparable(before));
        Map<String,Double> changes=next.changes(before);
        assertEquals(1,changes.size());
        assertEquals(2.25,changes.get("10123"),0);
        assertTrue(before.changes(next).isEmpty());
        next.totalMah=100;
        assertFalse(next.comparable(before));
        next.totalMah=128;
        next.since++;
        assertFalse(next.comparable(before));
        assertTrue(next.changes(before).isEmpty());
        assertFalse(before.comparable(before));
    }

    @Test public void baselineComponentAndRateUseMatchingWindow() throws Exception {
        BatteryReport before=parse(STATS);
        BatteryReport next=parse(STATS.replace("90000,60000","180000,60000")
                .replace("122.3","128.0").replace("81.45","84.45"));
        assertTrue(next.comparable(before));
        assertEquals(3,next.componentChanges(before).get("screen"),.001);
        assertEquals(228,next.averageCurrentSince(before),.001);
        next.since++;
        assertTrue(next.componentChanges(before).isEmpty());
        assertTrue(Double.isNaN(next.averageCurrentSince(before)));
    }
    @Test public void unexpectedIdsTruncatedAndEmptyResponsesFailClosed() {
        for(String value:new String[]{"", "denied", "ION_UID=10123\n"+STATS+ProbeCommand.END,
                SHELL+STATS, SHELL+ProbeCommand.END, SHELL+"not supported\n"+ProbeCommand.END}) {
            assertThrows(IOException.class,()->BatteryReport.parse(value,false));
        }
        assertThrows(IOException.class,()->BatteryReport.parse(null,false));
        assertThrows(IOException.class,()->BatteryReport.parse(SHELL+STATS+ProbeCommand.END,true));
        assertThrows(IOException.class,()->parse(new String(new char[ProbeCommand.LIMIT])+STATS));
    }

    @Test public void parsesDriverUnitsAndRejectsInvalidSensors() throws Exception {
        BatteryReport report = parse("battery.temp=337\r\nbms.charge_full=7210000\r\n"
                +"battery.charge_full_design=7550000\nbattery.cycle_count=0\nusb.current_max=3000000\n"
                +"battery.current_now=-800000\nusb.voltage_now=9010000\nusb.voltage_max=0\n"
                +"bms.temp=-9999\nbms.charge_full_design=7550\nusb.test=12\nbattery.charge_counter=NaN\n");
        assertEquals(7,report.sensors.size());
        assertEquals(33.7,report.sensors.get("battery.temp"),0);
        assertEquals(7210,report.sensors.get("bms.charge_full"),0);
        assertEquals(0,report.sensors.get("battery.cycle_count"),0);
        assertEquals(3000,report.sensors.get("usb.current_max"),0);
        assertEquals(-800,report.sensors.get("battery.current_now"),0);
        assertEquals(9.01,report.sensors.get("usb.voltage_now"),0);
        assertTrue(Double.isNaN(report.totalMah));
    }

    @Test public void wakeCountsFollowNamedColumnAndRequireRoot() throws Exception {
        String body="battery.temp=330\nION_WAKE\nname  active_count  event_count wakeup_count\n"
                +"alarm\t15\t19\t4\nradio 90 70 15\nbad -1 5 -3\n";
        BatteryReport root=BatteryReport.parse(ROOT+body+ProbeCommand.END,true);
        assertEquals(2,root.wakes.size());
        assertEquals(4,root.wakes.get("alarm"),0);
        assertEquals("radio",BatteryReport.ranked(root.wakes).get(0));
        assertTrue(parse(body).wakes.isEmpty());
    }

    @Test public void malformedAndOtherWindowsDoNotPoisonRanking() throws Exception {
        BatteryReport report = parse(STATS+"9,0,u,pws,7550,5\n9,12,l,pwi,uid,NaN\n"
                +"9,13,l,pwi,uid,Infinity\n9,14,l,pwi,uid,-7\n9,15,u,pwi,uid,666\n");
        assertEquals(2,report.apps.size());
        assertEquals(122.3,report.totalMah,0);
    }

    @Test public void failedBatteryStatsNeverExposePartialTotals() throws Exception {
        BatteryReport report=parse(STATS+"ION_STATS_FAILED\nbattery.cycle_count=42\n");
        assertTrue(report.apps.isEmpty());assertTrue(report.components.isEmpty());
        assertTrue(Double.isNaN(report.totalMah));assertEquals(-1,report.since);
        assertEquals(42,report.sensors.get("battery.cycle_count"),0);
        assertThrows(IOException.class,()->parse(STATS+"ION_STATS_FAILED\n"));
    }
    @Test public void healthProbeReadsOnlyCapacityAndCycleNodes(){
        String script=ProbeCommand.HARDWARE_SCRIPT;
        assertTrue(script.contains("for d in battery bms;"));
        assertTrue(script.contains("for n in charge_full charge_full_design cycle_count;"));
        assertTrue(script.contains("case $u in 0)"));
        assertFalse(script.contains("dumpsys"));
        assertFalse(script.contains("wakeup_sources"));
        assertFalse(script.contains("current_now"));
        assertTrue(script.endsWith("echo "+ProbeCommand.END));
    }
    @Test public void requestIsFixedAndUsesCurrentStatsWithoutClearingHistory() {
        String script=ProbeCommand.SCRIPT;
        assertTrue(script.contains("batterystats -c --charged"));
        assertTrue(script.contains("case $u in 0)"));
        assertFalse(script.contains("0|2000"));
        assertFalse(script.contains("--checkin"));
        assertFalse(script.contains("--reset"));
        assertFalse(script.contains("settings put"));
        assertFalse(script.contains("> /sys"));
        assertTrue(script.endsWith("echo "+ProbeCommand.END));
    }
}
