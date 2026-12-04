package com.gtc.homelite;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Minimal GTC home screen. Small APK on purpose: some operator boxes refuse large APKs, and this
 * gives the box a GTC-branded home that can be installed without ADB or root.
 */
public class HomeActivity extends Activity {
    private final List<AppEntry> apps = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock;
    private TextView sub;
    private GridView grid;
    private AppAdapter adapter;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateClock();
            handler.postDelayed(this, 20000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);
        clock = findViewById(R.id.clock);
        sub = findViewById(R.id.sub);
        grid = findViewById(R.id.grid);
        adapter = new AppAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> open(apps.get(position)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadApps();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void updateClock() {
        Date now = new Date();
        clock.setText(new SimpleDateFormat("HH:mm", Locale.US).format(now));
        sub.setText(new SimpleDateFormat("EEEE, d MMM yyyy", new Locale("id", "ID")).format(now));
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Map<String, AppEntry> byPackage = new LinkedHashMap<>();
        addApps(pm, byPackage, Intent.CATEGORY_LAUNCHER);
        addApps(pm, byPackage, Intent.CATEGORY_LEANBACK_LAUNCHER);
        apps.clear();
        apps.addAll(byPackage.values());
        Collections.sort(apps, (a, b) -> a.label.compareToIgnoreCase(b.label));
        adapter.notifyDataSetChanged();
    }

    private void addApps(PackageManager pm, Map<String, AppEntry> out, String category) {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
        List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
        if (list == null) return;
        for (ResolveInfo info : list) {
            if (info.activityInfo == null) continue;
            String pkg = info.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || out.containsKey(pkg)) continue;
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) continue;
            AppEntry entry = new AppEntry();
            entry.label = String.valueOf(info.loadLabel(pm));
            entry.icon = info.loadIcon(pm);
            entry.intent = launch;
            out.put(pkg, entry);
        }
    }

    private void open(AppEntry entry) {
        try {
            entry.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(entry.intent);
        } catch (Exception ignored) {
        }
    }

    private static final class AppEntry {
        String label;
        Drawable icon;
        Intent intent;
    }

    private final class AppAdapter extends BaseAdapter {
        private final LayoutInflater inflater = LayoutInflater.from(HomeActivity.this);

        @Override public int getCount() {
            return apps.size();
        }

        @Override public Object getItem(int position) {
            return apps.get(position);
        }

        @Override public long getItemId(int position) {
            return position;
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView != null ? convertView : inflater.inflate(R.layout.item_app, parent, false);
            AppEntry entry = apps.get(position);
            ImageView icon = view.findViewById(R.id.icon);
            TextView label = view.findViewById(R.id.label);
            icon.setImageDrawable(entry.icon);
            label.setText(entry.label);
            return view;
        }
    }
}
