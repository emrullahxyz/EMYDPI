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
    static final String[] PACKAGES = {"com.discord", "com.roblox.client"};
    static final String STOP = "io.github.emydpi.STOP";
    static final String CHANNEL = "tunnel";
    static volatile boolean running;
    static boolean pending;
    static volatile String error;
    static Runnable listener;

    private static native boolean startEngine(int fd, int mask, int strategy);
    private static native boolean alive();
    private static native void stopEngine();

    private final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean stopping;
    private boolean started;

    private void notifyUI() {
        if (listener != null) listener.run();
    }

    private Notification notification(int mask) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Yerel VPN",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, TunnelService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        String apps = mask == 3 ? "Discord ve Roblox" : mask == 1 ? "Discord" : "Roblox";
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_status).setContentTitle("EMYDPI • Yerel VPN")
                .setContentText(apps).setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Durdur", stop).build()).build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || STOP.equals(intent.getAction())) {
            finish(null);
            return START_NOT_STICKY;
        }
        if (started || stopping) return START_NOT_STICKY;
        int mask = intent.getIntExtra("mask", 0);
        int method = intent.getIntExtra("method", 0);
        if (mask < 1 || mask > 3 || prepare(this) != null) {
            finish("VPN izni ve uygulama seçimini kontrol et.");
            return START_NOT_STICKY;
        }
        started = true;
        error = null;
        startForeground(1, notification(mask));
        worker.execute(() -> openTunnel(mask, method));
        return START_NOT_STICKY;
    }

    private void openTunnel(int mask, int method) {
        try {
            System.loadLibrary("emydpi");
            Builder builder = new Builder().setSession("EMYDPI").setMtu(1500)
                    .addAddress("10.71.0.1", 32).addRoute("0.0.0.0", 0)
                    .addAddress("fd71:1::1", 128).addRoute("::", 0)
                    .addDnsServer("10.71.0.2");
            // Never establish a tunnel with an empty allowlist. Android
            // would route every application through this VPN.
            for (int i = 0; i < PACKAGES.length; i++) {
                if ((mask & (1 << i)) != 0) builder.addAllowedApplication(PACKAGES[i]);
            }
            try (ParcelFileDescriptor tun = builder.establish()) {
                if (tun == null || !startEngine(tun.getFd(), mask, method)) {
                    throw new IOException("TUN unavailable");
                }
            }
            main.post(() -> {
                if (stopping) return;
                running = true;
                pending = false;
                notifyUI();
                main.postDelayed(check, 3000);
            });
        } catch (Exception | LinkageError e) {
            main.post(() -> finish("VPN başlatılamadı. Uygulamaları ve VPN iznini kontrol et."));
        }
    }

    private final Runnable check = new Runnable() {
        @Override public void run() {
            if (stopping) return;
            if (alive()) main.postDelayed(this, 3000);
            else finish("VPN bağlantısı kesildi.");
        }
    };

    @Override public void onRevoke() {
        main.post(() -> finish("VPN izni geri alındı."));
    }

    private void finish(String message) {
        if (stopping) return;
        stopping = true;
        error = message;
        stopSelf();
    }

    @Override public void onDestroy() {
        stopping = true;
        main.removeCallbacks(check);
        if (started) {
            worker.execute(() -> {
                try { stopEngine(); } catch (LinkageError ignored) { }
            });
        }
        running = false;
        pending = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        notifyUI();
        super.onDestroy();
    }
}
