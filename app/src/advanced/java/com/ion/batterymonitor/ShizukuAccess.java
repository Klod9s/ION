package com.ion.batterymonitor;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import rikka.shizuku.Shizuku;

/** Worker only. A permission result can only resume the user action that requested it. */
final class ShizukuAccess {
    private static final int REQUEST = 713;
    private ShizukuAccess() {}

    static String read(String packageName) throws Exception {
        if (!Shizuku.pingBinder() || Shizuku.isPreV11()) throw new IOException("Not running");
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            CountDownLatch decision = new CountDownLatch(1);
            Shizuku.OnRequestPermissionResultListener listener = (code, grant) -> {
                if (code == REQUEST) decision.countDown();
            };
            Shizuku.addRequestPermissionResultListener(listener);
            try {
                Shizuku.requestPermission(REQUEST);
                if (!decision.await(30,TimeUnit.SECONDS)
                        || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED)
                    throw new IOException("Permission unavailable");
            } finally {
                Shizuku.removeRequestPermissionResultListener(listener);
            }
        }

        Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                new ComponentName(packageName, ShizukuProbe.class.getName()))
                .tag("ion-battery-v1").daemon(false).processNameSuffix("battery_probe").version(1);
        CountDownLatch ready = new CountDownLatch(1);
        AtomicReference<IBinder> service = new AtomicReference<>();
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                service.set(binder);
                ready.countDown();
            }
            @Override public void onServiceDisconnected(ComponentName name) {
                service.set(null);
                ready.countDown();
            }
        };
        try {
            Shizuku.bindUserService(args, connection);
            if (!ready.await(10, TimeUnit.SECONDS)) throw new IOException("Bind timeout");
            IBinder binder = service.get();
            if (binder == null || !binder.pingBinder()
                    || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED)
                throw new IOException("Disconnected");
            return IBatteryProbe.Stub.asInterface(binder).snapshot();
        } finally {
            try { Shizuku.unbindUserService(args, connection, true); }
            catch (RuntimeException disconnected) { /* Remote process already gone. */ }
        }
    }
}
