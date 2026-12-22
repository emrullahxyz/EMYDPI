package io.github.emydpi;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.LinkedHashSet;
import java.util.Set;

import io.github.emydpi.TunnelService.State;

public final class MainActivity extends Activity {
    private static final int VPN = 7;
    private static final int MINT = 0xff60e3c3, WHITE = 0xfff2f6fa, GREY = 0xffa0b1c3;
    private static final String[] METHODS = {
        "Otomatik", "tlsrecmid", "splitsni", "tlsrec", "split2", "tlsrec2", "multi"
    };
    private final Set<String> selected = new LinkedHashSet<>();
    private LinearLayout cards;
    private Button edit;
    private SharedPreferences prefs;
    private TextView status, detail;
    private Spinner methods;
    private Button action;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("options", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            }
            return insets;
        });
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(22), dp(22), dp(24));
        scroll.addView(page);
        LinearLayout brand = row();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_logo);
        brand.addView(logo, dp(36), dp(36));
        TextView name = label("EMYDPI", 21, WHITE, true);
        name.setPadding(dp(10), 0, 0, 0);
        brand.addView(name, flexible());
        brand.addView(label("ANDROID   /   0.2", 11, GREY, true));
        page.addView(brand);
        status = label("", 30, WHITE, true);
        add(page, status, 32);
        detail = label("", 15, GREY, false);
        add(page, detail, 6);
        action = new Button(this);
        action.setAllCaps(false);
        action.setTextSize(17);
        action.setTypeface(Typeface.DEFAULT_BOLD);
        action.setOnClickListener(v -> toggle());
        add(page, action, 20);
        LinearLayout heading = row();
        heading.addView(label("UYGULAMALAR", 12, MINT, true), flexible());
        edit = new Button(this, null, android.R.attr.borderlessButtonStyle);
        edit.setText("Uygulama seç");
        edit.setTextColor(MINT);
        edit.setAllCaps(false);
        edit.setOnClickListener(v -> new AppPicker(this, selected).show(this::saveSelection));
        heading.addView(edit);
        add(page, heading, 18);
        cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        add(page, cards, 0);
        add(page, label("BAĞLANTI YÖNTEMİ", 12, MINT, true), 24);
        methods = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, METHODS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        methods.setAdapter(adapter);
        methods.setMinimumHeight(dp(50));
        methods.setSelection(prefs.getInt("method", 0));
        methods.setContentDescription("Bağlantı yöntemi");
        add(page, methods, 6);
        TextView privacy = label("Yalnızca seçtiğin uygulamaların trafiği bu cihazda işlenir. "
            + "VPN’in DNS sorguları HTTPS üzerinden Cloudflare’a, gerekirse Google’a gider. "
            + "IP adresin gizlenmez. Android diğer VPN bağlantısını kesebilir.", 14, GREY, false);
        privacy.setLineSpacing(dp(3), 1);
        add(page, privacy, 18);
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        TunnelService.listener = this::refresh;
        loadSelection();
        refresh();
    }

    @Override protected void onPause() {
        TunnelService.listener = null;
        prefs.edit().putInt("method", methods.getSelectedItemPosition()).apply();
        super.onPause();
    }

    private void loadSelection() {
        selected.clear();
        Set<String> stored = prefs.getStringSet("packages", null);
        if (stored == null) {
            // Migrate 0.1.0 switches once. Never re-enable a removed app.
            if (prefs.getBoolean("Discord", true)) selected.add(TunnelService.DISCORD);
            if (prefs.getBoolean("Roblox", true)) selected.add(TunnelService.ROBLOX);
        } else {
            selected.addAll(stored);
        }
        selected.removeIf(name -> {
            try {
                ApplicationInfo info = getPackageManager().getApplicationInfo(name, 0);
                return !info.enabled || info.uid == getApplicationInfo().uid;
            } catch (PackageManager.NameNotFoundException e) {
                return true;
            }
        });
        if (!selected.equals(stored)) prefs.edit().putStringSet("packages", selected).apply();
    }

    void saveSelection(Set<String> packages) {
        if (TunnelService.state != State.IDLE) return;
        prefs.edit().putStringSet("packages", packages).apply();
        TunnelService.error = null;
        loadSelection();
        refresh();
    }

    private void renderApps(boolean idle) {
        cards.removeAllViews();
        if (selected.isEmpty()) {
            add(cards, label("Henüz uygulama seçmedin.", 15, GREY, false), 8);
            return;
        }
        PackageManager pm = getPackageManager();
        boolean custom = false;
        for (String name : selected) {
            custom |= TunnelService.scope(name) == 4;
            LinearLayout item = row();
            item.setPadding(dp(14), dp(8), dp(8), dp(8));
            item.setBackground(panel(0xff17212c));
            ImageView icon = new ImageView(this);
            String title = name;
            try {
                ApplicationInfo info = pm.getApplicationInfo(name, 0);
                title = info.loadLabel(pm).toString();
                icon.setImageDrawable(info.loadIcon(pm));
            } catch (PackageManager.NameNotFoundException ignored) { }
            item.addView(icon, dp(32), dp(32));
            TextView text = label(title, 16, WHITE, false);
            text.setPadding(dp(12), 0, dp(4), 0);
            item.addView(text, flexible());
            Button remove = new Button(this, null, android.R.attr.borderlessButtonStyle);
            remove.setText("Çıkar");
            remove.setAllCaps(false);
            remove.setTextColor(0xffffacb9);
            remove.setContentDescription(title + " uygulamasını listeden çıkar");
            remove.setEnabled(idle);
            remove.setAlpha(idle ? 1f : 0.4f);
            remove.setOnClickListener(v -> {
                Set<String> remaining = new LinkedHashSet<>(selected);
                remaining.remove(name);
                saveSelection(remaining);
            });
            item.addView(remove);
            add(cards, item, 8);
        }
        if (custom) {
            add(cards, label("Ek uygulama seçildiği için bağlantı yöntemi seçili uygulamalardaki "
                    + "tüm görünür TLS alan adlarına uygulanır.", 13, GREY, false), 12);
        }
    }

    private void refresh() {
        State state = TunnelService.state;
        boolean idle = state == State.IDLE;
        boolean stopping = state == State.STOPPING;
        edit.setEnabled(idle);
        edit.setAlpha(idle ? 1f : 0.4f);
        methods.setEnabled(idle);
        renderApps(idle);
        status.setText(stopping ? "Durduruluyor…" : state == State.STARTING ? "Başlatılıyor…" :
                idle ? "Yerel VPN kapalı" : "Yerel VPN açık");
        status.setTextColor(state == State.RUNNING ? MINT : WHITE);
        detail.setText(stopping ? "Bağlantılar kapatılıyor." :
            TunnelService.error != null ? TunnelService.error :
            !idle ? "Uygulamaları değiştirmek için önce VPN’i durdur." :
            selected.isEmpty() ? "Başlatmak için en az bir uygulama seç." : "Bağlanmak için Android’in VPN izni gerekir.");
        action.setText(idle ? "Başlat" : stopping ? "Durduruluyor…" : "Durdur");
        action.setEnabled(!stopping && (!idle || !selected.isEmpty()));
        action.setAlpha(action.isEnabled() ? 1f : 0.45f);
        action.setBackground(panel(idle ? MINT : 0xff36222b));
        action.setTextColor(idle ? 0xff09241f : 0xffffacb9);
        action.setMinHeight(dp(56));
    }

    private void toggle() {
        if (TunnelService.state == State.STOPPING) return;
        if (TunnelService.state != State.IDLE) {
            startService(new Intent(this, TunnelService.class).setAction(TunnelService.STOP));
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 8);
            return;
        }
        try {
            Intent prompt = VpnService.prepare(this);
            if (prompt == null) connect();
            else startActivityForResult(prompt, VPN);
        } catch (ActivityNotFoundException | SecurityException e) {
            TunnelService.error = "Bu cihazda VPN izni alınamıyor.";
            refresh();
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        if (code == 8 && TunnelService.state == State.IDLE) toggle();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != VPN) return;
        if (result == RESULT_OK) connect();
        else TunnelService.error = "VPN izni verilmedi.";
    }

    private void connect() {
        if (TunnelService.state != State.IDLE) return;
        loadSelection();
        if (selected.isEmpty()) {
            refresh();
            return;
        }
        TunnelService.state = State.STARTING;
        TunnelService.error = null;
        try {
            startForegroundService(new Intent(this, TunnelService.class)
                .putExtra("packages", selected.toArray(new String[0]))
                .putExtra("method", methods.getSelectedItemPosition()));
        } catch (IllegalStateException | SecurityException e) {
            TunnelService.state = State.IDLE;
            TunnelService.error = "Android VPN hizmetini başlatamadı.";
        }
        refresh();
    }

    private int dp(int n) { return Math.round(getResources().getDisplayMetrics().density * n); }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout.LayoutParams flexible() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }

    private GradientDrawable panel(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(16));
        return bg;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
}
