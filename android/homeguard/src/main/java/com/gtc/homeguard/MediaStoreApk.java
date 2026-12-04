package com.gtc.homeguard;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * Copies the bundled APK into the public Downloads collection first, then installs from that
 * content:// URI. This is the same route a browser download uses, which operator installers accept
 * far more often than a private provider URI.
 */
final class MediaStoreApk {
    private MediaStoreApk() {
    }

    static Uri publish(Context context, File apk, String displayName) {
        if (Build.VERSION.SDK_INT < 29) return null;
        ContentResolver resolver = context.getContentResolver();
        Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        deleteOld(resolver, collection, displayName);

        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/GTC");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri item = null;
        try {
            item = resolver.insert(collection, values);
            if (item == null) return null;
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = resolver.openOutputStream(item)) {
                if (out == null) return null;
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(item, done, null, null);
            GtcLog.note(context, "media: published " + displayName + " (" + apk.length() + " bytes)");
            return item;
        } catch (Exception e) {
            GtcLog.note(context, "media: publish failed " + e);
            if (item != null) {
                try {
                    resolver.delete(item, null, null);
                } catch (Exception ignored) {
                }
            }
            return null;
        }
    }

    private static void deleteOld(ContentResolver resolver, Uri collection, String displayName) {
        try {
            String where = MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                    + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?";
            String[] args = {displayName, Environment.DIRECTORY_DOWNLOADS + "/GTC%".toLowerCase(Locale.ROOT)};
            resolver.delete(collection, where, args);
        } catch (Exception ignored) {
        }
    }
}
