package com.gtc.homeguard;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

import android.content.Context;

/** Copies the GTC Launcher APK that ships inside Home Guard to a readable file. */
final class BundledApk {
    private BundledApk() {
    }

    static void reset(Context context) {
        File target = ApkProvider.apkFile(context);
        if (target != null && target.isFile()) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
        }
    }

    static File ensure(Context context) {        File target = ApkProvider.apkFile(context);
        if (target == null) return null;
        try (InputStream in = context.getAssets().open(ApkProvider.APK_NAME)) {
            long assetSize = in.available();
            if (target.isFile() && target.length() > 1024 && target.length() == assetSize) return target;
            try (FileOutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            }
            return target;
        } catch (Exception e) {
            return target.isFile() ? target : null;
        }
    }
}
