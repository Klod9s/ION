package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;

/** Keep both percentages legible even for a zero-width or very narrow segment. */
final class TimeSplitBar extends View {
    private final TimeSplit data;
    private final MinimalStyle.Palette colors;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline=new Path();
    private final float size;

    TimeSplitBar(Context context,TimeSplit data,String first,String second){
        super(context);
        this.data=data;
        colors=MinimalStyle.palette(context);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        size=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,13,getResources().getDisplayMetrics());
        setMinimumHeight(Math.max(MinimalStyle.dp(context,32),Math.round(size*2)));
        setContentDescription(first+" "+data.left+", "+second+" "+data.right+
                (data.unknown>0?", Unknown "+data.gap:""));
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        setMeasuredDimension(resolveSize(MinimalStyle.dp(getContext(),260),widthSpec),
                resolveSize(getSuggestedMinimumHeight(),heightSpec));
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        outline.reset();
        outline.addRoundRect(0,0,w,h,h*.5f,h*.5f,Path.Direction.CW);
        paint.setTextSize(size);
        float max=Math.max(paint.measureText(data.left),paint.measureText(data.right));
        if(max>w*.4f)paint.setTextSize(size*w*.4f/max);
    }
    @Override protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();
        float x=(float)(data.first*w),y=(float)((1-data.second)*w);
        float inset=Math.max(paint.measureText(data.left),paint.measureText(data.right))*.5f+w*.04f;
        float left=Math.min(w*.5f-inset,Math.max(inset,x*.5f));
        float right=Math.max(w*.5f+inset,Math.min(w-inset,(w+y)*.5f));
        float baseline=(h-paint.ascent()-paint.descent())*.5f;
        int save=c.save();
        c.clipPath(outline);
        paint.setColor(colors.line);
        c.drawRect(0,0,w,h,paint);
        if(Double.isFinite(data.unknown)){
            if(data.unknown>0){
                int clip=c.save();
                c.clipRect(x,0,y,h);
                paint.setColor(colors.muted);
                paint.setAlpha(70);
                float step=Math.max(1,h/4f);
                for(float n=x-h;n<y;n+=step)c.drawLine(n,h,n+h,0,paint);
                c.restoreToCount(clip);
            }
            paint.setColor(colors.accent);
            c.drawRect(0,0,x,h,paint);
            paint.setColor(colors.selection);
            c.drawRect(y,0,w,h,paint);
        }
        // Draw each label in both contrast colors, clipped exactly at the fill edge.
        labels(c,left,right,baseline,colors.fg);
        c.clipRect(0,0,x,h);
        labels(c,left,right,baseline,colors.onAccent);
        c.restoreToCount(save);
    }
    private void labels(Canvas c,float left,float right,float baseline,int color){
        paint.setColor(color);
        c.drawText(data.left,left,baseline,paint);
        c.drawText(data.right,right,baseline,paint);
    }
}
