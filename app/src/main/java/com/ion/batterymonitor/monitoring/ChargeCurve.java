package com.ion.batterymonitor.monitoring;

import java.util.Arrays;
import com.ion.batterymonitor.telemetry.BatterySnapshot;

/** Bounded charging observations by integer state of charge, not a reconstructed time series.
 * One first valid reading per level; no additional sampling. The compact archive has no commas.
 */
public final class ChargeCurve {
    private final double[] power=new double[101], temperature=new double[101];
    private final boolean[] seen=new boolean[101];
    private int count;
    private String encoded;
    public ChargeCurve(){Arrays.fill(power,Double.NaN);Arrays.fill(temperature,Double.NaN);}
    public int count(){return count;}
    public double power(int level){return power[level];}
    public double temperature(int level){return temperature[level];}
    void add(BatterySnapshot s){
        if(!"Charging".equals(s.status)||!Double.isFinite(s.percent)||s.percent<0||s.percent>100)return;
        int level=(int)Math.round(s.percent);
        double w=CalibrationAccounting.trusted(s.calibration)&&s.watts>=0&&s.watts<=300?s.watts:Double.NaN;
        double t=s.celsius>=-40&&s.celsius<=120?s.celsius:Double.NaN;
        if(!Double.isFinite(w)&&!Double.isFinite(t))return;
        if(!seen[level]){seen[level]=true;count++;encoded=null;}
        if(!Double.isFinite(power[level])&&Double.isFinite(w)){power[level]=Math.round(w*100)/100.0;encoded=null;}
        if(!Double.isFinite(temperature[level])&&Double.isFinite(t)){temperature[level]=Math.round(t*10)/10.0;encoded=null;}
    }
    void resetPower(){
        Arrays.fill(power,Double.NaN);
        for(int i=0;i<101;i++)if(seen[i]&&!Double.isFinite(temperature[i])){seen[i]=false;count--;}
        encoded=null;
    }
    String encode(){
        if(count==0)return null;
        if(encoded!=null)return encoded;
        StringBuilder b=new StringBuilder();
        for(int i=0;i<101;i++)if(seen[i]){
            if(b.length()>0)b.append(';');
            b.append(i).append(':').append(Double.isFinite(power[i])?Double.toString(power[i]):"-")
                    .append(':').append(Double.isFinite(temperature[i])?Double.toString(temperature[i]):"-");
        }
        return encoded=b.toString();
    }
    public static ChargeCurve decode(String data){
        ChargeCurve c=new ChargeCurve();
        if(data==null||data.isEmpty())return c;
        if(data.length()>4096)throw new IllegalArgumentException("Curve too large");
        int previous=-1;
        for(String entry:data.split(";",-1)){
            String[] f=entry.split(":",-1);
            if(f.length!=3||!f[0].matches("[0-9]{1,3}"))throw new IllegalArgumentException("Invalid curve");
            int i=Integer.parseInt(f[0]);
            if(i<=previous||i>100)throw new IllegalArgumentException("Invalid curve level");
            double w=number(f[1],0,300),t=number(f[2],-40,120);
            if(!Double.isFinite(w)&&!Double.isFinite(t))throw new IllegalArgumentException("Empty observation");
            c.seen[i]=true;
            c.power[i]=Double.isFinite(w)?Math.round(w*100)/100.0:Double.NaN;
            c.temperature[i]=Double.isFinite(t)?Math.round(t*10)/10.0:Double.NaN;
            c.count++;previous=i;
        }
        return c;
    }
    private static double number(String s,double min,double max){
        if("-".equals(s))return Double.NaN;
        if(s.length()>12||!s.matches("-?[0-9]+(\\.[0-9]+)?"))throw new IllegalArgumentException("Invalid observation");
        double n=Double.parseDouble(s);
        if(n<min||n>max)throw new IllegalArgumentException("Observation out of range");
        return n;
    }
}