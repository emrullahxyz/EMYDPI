package io.github.emydpi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TunnelService extends VpnService {
    static final String DISCORD = "com.discord", ROBLOX = "com.roblox.client";
    static final String STOP = "io.github.emydpi.STOP";
    private static final String CHANNEL = "tunnel";
    enum State { IDLE, STARTING, RUNNING, STOPPING }

    // Only the main thread changes the UI state. All native lifecycle calls
    // are serialized, including a stop requested during establish().
    static volatile State state = State.IDLE;
    static String error;
    static Runnable listener;
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean stopping;
    private boolean started;
    private boolean destroyed;

    private static native boolean startEngine(int fd, int mask, int strategy);
    private static native boolean alive();
    private static native void stopEngine();

    private void setState(State next) {
        state = next;
        if (listener != null) listener.run();
    }

    private Notification notification(int count) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Yerel VPN",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, TunnelService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_status).setContentTitle("EMYDPI • Yerel VPN")
                .setContentText(count + " uygulama seçili").setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Durdur", stop).build()).build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || STOP.equals(intent.getAction())) {
            finish(null);
            return START_NOT_STICKY;
        }
        if (started || stopping) return START_NOT_STICKY;
        String[] packages = intent.getStringArrayExtra("packages");
        int method = intent.getIntExtra("method", 0);
        if (packages == null || packages.length == 0 || prepare(this) != null) {
            finish("VPN izni ve uygulama seçimini kontrol et.");
            return START_NOT_STICKY;
        }
        started = true;
        error = null;
        startForeground(1, notification(packages.length));
        setState(State.STARTING);
        worker.execute(() -> openTunnel(packages, method));
        return START_NOT_STICKY;
    }

    static int scope(String name) {
        if (DISCORD.equals(name)) return 1;
        if (ROBLOX.equals(name)) return 2;
        return 4;
    }

    private void openTunnel(String[] packages, int method) {
        try {
            System.loadLibrary("emydpi");
            Builder builder = new Builder().setSession("EMYDPI").setMtu(1500)
                    .addAddress("10.71.0.1", 32).addRoute("0.0.0.0", 0)
                    .addAddress("fd71:1::1", 128).addRoute("::", 0)
                    .addDnsServer("10.71.0.2");
            // Android treats an empty allowlist as all apps. Fail closed if
            // a selected package has disappeared or includes our own UID.
            int mask = 0;
            for (String name : packages) {
                if (getPackageManager().getApplicationInfo(name, 0).uid == getApplicationInfo().uid) {
                    throw new IllegalArgumentException("VPN cannot route itself");
                }
                builder.addAllowedApplication(name);
                mask |= scope(name);
            }
            if (mask == 0) throw new IllegalArgumentException("Empty selection");
            if (stopping) return;
            try (ParcelFileDescriptor tun = builder.establish()) {
                if (stopping) return;
                if (tun == null || !startEngine(tun.getFd(), mask, method)) {
                    throw new IOException("TUN unavailable");
                }
            }
            main.post(() -> {
                if (stopping) return;
                setState(State.RUNNING);
                main.postDelayed(check, 3000);
            });
        } catch (Exception | LinkageError e) {
            main.post(() -> {
                if (!stopping && started) finish("VPN başlatılamadı. Uygulamaları ve VPN iznini kontrol et.");
            });
        }
    }

    private final Runnable check = new Runnable() {
        @Override public void run() {
            if (stopping || !started) return;
            if (alive()) main.postDelayed(this, 3000);
            else finish("VPN bağlantısı kesildi.");
        }
    };

    @Override public void onRevoke() {
        main.post(() -> {
            if (started && !stopping) finish("VPN izni geri alındı.");
        });
    }

    // VpnService can remain bound to Android after stopSelf(). The duplicated
    // TUN fd must be released first, without waiting for onDestroy().
    private void finish(String message) {
        if (stopping) return;
        stopping = true;
        main.removeCallbacks(check);
        error = message;
        setState(State.STOPPING);
        worker.execute(() -> {
            try { stopEngine(); } catch (LinkageError ignored) { }
            main.post(this::stopped);
        });
    }

    private void stopped() {
        started = false;
        if (!destroyed) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
        stopping = false;
        setState(State.IDLE);
    }

    @Override public void onDestroy() {
        destroyed = true;
        if (started) finish(null);
        super.onDestroy();
    }
}
