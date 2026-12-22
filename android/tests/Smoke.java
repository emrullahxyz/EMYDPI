package io.github.emydpi;

import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.net.VpnService;
import android.os.Bundle;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

// Run only on an isolated test emulator. Never prepares or establishes a VPN.
public final class Smoke extends Instrumentation {
    private MainActivity activity;
    private Button action;
    private AlertDialog picker;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    private void ui(Runnable task) {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnMainSync(() -> {
            try { task.run(); }
            catch (Throwable t) { failure.set(t); }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private void await(BooleanSupplier condition, String reason) {
        long until = SystemClock.elapsedRealtime() + 30000;
        boolean[] ok = {false};
        while (SystemClock.elapsedRealtime() < until) {
            ui(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            SystemClock.sleep(200);
        }
        throw new AssertionError(reason);
    }

    private static <T> T find(View root, Class<T> type, String text) {
        if (type.isInstance(root) && (text == null || text.contentEquals(((Button)root).getText()))) {
            return type.cast(root);
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)root;
            for (int i = 0; i < group.getChildCount(); i++) {
                T result = find(group.getChildAt(i), type, text);
                if (result != null) return result;
            }
        }
        return null;
    }

    private void selection(SharedPreferences prefs) {
        ui(() -> {
            activity.saveSelection(Collections.emptySet());
            action = find(activity.getWindow().getDecorView(), Button.class, "Başlat");
            check(!action.isEnabled(), "empty list enabled");
            picker = new AppPicker(activity, Collections.emptySet()).show(activity::saveSelection);
        });
        await(() -> picker.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled(), "picker load");
        ui(() -> {
            View view = picker.getWindow().getDecorView();
            EditText search = find(view, EditText.class, null);
            ListView list = find(view, ListView.class, null);
            search.setText("io.github.emydpi");
            check(list.getCount() == 0, "VPN app visible");
            search.setText("org.example.emyfixture");
            check(list.getCount() == 1, "missing fixture");
            list.performItemClick(list.getAdapter().getView(0, null, list), 0, 0);
            search.setText("no.such.package");
            picker.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
        waitForIdleSync();
        ui(() -> {
            check(action.isEnabled(), "selection not applied");
            check(prefs.getStringSet("packages", Collections.emptySet()).size() == 1, "selection not saved");
            find(activity.getWindow().getDecorView(), Button.class, "Çıkar").performClick();
            check(!action.isEnabled(), "empty list after removal");
            check(prefs.getStringSet("packages", null).isEmpty(), "removal not saved");
        });
    }

    private void boundStop(Context context) throws Exception {
        // Keep a binding alive so stopService()/onDestroy() alone cannot pass.
        CountDownLatch connected = new CountDownLatch(1);
        ServiceConnection binding = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) { connected.countDown(); }
            @Override public void onServiceDisconnected(ComponentName name) { }
        };
        Intent service = new Intent(context, TunnelService.class).setAction(VpnService.SERVICE_INTERFACE);
        check(context.bindService(service, binding, Context.BIND_AUTO_CREATE), "bind");
        try {
            check(connected.await(30, TimeUnit.SECONDS), "bind timeout");
            System.loadLibrary("emydpi");
            Method start = TunnelService.class.getDeclaredMethod("startEngine", int.class, int.class, int.class);
            Method alive = TunnelService.class.getDeclaredMethod("alive");
            start.setAccessible(true);
            alive.setAccessible(true);
            for (TunnelService.State state : new TunnelService.State[]{
                    TunnelService.State.RUNNING, TunnelService.State.STARTING}) {
                ParcelFileDescriptor[] pair = ParcelFileDescriptor.createSocketPair();
                try (ParcelFileDescriptor peer = pair[1]) {
                    try (ParcelFileDescriptor tun = pair[0]) {
                        check((boolean)start.invoke(null, tun.getFd(), 4, 0), "start engine");
                    }
                    ui(() -> {
                        TunnelService.state = state;
                        TunnelService.listener.run();
                        check(action.isEnabled() && "Durdur".contentEquals(action.getText()), "no stop button");
                        action.performClick();
                    });
                    await(() -> TunnelService.state == TunnelService.State.IDLE, "stop timeout");
                    check(!(boolean)alive.invoke(null), "engine still running");
                    ui(() -> check("Başlat".contentEquals(action.getText()), "button did not reset"));
                }
            }
        } finally {
            context.unbindService(binding);
        }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context c = getTargetContext();
            SharedPreferences prefs = c.getSharedPreferences("options", Context.MODE_PRIVATE);
            activity = (MainActivity) startActivitySync(new Intent(c, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            selection(prefs);
            result.putString("selection", "add, filter, save and remove passed");
            boundStop(c);
            result.putString("stop", "stopped running and starting engine while bound");
            finish(-1, result);
        } catch (Throwable t) {
            result.putString("error", android.util.Log.getStackTraceString(t));
            finish(0, result);
        }
    }
}
