package com.gtc.homeguard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serves an APK from the app cache to the system package installer.
 * A content:// URI is required on Android 7+; a file:// URI would be rejected.
 */
public class ApkProvider extends ContentProvider {
    static final String AUTHORITY_SUFFIX = ".apk";
    private static final String MIME = "application/vnd.android.package-archive";

    static Uri uriFor(String packageName, String fileName) {
        return new Uri.Builder()
                .scheme("content")
                .authority(packageName + AUTHORITY_SUFFIX)
                .appendPath(fileName)
                .build();
    }

    static File dir(android.content.Context context) {
        File dir = new File(context.getCacheDir(), "apk");
        if (!dir.isDirectory() && !dir.mkdirs()) return null;
        return dir;
    }

    private File fileFor(Uri uri) {
        String name = uri.getLastPathSegment();
        File dir = dir(getContext());
        if (dir == null || name == null) return null;
        return new File(dir, name);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File file = fileFor(uri);
        if (file == null || !file.isFile()) throw new FileNotFoundException("apk missing");
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return MIME;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                        String sortOrder) {
        File file = fileFor(uri);
        String name = uri.getLastPathSegment();
        long size = file != null && file.isFile() ? file.length() : 0L;
        String[] columns = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        Object[] row = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) {
            if (OpenableColumns.SIZE.equals(columns[i])) row[i] = size;
            else row[i] = name;
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
