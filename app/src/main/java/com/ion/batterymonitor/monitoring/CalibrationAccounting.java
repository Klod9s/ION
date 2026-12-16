package com.ion.batterymonitor.monitoring;

/** Accounting guards for the reader's unit · confidence · polarity label. */
public final class CalibrationAccounting {
    private CalibrationAccounting(){}
    public static boolean trusted(String label){return !label.contains("unverified");}
    public static boolean sameScaleAndSign(String a,String b){
        if(a.equals(b))return true;
        int ai=a.indexOf(" · "),bi=b.indexOf(" · ");
        if(ai<0)ai=a.length();if(bi<0)bi=b.length();
        return ai==bi&&a.regionMatches(0,b,0,ai)&&a.endsWith(" · inverted sign")==b.endsWith(" · inverted sign");
    }
}
