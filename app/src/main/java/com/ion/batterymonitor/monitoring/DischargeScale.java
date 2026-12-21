package com.ion.batterymonitor.monitoring;

/** A display-only conversion for one discharge. Never a learned battery capacity. */
final class DischargeScale {
    private DischargeScale(){}

    static double monitorReference(long duration,long levelMs,double drop,double onMs,double offMs,
                                   long covered,long onCovered,long offCovered,double assignedMah,double totalMah){
        if(duration-covered>30000 || covered<duration*.995)return Double.NaN;
        if(covered<duration && (onCovered<onMs*.99 || offCovered<offMs*.99))return Double.NaN;
        return reference(duration,levelMs,onCovered+offCovered,drop,assignedMah,totalMah);
    }

    static double reference(long duration,long levelMs,double covered,double drop,double assignedMah,double totalMah){
        // This split can use the first level step; forecasts and capacity learning have stricter rules.
        if(duration<60000 || levelMs!=duration || !(covered>=duration*.99 && covered<=duration)
                || !(drop>=1 && drop<=100))
            return Double.NaN;
        // Only tolerate small timing gaps when the counter independently bounds the missing charge.
        if(covered<duration && !(totalMah>0 && assignedMah>=totalMah*.995 && assignedMah<=totalMah+1e-6))
            return Double.NaN;
        double reference=100*assignedMah/drop;
        return reference>=500 && reference<=30000 ? reference : Double.NaN;
    }
}
