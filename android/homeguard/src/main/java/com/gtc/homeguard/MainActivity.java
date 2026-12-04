package com.gtc.homeguard;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private TextView status;
    private TextView detail;
    private TextView logView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        status = findViewById(R.id.status);
        detail = findViewById(R.id.detail);
        logView = findViewById(R.id.log);

        Button enable = findViewById(R.id.enable);
        enable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        Button test = findViewById(R.id.test);
        test.setOnClickListener(v -> openGtc());

        Button install = findViewById(R.id.installGtc);
        install.setOnClickListener(v -> installBundledGtc());

        Button open = findViewById(R.id.openGtc);
        open.setOnClickListener(v -> openGtc());
    }

    /**
     * Installs the GTC Launcher APK that ships inside this app, so the box does not need ADB or a
     * browser. The first time, Android asks to allow installs from this app; we send the user there.
     */
    private void installBundledGtc() {
        if (canInstallPackages()) {
            launchInstaller();
            return;
        }
        Toast.makeText(this, "Izinkan dulu: Install unknown apps → GTC Home Guard", Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
        }
    }

    private boolean canInstallPackages() {
        if (android.os.Build.VERSION.SDK_INT < 26) return true;
        return getPackageManager().canRequestPackageInstalls();
    }

    private void launchInstaller() {
        Toast.makeText(this, "Menyiapkan GTC Launcher...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            final File apk = BundledApk.ensure(this);
            runOnUiThread(() -> {
                if (apk == null) {
                    Toast.makeText(this, "APK GTC tidak ditemukan di dalam app", Toast.LENGTH_LONG).show();
                    return;
                }
                Uri uri = ApkProvider.uriFor(getPackageName());
                Intent intent = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    startActivity(intent);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(this, "Installer sistem tidak bisa dibuka", Toast.LENGTH_LONG).show();
                }
            });
        }, "apk-copy").start();
    }

    private void openGtc() {
        String target = GuardService.target != null ? GuardService.target : installedTarget();
        if (target == null) return;
        Intent intent = getPackageManager().getLaunchIntentForPackage(target);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void refresh() {
        boolean enabled = isServiceEnabled();
        status.setText(enabled
                ? (GuardService.connected ? "Status: AKTIF ✓ (service jalan)" : "Status: aktif, service belum jalan")
                : "Status: belum aktif");
        String target = GuardService.target != null ? GuardService.target : installedTarget();
        detail.setText("GTC Launcher: " + (target == null
                        ? "BELUM terinstall — tekan \"Install GTC Launcher\" di bawah"
                        : target)
                + "\nTerakhir terdeteksi: " + GuardService.lastEvent
                + "\nJumlah GTC dibawa ke depan: " + GuardService.launches);
        logView.setText(readLog());
    }

    private String installedTarget() {
        for (String pkg : GuardService.TARGETS) {
            if (getPackageManager().getLaunchIntentForPackage(pkg) != null) return pkg;
        }
        return null;
    }

    private String readLog() {
        List<String> lines = new ArrayList<>();
        File dir = getExternalFilesDir(null);
        File log = new File(dir == null ? getFilesDir() : dir, "guard.log");
        if (log.isFile()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(log))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    lines.add(line);
                    if (lines.size() > 14) lines.remove(0);
                }
            } catch (Exception ignored) {
            }
        }
        return lines.isEmpty() ? "Belum ada log." : TextUtils.join("\n", lines);
    }

    private boolean isServiceEnabled() {
        ComponentName service = new ComponentName(this, GuardService.class);
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        String needle = service.flattenToString();
        String shortNeedle = service.flattenToShortString();
        for (String part : enabled.split(":")) {
            if (part.equalsIgnoreCase(needle) || part.equalsIgnoreCase(shortNeedle)) return true;
        }
        return false;
    }
}
