package com.gtc.homeguard;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final String LAUNCHER_ASSET = "gtc_launcher.apk";
    private static final String LAUNCHER_APK_NAME = "GTC-Launcher-A6-v2.0.7-nohome.apk";
    private static final String LAUNCHER_SHA256 =
            "61d03b7d4b53ef5e413dc707abe7d057b82624d710f9885c4a3dd02292d43f0f";
    private static final String LAUNCHER_PACKAGE = "com.gtc.launcherx6";

    private static final String LITE_ASSET = "home_lite.apk";
    private static final String LITE_APK_NAME = "GTC-Home-Lite-v1.1.apk";
    private static final String LITE_SHA256 =
            "5190e0b2d7cb36f3dbf403fea83324ee4484e8f144ecec18ab5fcc976223cce6";
    private static final String LITE_PACKAGE = "com.gtc.homelite";

    private static volatile String apkInfo = "-";

    private TextView status;
    private TextView detail;
    private TextView installState;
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
        installState = findViewById(R.id.installState);
        logView = findViewById(R.id.log);
        GtcLog.note(this, "start on Android " + Build.VERSION.RELEASE + " API " + Build.VERSION.SDK_INT
                + " (" + Build.MANUFACTURER + " " + Build.MODEL + ")");

        Button launcher = findViewById(R.id.installGtc);
        launcher.setOnClickListener(v -> install("launcher", LAUNCHER_ASSET, LAUNCHER_APK_NAME,
                LAUNCHER_SHA256, LAUNCHER_PACKAGE));

        Button lite = findViewById(R.id.installLite);
        lite.setOnClickListener(v -> install("lite", LITE_ASSET, LITE_APK_NAME,
                LITE_SHA256, LITE_PACKAGE));

        Button enable = findViewById(R.id.enable);
        enable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        Button test = findViewById(R.id.test);
        test.setOnClickListener(v -> openGtc());

        Button open = findViewById(R.id.openGtc);
        open.setOnClickListener(v -> openGtc());
    }

    /**
     * Installs an APK that ships inside this app. Tries the public Downloads route first (same as a
     * browser download), then a private content provider, then a PackageInstaller session.
     */
    private void install(String tag, String asset, String displayName, String expectedSha, String pkg) {
        GtcLog.note(this, "install[" + tag + "]: button pressed");
        if (packageInstalled(pkg)) {
            GtcLog.note(this, "install[" + tag + "]: already installed, opening");
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(intent);
            }
            return;
        }
        GtcLog.note(this, "install[" + tag + "]: canRequestPackageInstalls=" + canInstallPackages()
                + " targetSdk=" + getApplicationInfo().targetSdkVersion);
        Toast.makeText(this, "Menyiapkan " + displayName + "...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            File apk = BundledApk.ensure(this, asset);
            String hash = ApkHash.of(apk);
            boolean intact = expectedSha.equals(hash);
            if (!intact) {
                GtcLog.note(this, "install[" + tag + "]: hash mismatch, recopying");
                BundledApk.reset(this, asset);
                apk = BundledApk.ensure(this, asset);
                hash = ApkHash.of(apk);
                intact = expectedSha.equals(hash);
            }
            final File ready = apk;
            final String finalHash = hash;
            final boolean finalIntact = intact;
            runOnUiThread(() -> {
                if (ready == null) {
                    GtcLog.note(this, "install[" + tag + "]: APK missing in assets");
                    Toast.makeText(this, "APK tidak ada di dalam app", Toast.LENGTH_LONG).show();
                    return;
                }
                apkInfo = tag + " " + ready.length() + " B " + shortHash(finalHash)
                        + (finalIntact ? " ✓" : " ✗");
                GtcLog.note(this, "install[" + tag + "]: apk ready " + ready.length()
                        + " bytes sha256=" + finalHash + " match=" + finalIntact);
                if (!finalIntact) {
                    Toast.makeText(this, "APK bundel rusak saat disalin", Toast.LENGTH_LONG).show();
                    return;
                }
                launchInstall(ready, displayName, pkg);
            });
        }, "apk-copy").start();
    }

    private void launchInstall(File apk, String displayName, String pkg) {
        Uri media = MediaStoreApk.publish(this, apk, displayName);
        if (media != null && startInstallerIntent(media, "downloads")) return;
        if (startInstallerIntent(ApkProvider.uriFor(getPackageName(), apk.getName()), "provider")) return;
        startInstallerSession(apk, pkg);
    }

    private static String shortHash(String hash) {
        return hash == null ? "?" : hash.substring(0, Math.min(10, hash.length()));
    }

    private boolean startInstallerIntent(Uri uri, String via) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
            GtcLog.note(this, "install: installer opened via " + via + " " + uri);
            return true;
        } catch (ActivityNotFoundException e) {
            GtcLog.note(this, "install: no installer activity via " + via);
        } catch (SecurityException e) {
            GtcLog.note(this, "install: blocked by policy via " + via + " " + e);
            openUnknownSourcesSettings();
            return true;
        } catch (Exception e) {
            GtcLog.note(this, "install: VIEW failed via " + via + " " + e);
        }
        return false;
    }

    private void openUnknownSourcesSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private void startInstallerSession(File apk, String pkg) {
        try {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params =
                    new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(pkg);
            int id = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(id)) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("apk", 0, apk.length())) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                    session.fsync(out);
                }
                Intent result = new Intent(this, InstallResultReceiver.class);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
                PendingIntent pending = PendingIntent.getBroadcast(this, id, result, flags);
                session.commit(pending.getIntentSender());
                GtcLog.note(this, "install: session " + id + " committed");
            }
        } catch (Exception e) {
            GtcLog.note(this, "install: session failed " + e);
            Toast.makeText(this, "Installer sistem menolak: " + e.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private boolean packageInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void openGtc() {
        String target = resolveTarget();
        if (target == null) {
            Toast.makeText(this, "Belum ada launcher GTC terinstall", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = getPackageManager().getLaunchIntentForPackage(target);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
        }
    }

    private String resolveTarget() {
        for (String pkg : GuardService.TARGETS) {
            if (getPackageManager().getLaunchIntentForPackage(pkg) != null) return pkg;
        }
        return null;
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
                : "Status: Home Guard belum aktif");

        String target = resolveTarget();
        installState.setText(target != null
                ? "Launcher GTC: terinstall (" + target + ")"
                : "Launcher GTC: BELUM terinstall — tekan tombol 1 atau 2");
        installState.setTextColor(target != null ? 0xFF4FD1FF : 0xFFFFC24B);

        detail.setText("Home Guard v" + versionName() + " • Android " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nAPK terakhir: " + apkInfo
                + "\nTerakhir terdeteksi: " + GuardService.lastEvent
                + "\nJumlah GTC dibawa ke depan: " + GuardService.launches);
        logView.setText(GtcLog.read(this, 16));
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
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

    private boolean canInstallPackages() {
        if (Build.VERSION.SDK_INT < 26) return true;
        return getPackageManager().canRequestPackageInstalls();
    }
}
