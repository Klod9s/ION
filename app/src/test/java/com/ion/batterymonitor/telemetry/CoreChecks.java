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
        powerChecks();
        recoveryChecks();
        counterChecks();
        return passed;
    }
    private static void powerChecks() {
        for(long raw:new long[]{-400,-400000,400,400000}) {
            CurrentCalibration c=new CurrentCalibration();
            int flow=raw<0?-1:1;
            for(int i=0;i<=10;i++) {
                double ma=c.observe(raw,CurrentCalibration.MISSING,flow,i*1000L,4);
                BatterySnapshot s=new BatterySnapshot(i*1000L,raw,0,50,ma,4,30,"","","");
                check(close(ma,flow*400) && close(s.watts,flow*1.6),"equivalent mA and µA readings");
                if(i<10)check(c.learned()==CurrentCalibration.Unit.AUTO && c.confidence().contains("unverified"),
                        "no early lock or trusted energy");
            }
            CurrentCalibration.Unit expected=Math.abs(raw)==400?CurrentCalibration.Unit.MILLIAMP:CurrentCalibration.Unit.MICROAMP;
            check(c.powerInferred() && c.learned()==expected,"ten seconds of consistent power");
            c.resetEvidence();
            check(c.learned()==expected && !c.confidence().contains("unverified"),"pause retains inferred scale");
        }
        CurrentCalibration c=new CurrentCalibration();
        for(int i=0;i<=10;i++)c.observe(i==5?-400000:-400,0,-1,i*1000L,4);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"one opposing vote vetoes the window");
        for(int i=11;i<=21;i++)c.observe(-400,0,-1,i*1000L,4);
        check(c.learned()==CurrentCalibration.Unit.MILLIAMP,"an inconclusive window retries");
        c=new CurrentCalibration();
        for(int i=0;i<6;i++)c.observe(-400,0,-1,i*5000L,4);
        check(c.learned()==CurrentCalibration.Unit.MILLIAMP,"six slow samples");
        c=new CurrentCalibration();
        for(int i=0;i<5;i++)c.observe(-400,0,-1,i*3000L,4);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"five samples cannot lock");
        c.observe(-400,0,-1,30000,4);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"long gap breaks fast window");
        for(int i=31;i<=36;i++)c.observe(-400,0,-1,i*1000L,4);
        for(int i=37;i<=42;i++)c.observe(400,0,1,i*1000L,4);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"direction change breaks fast window");
        for(long raw:new long[]{0,-5,-15000,-20000000}){
            c=new CurrentCalibration();
            for(int i=0;i<=10;i++)c.observe(raw,0,-1,i*1000L,4);
            check(c.learned()==CurrentCalibration.Unit.AUTO,"ambiguous power cannot lock");
        }
        c=new CurrentCalibration();
        for(int i=0;i<=10;i++)c.observe(-400,0,0,i*1000L,4);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"unknown flow cannot vote");
        c=new CurrentCalibration();
        for(int i=0;i<=120;i++)c.observe(-360,5000000-i*100L,-1,i*1000L,1.8);
        check(c.learned()==CurrentCalibration.Unit.MILLIAMP && !c.powerInferred(),"counter rescues invalid voltage");
        c=new CurrentCalibration();
        for(int i=0;i<=10;i++)c.observe(400,0,-1,i*1000L,4);
        check(c.inverted() && close(c.observe(-400,0,1,11000,4),400),"reversed mA sensor sign");
        c.restore(CurrentCalibration.Unit.MICROAMP,CurrentCalibration.Unit.MILLIAMP,false,true);
        check(close(c.observe(-400,0,-1,0,4),-.4),"manual µA takes priority");
        c.restore(CurrentCalibration.Unit.AUTO,c.learned(),false,c.powerInferred());
        check(close(c.observe(-40,0,-1,0,4),-40) && c.powerInferred(),"restored scale at low current");
        c=new CurrentCalibration("OnePlus","CPH2645",35);
        check(close(c.observe(-40,0,-1,0,4),-40),"ONYX compatibility default");
        check(close(c.observe(-400000,0,-1,1000,4),-400),"compatibility default yields to µA");
        c=new CurrentCalibration("OnePlus","CPH2645",36);
        check(close(c.observe(-40,0,-1,0,4),-.04),"compatibility default limited to known firmware");
    }
    private static void recoveryChecks(){
        CurrentCalibration c=new CurrentCalibration();
        for(int i=0;i<60;i++){
            double value=c.observe(1000,4999000,1,i*1000L,4,99);
            check(Double.isNaN(value) && c.learned()==CurrentCalibration.Unit.AUTO,"trickle cannot lock mA");
        }
        for(int i=60;i<=70;i++)c.observe(-400000,4999000,-1,i*1000L,4,99);
        check(c.learned()==CurrentCalibration.Unit.MICROAMP,"normal discharge after top-off");
        c.restore(CurrentCalibration.Unit.AUTO,CurrentCalibration.Unit.MILLIAMP,false,true);
        c.observe(-400000,0,-1,0,4);
        check(close(c.observe(-400,0,-1,1000,4),-400),"one spike cannot rewrite mA");
        c.observe(-400000,0,-1,2000,4);
        c.observe(-400000,0,-1,3000,4);
        check(close(c.observe(-400000,0,-1,4000,4),-400)
                && c.learned()==CurrentCalibration.Unit.MICROAMP,"recover stale mA");
        for(int i=0;i<=120;i++)c.observe(-360,5000000-i*100L,-1,5000+i*1000L,4);
        check(c.learned()==CurrentCalibration.Unit.MILLIAMP,"counter corrects stale µA");
        c.restore(CurrentCalibration.Unit.MILLIAMP,CurrentCalibration.Unit.AUTO,false);
        for(int i=0;i<6;i++)c.observe(-400000,0,-1,i*1000L,4);
        check(c.effective()==CurrentCalibration.Unit.MILLIAMP,"keep manual setting");
        check(close(c.observe(1000,0,1,7000,4,99),1000),"manual override during top-off");

        c=new CurrentCalibration();
        for(int i=0;i<20;i++){
            double ma=c.observe(5000,CurrentCalibration.MISSING,1,i*1000L,4,40);
            check(close(ma*4/1000,20) && c.learned()==CurrentCalibration.Unit.AUTO,
                    "show provisional 20 W without committing a flat level");
        }
        c.observe(5000,CurrentCalibration.MISSING,1,20000,4,41);
        check(c.learned()==CurrentCalibration.Unit.MILLIAMP,"fast charge with level confirmation");
        c=new CurrentCalibration();
        c.observe(5000,0,1,0,4,40);
        c.observe(5000,0,1,10000,4,41);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"two readings cannot confirm fast charge");
        c.resetEvidence();
        for(int i=0;i<15;i++)c.observe(5000,0,1,20000+i*1000L,4,42);
        check(c.learned()==CurrentCalibration.Unit.AUTO,"pause discards old level evidence");
    }

    private static void counterChecks(){
        ChargeCounter.Unit unknown=ChargeCounter.Unit.UNKNOWN;
        long normal=ChargeCounter.microampHours(1950000,39,unknown);
        long coarse=ChargeCounter.microampHours(1950,39,unknown);
        check(normal==1950000 && normal==coarse,"standard and mAh counters agree");
        check(coarse-ChargeCounter.microampHours(1850,37,unknown)==100000,"100 mAh drop");
        check(ChargeCounter.microampHours(1950,1,unknown)==CurrentCalibration.MISSING,"low charge ambiguous");
        check(ChargeCounter.microampHours(1950,1,ChargeCounter.Unit.UAH)==1950,"keep low µAh");
        check(ChargeCounter.microampHours(50,1,ChargeCounter.Unit.MAH)==50000,"keep low mAh");
        check(ChargeCounter.microampHours(1950,Double.NaN,unknown)==CurrentCalibration.MISSING,"missing level");
        for(long raw:new long[]{0,-1,Long.MIN_VALUE,Long.MAX_VALUE,100000001,2,30000})
            check(ChargeCounter.microampHours(raw,39,unknown)==CurrentCalibration.MISSING,"invalid counter");
    }
    public static void main(String[] args) { System.out.println(run()+" checks passed"); }
}
