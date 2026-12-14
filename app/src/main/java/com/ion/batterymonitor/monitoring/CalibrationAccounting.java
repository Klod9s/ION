package com.ion.batterymonitor.monitoring;

/** Accounting guards for the reader's unit · confidence · polarity label. */
final class CalibrationAccounting {
    private CalibrationAccounting(){}
    static boolean trusted(String label){return !label.contains("unverified");}
    static boolean sameScaleAndSign(String a,String b){
        int ai=a.indexOf(" · "),bi=b.indexOf(" · ");
        String unitA=ai<0?a:a.substring(0,ai),unitB=bi<0?b:b.substring(0,bi);
        return unitA.equals(unitB)&&a.endsWith(" · inverted sign")==b.endsWith(" · inverted sign");
    }
}
