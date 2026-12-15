package com.ion.batterymonitor.telemetry;

/** Same deterministic checks run by JUnit and standalone javac. */
public final class CoreChecks {
    private static int passed;
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); passed++; }
    private static boolean close(double a,double b) { return Math.abs(a-b)<1e-8; }
    public static int run() {
        passed=0;
        CurrentCalibration c=new CurrentCalibration();
        check(close(c.observe(-180000, 5000000,-1,0),-180),"normal µA");
        check(c.learned()==CurrentCalibration.Unit.AUTO,"one sample not confirmed");
        c.observe(-180000,4999950,-1,1000); c.observe(-180000,4999900,-1,2000);
        check(c.learned()==CurrentCalibration.Unit.MICROAMP,"high repeated evidence");
        check(Double.isNaN(c.observe(Integer.MIN_VALUE,0,0,3000)),"unsupported sentinel");
        check(Double.isNaN(c.observe(Long.MIN_VALUE,0,0,4000)),"missing sentinel");
        c=new CurrentCalibration();
        for(int i=0;i<=120;i++) c.observe(-360,5000000-i*100L,-1,i*1000L);
        check(c.learned()==CurrentCalibration.Unit.MILLIAMP,"two counter windows");
        check(close(c.observe(-360,4987900,-1,121000),-360),"mA conversion");
        c=new CurrentCalibration();
        for(int i=0;i<=130;i++) c.observe(-360,5000000,-1,i*1000L);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"frozen counter cannot confirm");
        c=new CurrentCalibration();
        for(int i=0;i<=120;i++) c.observe(-360,5000000+i*100L,-1,i*1000L);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"opposite counter movement cannot confirm");
        c=new CurrentCalibration();
        for(int i=0;i<4;i++) c.observe(200000,0,-1,i*1000L);
        check(c.inverted(),"repeated unplugged sign learning");
        check(close(c.observe(-300000,0,1,5000),300),"inversion preserved while charging");
        c=new CurrentCalibration();
        for(int i=0;i<5;i++) c.observe(200000,0,1,i*1000L);
        check(!c.inverted(),"charging cannot learn sign");
        c.restore(CurrentCalibration.Unit.MILLIAMP,CurrentCalibration.Unit.AUTO,false);
        check(Double.isNaN(c.observe(200000,0,-1,0)),"invalid forced mA");
        check(close(c.observe(-250,0,-1,1000),-250),"manual mA");
        check(Double.isNaN(c.observe(-250,0,-1,1000)),"duplicate timestamp rejected");
        c=new CurrentCalibration();
        c.observe(-300000,0,-1,0);c.observe(-300000,0,-1,1000);c.observe(-300000,0,-1,37000);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"gap resets evidence");
        check(close(c.observe(0,0,0,38000),0),"zero valid");
        c=new CurrentCalibration();
        c.observe(-300000,0,-1,0);c.observe(-300000,0,-1,100);c.observe(-300000,0,-1,200);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"rapid samples cannot confirm");
        c.observe(-300000,0,-1,1000);c.observe(-300000,0,1,2000);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"direction transition resets evidence");
        c.restore(CurrentCalibration.Unit.AUTO,CurrentCalibration.Unit.MILLIAMP,true);
        check(close(c.observe(360,0,-1,0),-360),"persisted calibration restored");
        c.restore(CurrentCalibration.Unit.AUTO,CurrentCalibration.Unit.AUTO,false);
        check(c.learned()==CurrentCalibration.Unit.AUTO && !c.inverted(),"reset clears automatic calibration");
        c.restore(CurrentCalibration.Unit.MICROAMP,CurrentCalibration.Unit.MILLIAMP,false);
        check(close(c.observe(-360000,0,-1,0),-360),"manual overrides automatic inference");
        BatterySnapshot s=new BatterySnapshot(0,0,0,50,-250,4,30,"Discharging","test","test");
        check(close(s.watts,-1),"signed watts");
        s=new BatterySnapshot(0,0,0,50,Double.NaN,4,30,"Unknown","test","test");
        check(Double.isNaN(s.watts),"missing current propagates");
        c=new CurrentCalibration();
        for(int i=0;i<=8;i++)c.observe(-360,5000000-i*3000L,-1,i*30000L);
        check(c.learned()==CurrentCalibration.Unit.MILLIAMP,"30 second background counter windows");
        c=new CurrentCalibration();
        for(int i=0;i<3;i++)c.observe(-180000,5000000-i*1500L,-1,i*30000L);
        check(c.learned()==CurrentCalibration.Unit.MICROAMP,"30 second background high readings");
        c.resetEvidence();
        check(c.learned()==CurrentCalibration.Unit.MICROAMP,"pause retains learned unit");
        return passed;
    }
    public static void main(String[] args) { System.out.println(run()+" checks passed"); }
}
