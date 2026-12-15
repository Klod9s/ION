package com.ion.batterymonitor;

import android.content.Context;
import android.os.Build;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbConnection;
import io.github.muntashirakon.adb.AdbStream;
import io.github.muntashirakon.adb.IonPairingConnection;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

/** One operation at a time, always on loopback. No helper left running. */
final class WirelessProbe extends AbsAdbConnectionManager {
    private static final String HOST = "127.0.0.1";
    private static final String NAME = "ION Wireless ADB";
    private final WirelessAdbIdentity identity;

    static int port(String input) {
        if (input == null || !input.matches("[0-9]{4,5}")) return -1;
        int value = Integer.parseInt(input);
        return value > 1024 && value <= 65535 ? value : -1;
    }

    static boolean validCode(String input) { return input != null && input.matches("[0-9]{6}"); }

    private WirelessProbe(Context context) throws Exception {
        identity = WirelessAdbIdentity.loadExisting(context);
        setApi(Build.VERSION.SDK_INT);
        setTimeout(8, TimeUnit.SECONDS);
        setThrowOnUnauthorised(true);
    }

    @Override protected PrivateKey getPrivateKey() { return identity.privateKey; }
    @Override protected Certificate getCertificate() { return identity.certificate; }
    @Override protected String getDeviceName() { return NAME; }

    static synchronized void forget(Context context) throws Exception {
        WirelessAdbIdentity.reset(context);
    }

    static synchronized void pairLocal(Context context, int port, String code) throws Exception {
        if (Build.VERSION.SDK_INT < 30 || port <= 1024 || port > 65535 || !validCode(code))
            throw new IOException("Invalid pairing request");
        WirelessAdbIdentity key = WirelessAdbIdentity.loadOrCreate(context);
        byte[] bytes = code.getBytes(StandardCharsets.US_ASCII);
        Thread worker = Thread.currentThread();
        try (IonPairingConnection pair = new IonPairingConnection(HOST, port, bytes,
                key.privateKey, key.certificate, NAME);
             WadbIoDeadline guard = new WadbIoDeadline(pair.cancellationSocket(), 10000, worker::isInterrupted)) {
            pair.start();
            guard.complete();
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    static synchronized String readLocal(Context context, int port) throws Exception {
        if (Build.VERSION.SDK_INT < 30 || port <= 1024 || port > 65535)
            throw new IOException("Invalid connection port");
        WirelessProbe manager = new WirelessProbe(context);
        try {
            if (!manager.connect(HOST, port)) throw new IOException("Connection refused");
            return manager.snapshot();
        } finally {
            boolean interrupted = Thread.interrupted();
            try { manager.disconnect(); }
            finally { if (interrupted) Thread.currentThread().interrupt(); }
        }
    }

    private String snapshot() throws Exception {
        // libadb 3.1.1 openStream can block. Close the underlying transport on timeout.
        java.lang.reflect.Field field = AdbConnection.class.getDeclaredField("mSocket");
        field.setAccessible(true);
        Socket socket = (Socket) field.get(getAdbConnection());
        if (socket == null) throw new IOException("No ADB socket");
        Thread worker = Thread.currentThread();
        try (WadbIoDeadline guard = new WadbIoDeadline(socket, 15000, worker::isInterrupted);
             AdbStream stream = openStream("shell:" + ProbeCommand.SCRIPT)) {
            byte[] buffer = new byte[4096];
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            while (!worker.isInterrupted()) {
                int ready = stream.available();
                if (ready <= 0) { Thread.sleep(20); continue; }
                int n = stream.read(buffer, 0, Math.min(buffer.length, ready));
                if (n <= 0 || bytes.size() + n > ProbeCommand.LIMIT) break;
                bytes.write(buffer, 0, n);
                if (buffer[n-1] == '\n') {
                    String raw = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
                    if (raw.trim().endsWith(ProbeCommand.END)) return raw;
                }
            }
            throw new IOException("Incomplete ADB response");
        }
    }
}
