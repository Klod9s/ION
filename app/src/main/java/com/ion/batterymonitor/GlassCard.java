package com.ion.batterymonitor;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** ONYX Monitor glass construction, adapted for ION's yellow accent.
 * Shaders are rebuilt only on bounds changes; no blur or animation. */
final class GlassCard extends Drawable {
    private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG), glow=new Paint(Paint.ANTI_ALIAS_FLAG),
            stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF(), edge=new RectF();
    private final float radius,width;
    private final int accent;
    private final boolean flat;
    GlassCard(float radius,float width,int accent,boolean flat){
        this.radius=radius;this.width=width;this.accent=accent;this.flat=flat;
        stroke.setStyle(Paint.Style.STROKE);stroke.setStrokeWidth(width);
    }
    private static int mix(int a,int b,float t){
        return Color.rgb((int)(Color.red(a)+(Color.red(b)-Color.red(a))*t),
                (int)(Color.green(a)+(Color.green(b)-Color.green(a))*t),
                (int)(Color.blue(a)+(Color.blue(b)-Color.blue(a))*t));
    }
    private static int alpha(int c,int a){return (c&0xffffff)|(a<<24);}
    @Override protected void onBoundsChange(Rect bounds){
        rect.set(bounds);edge.set(rect);edge.inset(width/2,width/2);
        if(rect.isEmpty())return;
        float x=rect.left,y=rect.top,w=rect.width(),h=rect.height();
        int top=mix(0xff121d2c,accent,.04f),bottom=mix(0xff0c1420,accent,.02f);
        fill.setShader(new LinearGradient(x,y,x,y+h,
                flat?0xff182434:alpha(top,235),flat?0xff111b29:alpha(bottom,235),Shader.TileMode.CLAMP));
        if(flat){stroke.setShader(null);stroke.setColor(0x96465c72);return;}
        glow.setShader(new RadialGradient(x+w*.88f,y+h,Math.max(w,h)*.8f,
                alpha(accent,26),alpha(accent,0),Shader.TileMode.CLAMP));
        int hi=mix(accent,0xff7896af,.5f);
        stroke.setShader(new LinearGradient(x,y,x+w,y+h,new int[]{alpha(hi,105),0x3c556e87,alpha(accent,80)},
                new float[]{0,.55f,1},Shader.TileMode.CLAMP));
    }
    @Override public void draw(Canvas c){
        if(rect.isEmpty())return;
        float r=Math.min(radius,Math.min(rect.width(),rect.height())/2);
        c.drawRoundRect(rect,r,r,fill);
        if(!flat)c.drawRoundRect(rect,r,r,glow);
        if(!edge.isEmpty())c.drawRoundRect(edge,Math.max(0,r-width/2),Math.max(0,r-width/2),stroke);
    }
    @Override public void getOutline(Outline o){o.setRoundRect(getBounds(),Math.min(radius,Math.min(rect.width(),rect.height())/2));}
    @Override public void setAlpha(int a){fill.setAlpha(a);glow.setAlpha(a);stroke.setAlpha(a);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){fill.setColorFilter(f);glow.setColorFilter(f);stroke.setColorFilter(f);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
