package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.monitoring.CalibrationAccounting;

/** Fixed ring, actual elapsed time on x axis, no interpolation across missing intervals. */
public final class LiveGraph extends View {
    private static final int CAPACITY=64;
    private static final long WINDOW=60000;
    private final long[] times=new long[CAPACITY];
    private final double[] values=new double[CAPACITY];
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final Path fillPath;
    private final Paint fillPaint;
    private int head,size,metric;
    private String calibration;
    private long visibleSince;
    private final int muted,accent;
    public LiveGraph(Context c) {
        this(c, themeColor(c, android.R.attr.textColorSecondary, 0xff888888),
                themeColor(c, android.R.attr.colorAccent, MinimalStyle.palette(c).accent));
    }
    private static int themeColor(Context c, int attr, int fallback) {
        android.content.res.TypedArray colors = c.obtainStyledAttributes(new int[]{attr});
        try { return colors.getColor(0, fallback); }
        finally { colors.recycle(); }
    }
    LiveGraph(Context c,int muted,int accent) {
        super(c); this.muted=muted; this.accent=accent;
        boolean signature=MinimalStyle.palette(c)==MinimalStyle.YELLOW;
        fillPath=signature?new Path():null;
        fillPaint=signature?new Paint(Paint.ANTI_ALIAS_FLAG):null;
        setContentDescription("Live graph, last 60 seconds");
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        if(fillPaint!=null&&h>0)fillPaint.setShader(new android.graphics.LinearGradient(
                0,0,0,h,0x38ffdf76,0x00ffdf76,android.graphics.Shader.TileMode.CLAMP));
    }
    // Each graph instance receives the same snapshot; no extra sensor reads.
    void metric(int m) { metric=m; }
    void reset(long elapsedMs) {
        visibleSince=elapsedMs;
        head=size=0;
        calibration=null;
        invalidate();
    }
    void add(BatterySnapshot s) {
        // A callback queued before a fast tab switch must not seed the new trace.
        if(s.elapsedMs<visibleSince)return;
        if(metric<=1){
            // Confirming the displayed scale should not erase the first ten seconds.
            if(calibration!=null&&!CalibrationAccounting.sameScaleAndSign(calibration,s.calibration)){
                head=0;
                size=0;
            }
            calibration=s.calibration;
        }
        times[head]=s.elapsedMs;
        values[head]=metric==0?s.milliamps:metric==1?s.watts:metric==2?s.celsius:s.percent;
        head=(head+1)%CAPACITY; size=Math.min(CAPACITY,size+1); if(isShown())invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density=getResources().getDisplayMetrics().density;
        float left=2*density,right=getWidth()-2*density,top=5*density,bottom=getHeight()-5*density;
        if(fillPath!=null){
            left=10*density;right=getWidth()-left;top=8*density;bottom=getHeight()-top;
            fillPath.rewind();
        }
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(density); paint.setColor(muted); paint.setAlpha(45);
        for(int i=0;i<3;i++){float y=top+(bottom-top)*i/2;canvas.drawLine(left,y,right,y,paint);}
        if(size==0)return;
        long end=times[(head-1+CAPACITY)%CAPACITY],start=end-WINDOW;
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(int j=0;j<size;j++){int i=(head-size+j+CAPACITY)%CAPACITY;if(times[i]>=start&&Double.isFinite(values[i])){min=Math.min(min,values[i]);max=Math.max(max,values[i]);}}
        if(!Double.isFinite(min))return;
        if(metric==3){min=0;max=100;} else if(max-min<.001){min-=.5;max+=.5;}
        float lastX=0,lastY=0;
        path.reset();long prev=-1;boolean connected=false;
        for(int j=0;j<size;j++){
            int i=(head-size+j+CAPACITY)%CAPACITY;
            if(times[i]<start||!Double.isFinite(values[i])){prev=-1;continue;}
            float x=left+(right-left)*(times[i]-start)/(float)WINDOW;
            float y=bottom-(bottom-top)*(float)((values[i]-min)/(max-min));
            if(!connected||prev<0||times[i]-prev>4000||times[i]<=prev){
                if(fillPath!=null){
                    if(connected){fillPath.lineTo(lastX,bottom);fillPath.close();}
                    fillPath.moveTo(x,bottom);
                }
                path.moveTo(x,y);
            }else{path.lineTo(x,y);}
            if(fillPath!=null)fillPath.lineTo(x,y);
            lastX=x;lastY=y;connected=true;prev=times[i];
        }
        paint.setStyle(Paint.Style.STROKE);paint.setColor(accent);paint.setAlpha(255);
        paint.setStrokeWidth(2*density);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        if(fillPath!=null&&connected){
            fillPath.lineTo(lastX,bottom);
            fillPath.close();
            canvas.drawPath(fillPath,fillPaint);
        }
        canvas.drawPath(path,paint);
        // A single moveTo has no stroke. Show the first reading immediately after reset.
        if(size==1 && connected)canvas.drawPoint(lastX,lastY,paint);
    }
}
