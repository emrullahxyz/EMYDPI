package io.github.emydpi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

final class AppPicker extends BaseAdapter {
    private static final class Entry {
        final String name, label;
        Entry(String name, String label) {
            this.name = name;
            this.label = label;
        }
    }

    private final Activity owner;
    private final Set<String> checked;
    private final ArrayList<Entry> entries = new ArrayList<>(), visible = new ArrayList<>();

    AppPicker(Activity owner, Set<String> selected) {
        this.owner = owner;
        checked = new HashSet<>(selected);
    }

    // Only launcher apps plus previously selected packages are presented.
    // No QUERY_ALL_PACKAGES permission and no inventory sent to a server.
    private ArrayList<Entry> load() {
        PackageManager pm = owner.getPackageManager();
        Set<String> packages = new HashSet<>(checked);
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo result : pm.queryIntentActivities(intent, 0)) {
            packages.add(result.activityInfo.packageName);
        }
        packages.add(TunnelService.DISCORD);
        packages.add(TunnelService.ROBLOX);
        ArrayList<Entry> apps = new ArrayList<>();
        for (String name : packages) {
            try {
                ApplicationInfo info = pm.getApplicationInfo(name, 0);
                if (!info.enabled || info.uid == owner.getApplicationInfo().uid) continue;
                apps.add(new Entry(name, info.loadLabel(pm).toString()));
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        Collator collator = Collator.getInstance(new Locale("tr"));
        apps.sort((a, b) -> {
            int order = Boolean.compare(checked.contains(b.name), checked.contains(a.name));
            return order != 0 ? order : collator.compare(a.label, b.label);
        });
        return apps;
    }

    private void filter(String query) {
        String term = query.trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for (Entry entry : entries) {
            if (entry.label.toLowerCase(Locale.ROOT).contains(term)
                    || entry.name.toLowerCase(Locale.ROOT).contains(term)) visible.add(entry);
        }
        notifyDataSetChanged();
    }

    AlertDialog show(Consumer<Set<String>> save) {
        LinearLayout body = new LinearLayout(owner);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * owner.getResources().getDisplayMetrics().density);
        body.setPadding(pad, 0, pad, 0);
        EditText search = new EditText(owner);
        search.setHint("Uygulama veya paket adı ara");
        search.setSingleLine(true);
        body.addView(search, -1, -2);
        TextView empty = new TextView(owner);
        empty.setText("Uygulamalar yükleniyor…");
        empty.setPadding(pad, pad, pad, pad);
        body.addView(empty);
        ListView list = new ListView(owner);
        list.setEmptyView(empty);
        list.setAdapter(this);
        body.addView(list, -1, 22 * pad);
        AlertDialog dialog = new AlertDialog.Builder(owner).setTitle("Uygulama seç")
                .setView(body).setNegativeButton("Vazgeç", null)
                .setPositiveButton("Kaydet", (d, i) -> save.accept(new HashSet<>(checked)))
                .create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            String name = getItem(position).name;
            if (!checked.remove(name)) checked.add(name);
            notifyDataSetChanged();
            dialog.setTitle("Uygulama seç (" + checked.size() + ")");
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void afterTextChanged(Editable s) { filter(s.toString()); }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        new Thread(() -> {
            ArrayList<Entry> loaded = load();
            owner.runOnUiThread(() -> {
                if (!dialog.isShowing() || owner.isDestroyed()) return;
                entries.addAll(loaded);
                empty.setText("Eşleşen uygulama yok.");
                filter(search.getText().toString());
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            });
        }, "AppPicker").start();
        return dialog;
    }

    @Override public int getCount() { return visible.size(); }
    @Override public Entry getItem(int position) { return visible.get(position); }
    @Override public long getItemId(int position) { return position; }
    @Override public View getView(int position, View recycled, ViewGroup parent) {
        Entry app = getItem(position);
        CheckBox box = recycled == null ? new CheckBox(owner) : (CheckBox) recycled;
        box.setClickable(false);
        box.setFocusable(false);
        box.setPadding(16, 18, 0, 18);
        box.setText(app.label + "\n" + app.name);
        box.setTextSize(14);
        box.setChecked(checked.contains(app.name));
        return box;
    }
}
