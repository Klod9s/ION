package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.util.Locale;

/** Read-only sparse observations. Never interpolates unobserved levels or charging intervals. */
final class ObservationGraph extends View {
    private final double[] x,y;
    private final double xmin,xmax,ymin,ymax;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final MinimalStyle.Palette p;
    private final float density,sp;
    enum Axis { TIME, LEVEL }
    private final String xLabel;
    private final String[] ticks;
    private float widestTick;
    private final String[] labels=new String[3];
    private final boolean connect;
    ObservationGraph(Context c,double[] x,double[] y,double xmin,double xmax,String unit,String xLabel,boolean connect){
        this(c,x,y,xmin,xmax,unit,xLabel,connect,null);
    }
    ObservationGraph(Context c,double[] x,double[] y,double xmin,double xmax,String unit,Axis axis){
        this(c,x,y,xmin,xmax,unit,axis==Axis.TIME?"Charging time (min:sec)":"Battery level",false,axis);
    }
    private ObservationGraph(Context c,double[] x,double[] y,double xmin,double xmax,String unit,String xLabel,boolean connect,Axis axis){
        super(c);this.x=x.clone();this.y=y.clone();this.xmin=xmin;this.xmax=xmax;this.xLabel=xLabel;this.connect=connect;
        p=MinimalStyle.palette(c);density=getResources().getDisplayMetrics().density;sp=getResources().getDisplayMetrics().scaledDensity;
        double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
        int count=0;
        for(double v:y)if(Double.isFinite(v)){lo=Math.min(lo,v);hi=Math.max(hi,v);count++;}
        if(count==0){lo=0;hi=1;}else if(hi-lo<.1){lo-=.5;hi+=.5;}
        ymin=lo;ymax=hi;
        for(int i=0;i<3;i++)labels[i]=String.format(Locale.getDefault(),"%.1f",ymin+(ymax-ymin)*i/2);
        paint.setTextSize(10*sp);
        ticks=axis==null || xmax<=xmin?null:new String[5];
        if(ticks!=null){
            for(int i=0;i<ticks.length;i++){
                double value=xmin+(xmax-xmin)*i/4;
                long seconds=Math.round(value/1000);
                ticks[i]=axis==Axis.TIME?String.format(Locale.getDefault(),"%d:%02d",seconds/60,seconds%60)
                        :String.format(Locale.getDefault(),"%.0f%%",value);
                widestTick=Math.max(widestTick,paint.measureText(ticks[i]));
            }
        }
        setContentDescription(count+" observations, "+unit+", "+xLabel+(ticks==null?"":", "+ticks[0]+" to "+ticks[4]));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float line=paint.getFontSpacing();
        float left=52*density,right=getWidth()-8*density,top=12*density,bottom=getHeight()-26*density;
        if(ticks!=null){
            for(String label:labels)left=Math.max(left,paint.measureText(label)+6*density);
            right=getWidth()-widestTick/2-2*density;
            top=Math.max(top,line/2+3*density);
            bottom=getHeight()-2*line-12*density;
        }
        if(right<=left||bottom<=top)return;
        paint.setTextSize(10*sp);paint.setStrokeWidth(density);
        paint.setTextAlign(Paint.Align.RIGHT);
        for(int i=0;i<3;i++){
            float yy=bottom-(bottom-top)*i/2;
            paint.setColor(p.line);c.drawLine(left,yy,right,yy,paint);
            paint.setColor(p.muted);c.drawText(labels[i],left-4*density,yy+3*density,paint);
        }
        paint.setTextAlign(Paint.Align.CENTER);paint.setColor(p.muted);
        if(ticks!=null){
            float width=right-left;
            int step=width>=4*(widestTick+6*density)?1:width>=2*(widestTick+6*density)?2:4;
            for(int i=0;i<=4;i+=step){
                float xx=left+width*i/4;
                c.drawLine(xx,bottom,xx,bottom+3*density,paint);
                if(i==0 || width>=widestTick+4*density)
                    c.drawText(ticks[i],xx,bottom+5*density-paint.ascent(),paint);
            }
        }
        float center=(left+right)/2;
        if(ticks!=null && 2*Math.min(center,getWidth()-center)<paint.measureText(xLabel))center=getWidth()/2f;
        if(ticks==null || paint.measureText(xLabel)<=getWidth())
            c.drawText(xLabel,center,getHeight()-Math.max(5*density,paint.descent()),paint);
        paint.setColor(p.accent);paint.setStrokeWidth(1.5f*density);
        float px=0,py=0;boolean previous=false;
        for(int i=0;i<y.length;i++){
            if(!Double.isFinite(x[i])||!Double.isFinite(y[i])){previous=false;continue;}
            float xx=left+(right-left)*(float)((x[i]-xmin)/Math.max(1e-9,xmax-xmin));
            float yy=bottom-(bottom-top)*(float)((y[i]-ymin)/(ymax-ymin));
            if(previous&&connect)c.drawLine(px,py,xx,yy,paint);
            c.drawCircle(xx,yy,2.6f*density,paint);px=xx;py=yy;previous=true;
        }
    }
}