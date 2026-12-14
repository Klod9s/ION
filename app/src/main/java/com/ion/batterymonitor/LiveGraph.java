package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import com.ion.batterymonitor.telemetry.BatterySnapshot;

/** Fixed ring, actual elapsed time on x axis, no interpolation across missing intervals. */
public final class LiveGraph extends View {
    private static final int CAPACITY=64;
    private static final long WINDOW=60000;
    private final long[] times=new long[CAPACITY];
    private final double[] values=new double[CAPACITY];
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final Path area=new Path();
    private android.graphics.LinearGradient fill;
    private int fillHeight=-1;
    private int head,size,metric;
    private String calibration;
    private final int muted,accent;
    public LiveGraph(Context c) {
        this(c, themeColor(c, android.R.attr.textColorSecondary, 0xff888888),
                themeColor(c, android.R.attr.colorAccent, SignatureStyle.ACCENT));
    }
    private static int themeColor(Context c, int attr, int fallback) {
        android.content.res.TypedArray colors = c.obtainStyledAttributes(new int[]{attr});
        try { return colors.getColor(0, fallback); }
        finally { colors.recycle(); }
    }
    LiveGraph(Context c,int muted,int accent) {
        super(c); this.muted=muted; this.accent=accent;
        setContentDescription("Live graph, last 60 seconds");
    }
    // Each graph instance receives the same snapshot; no extra sensor reads.
    void metric(int m) { metric=m; }
    void add(BatterySnapshot s) {
        if(metric<=1&&!s.calibration.equals(calibration)){head=0;size=0;calibration=s.calibration;}
        times[head]=s.elapsedMs;
        values[head]=metric==0?s.milliamps:metric==1?s.watts:metric==2?s.celsius:s.percent;
        head=(head+1)%CAPACITY; size=Math.min(CAPACITY,size+1); if(isShown())invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density=getResources().getDisplayMetrics().density;
        float left=2*density,right=getWidth()-2*density,top=5*density,bottom=getHeight()-5*density;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(density); paint.setColor(muted); paint.setAlpha(45);
        for(int i=0;i<3;i++){float y=top+(bottom-top)*i/2;canvas.drawLine(left,y,right,y,paint);}
        if(size==0)return;
        long end=times[(head-1+CAPACITY)%CAPACITY],start=end-WINDOW;
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(int j=0;j<size;j++){int i=(head-size+j+CAPACITY)%CAPACITY;if(times[i]>=start&&Double.isFinite(values[i])){min=Math.min(min,values[i]);max=Math.max(max,values[i]);}}
        if(!Double.isFinite(min))return;
        if(metric==3){min=0;max=100;} else if(max-min<.001){min-=.5;max+=.5;}
        path.reset();area.reset();long prev=-1;boolean connected=false;float lastX=0;
        for(int j=0;j<size;j++){
            int i=(head-size+j+CAPACITY)%CAPACITY;
            if(times[i]<start||!Double.isFinite(values[i])){if(connected){area.lineTo(lastX,bottom);area.close();}connected=false;continue;}
            float x=left+(right-left)*(times[i]-start)/(float)WINDOW;
            float y=bottom-(bottom-top)*(float)((values[i]-min)/(max-min));
            if(!connected||times[i]-prev>4000||times[i]<=prev){
                if(connected){area.lineTo(lastX,bottom);area.close();}
                path.moveTo(x,y);area.moveTo(x,bottom);area.lineTo(x,y);
            }else{path.lineTo(x,y);area.lineTo(x,y);}
            connected=true;prev=times[i];lastX=x;
        }
        if(connected){area.lineTo(lastX,bottom);area.close();}
        if(fillHeight!=getHeight()){
            fillHeight=getHeight();
            fill=new android.graphics.LinearGradient(0,top,0,Math.max(top+1,bottom),0x38eaff00,0x00eaff00,android.graphics.Shader.TileMode.CLAMP);
        }
        paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);paint.setShader(fill);canvas.drawPath(area,paint);paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);paint.setColor(accent);paint.setAlpha(45);paint.setStrokeWidth(5*density);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(path,paint);
        paint.setAlpha(255);paint.setStrokeWidth(2*density);
        canvas.drawPath(path,paint);
    }
}
