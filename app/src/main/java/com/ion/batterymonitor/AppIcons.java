package com.ion.batterymonitor;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Only requested report rows load icons. No package inventory or persistent cache. */
final class AppIcons {
    private static final ThreadPoolExecutor loader=new ThreadPoolExecutor(0,1,8,TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(96),new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final class Cached {
        final android.graphics.drawable.Drawable.ConstantState icon;
        final String name;final long time;
        Cached(android.graphics.drawable.Drawable.ConstantState icon,String name){this.icon=icon;this.name=name;time=android.os.SystemClock.elapsedRealtime();}
    }
    private static final android.util.LruCache<String,Cached> cache=new android.util.LruCache<>(32);
    static void add(LinearLayout line,String pkg,TextView label){
        PackageManager pm=line.getContext().getApplicationContext().getPackageManager();
        ImageView icon=new ImageView(line.getContext());
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setImageDrawable(pm.getDefaultActivityIcon());
        int size=MinimalStyle.dp(line.getContext(),30);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(size,size);
        lp.setMarginEnd(MinimalStyle.dp(line.getContext(),10));
        line.addView(icon,lp);
        if(pkg.contains(" "))return;
        android.content.res.Configuration config=line.getResources().getConfiguration();
        String key=pkg+"|"+config.densityDpi+"|"+config.getLocales().toLanguageTags()+"|"+config.uiMode;
        WeakReference<ImageView> target=new WeakReference<>(icon);
        WeakReference<TextView> title=new WeakReference<>(label);
        loader.execute(()->{
            try{
                Cached found=cache.get(key);
                if(found!=null&&android.os.SystemClock.elapsedRealtime()-found.time>=120000){cache.remove(key);found=null;}
                android.graphics.drawable.Drawable drawable;
                String name;
                if(found==null){
                    ApplicationInfo info=pm.getApplicationInfo(pkg,0);
                    drawable=info.loadIcon(pm);name=info.loadLabel(pm).toString();
                    android.graphics.drawable.Drawable.ConstantState state=drawable.getConstantState();
                    if(state!=null)cache.put(key,new Cached(state,name));
                }else{
                    drawable=found.icon.newDrawable();name=found.name;
                }
                ImageView view=target.get();
                if(view!=null)view.post(()->{
                    view.setImageDrawable(drawable);
                    TextView text=title.get();
                    if(text!=null)text.setText(name);
                });
            }catch(PackageManager.NameNotFoundException | RuntimeException unavailable){
                // Keep the package name and default icon for hidden or removed apps.
            }
        });
    }
}
