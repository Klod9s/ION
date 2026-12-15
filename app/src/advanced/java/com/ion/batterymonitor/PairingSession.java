package com.ion.batterymonitor;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.annotation.RequiresApi;
import java.util.UUID;
import java.util.function.Consumer;

/** One explicit ONYX-style notification session. Only WirelessProbe owns the local identity. */
@RequiresApi(30)
final class PairingSession {
    private final Context context;
    private final Consumer<String> done;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final String nonce=UUID.randomUUID().toString();
    private final long deadline=SystemClock.elapsedRealtime()+WirelessAdbPairingReceiver.SESSION_MS;
    private Thread worker;
    private boolean closed, verifying;
    private int detected=-1;

    PairingSession(Context context,Consumer<String> done){
        this.context=context.getApplicationContext();
        this.done=done;
    }

    void start(){
        try { WirelessAdbPairingReceiver.show(context,this,nonce); }
        catch(RuntimeException unavailable){ finish("Enable pairing notifications or use manual pairing."); return; }
        main.postDelayed(()->finish("Pairing expired. Try again."),WirelessAdbPairingReceiver.SESSION_MS);
        worker=new Thread(()->{
            try {
                int port=WirelessAdbDiscovery.awaitPairingPort(context,Thread.currentThread()::isInterrupted,
                        ignored->{},deadline-SystemClock.elapsedRealtime());
                main.post(()->{
                    if(closed||verifying)return;
                    detected=port;
                    try { WirelessAdbPairingReceiver.pairingAvailable(context,this,nonce,deadline-SystemClock.elapsedRealtime()); }
                    catch(RuntimeException unavailable){ finish("Use manual pairing."); }
                });
            }catch(Exception ignored){ /* The reply can retry discovery. */ }
        },"IonPairDiscovery");
        worker.start();
    }

    void receivePairingInput(String session,CharSequence input){
        if(closed||verifying||!nonce.equals(session))return;
        String code=input==null?"":input.toString().trim();
        if(!WirelessProbe.validCode(code)||SystemClock.elapsedRealtime()>=deadline){
            finish("Start pairing again and enter six digits."); return;
        }
        verifying=true;
        worker.interrupt();
        try { WirelessAdbPairingReceiver.beginHandshake(context,this,nonce); }
        catch(RuntimeException unavailable){finish("Use manual pairing.");return;}
        int knownPort=detected;
        worker=new Thread(()->{
            try {
                int port=knownPort>1024?knownPort:WirelessAdbDiscovery.findPairingPort(context,
                        Thread.currentThread()::isInterrupted,ignored->{});
                if(Thread.currentThread().isInterrupted()||SystemClock.elapsedRealtime()>=deadline)return;
                WirelessProbe.pairLocal(context,port,code);
                main.post(()->finish("Paired. Tap Read snapshot."));
            } catch(Exception | LinkageError error){
                main.post(()->finish("Pairing failed. Try a fresh code or manual pairing."));
            }
        },"IonPair");
        worker.start();
    }

    void pairingServiceEnded(String session){
        if(nonce.equals(session))finish("Pairing ended.");
    }

    void finish(String result){
        if(closed)return;
        closed=true;
        main.removeCallbacksAndMessages(null);
        if(worker!=null)worker.interrupt();
        try { WirelessAdbPairingReceiver.clear(context,this,nonce); }
        catch(RuntimeException ignored){ /* System already removed the notification. */ }
        done.accept(result);
    }
}
