package com.ion.batterymonitor;

import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.function.IntConsumer;

/** Equal-width, directly selectable options in the Minimal palette. */
final class ChoiceStrip extends LinearLayout {
    ChoiceStrip(Context c,String[] labels,int selected,IntConsumer change){
        super(c);setOrientation(HORIZONTAL);setBaselineAligned(false);
        for(int i=0;i<labels.length;i++){
            final int index=i;
            Button option=new Button(c);option.setText(labels[i]);MinimalStyle.button(option,i==selected,false);
            option.setSelected(i==selected);option.setMinWidth(0);option.setMinimumWidth(0);
            option.setPadding(MinimalStyle.dp(c,3),0,MinimalStyle.dp(c,3),0);
            LayoutParams lp=new LayoutParams(0,-2,1);
            if(i>0)lp.setMarginStart(MinimalStyle.dp(c,6));
            addView(option,lp);
            option.setOnClickListener(v->{if(index!=selected)change.accept(index);});
        }
    }
}
