package com.ion.batterymonitor;

/** Translate mAh for presentation only. Stored counters, current, voltage, Wh and watts stay native. */
final class CellCapacity {
    enum Mode { AUTO, SINGLE, DUAL }

    final boolean series;
    final int designMah;
    final int counterFactor;
    private final int driverFactor;

    private CellCapacity(boolean series,int design,int counterFactor,int driverFactor){
        this.series=series;
        this.designMah=design;
        this.counterFactor=counterFactor;
        this.driverFactor=driverFactor;
    }

    private static boolean half(double value,int reference){
        return reference>0 && value>=reference*.45 && value<=reference*.55;
    }

    static CellCapacity resolve(Mode mode,int mv,int driver,int profile,int manual,double gauge){
        int reference=manual>0?manual:profile;
        boolean split=half(driver,reference);
        // A high voltage alone does not tell us which mAh convention the vendor uses.
        boolean packVoltage=mv>=6000 && mv<=9200;
        boolean series=mode==Mode.DUAL || (mode==Mode.AUTO && packVoltage && split);
        int nativeRating=driver>0?driver:profile;
        int design=manual>0?manual:nativeRating;
        if(!series)return new CellCapacity(false,design,1,1);

        if(manual==0 && split)design=profile;
        // With one source and no corroboration only the explicit override can rescale it.
        if(mode==Mode.DUAL && manual==0 && driver>0 && profile==0 && nativeRating<=15000
                && !half(gauge,nativeRating)){
            design=2*nativeRating;
        }
        int driverFactor=half(driver,design)?2:1;
        boolean nativeCounter=driverFactor==2 || (mode==Mode.DUAL && (driver==0 || manual>0));
        // A counter already on the advertised scale must not be doubled.
        if(design>0 && gauge>=design*.68)nativeCounter=false;
        else if(half(gauge,design))nativeCounter=true;
        return new CellCapacity(true,design,nativeCounter?2:1,driverFactor);
    }

    int counterDesign(){return Math.round((float)designMah/counterFactor);}
    int factorFor(double raw){
        if(!series || designMah<=0 || !Double.isFinite(raw))return counterFactor;
        if(raw>=designMah*.68)return 1;
        return counterFactor;
    }
    double capacity(double raw){return raw*factorFor(raw);}
    double full(double raw,double driverDesign){
        if(!series)return raw;
        if(driverDesign>0 && designMah>0)return raw*(half(driverDesign,designMah)?2:1);
        return raw*driverFactor;
    }
}
