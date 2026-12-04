package com.gtc.homeguard;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Small shared log so the screen shows what happened during install and home takeover. */
final class GtcLog {
    private static final String TAG = "GtcHomeGuard";
    private static final long MAX_BYTES = 64 * 1024;

    private GtcLog() {
    }

    static void note(Context context, String message) {
        Log.i(TAG, message);
        if (context == null) return;
        try {
            File dir = context.getExternalFilesDir(null);
            if (dir == null) dir = context.getFilesDir();
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            File log = new File(dir, "guard.log");
            String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date())
                    + "  " + message + "\n";
            try (FileWriter writer = new FileWriter(log, true)) {
                writer.write(line);
            }
            if (log.length() > MAX_BYTES) log.delete();
        } catch (Exception ignored) {
        }
    }

    static String read(Context context, int maxLines) {
        File dir = context.getExternalFilesDir(null);
        File log = new File(dir == null ? context.getFilesDir() : dir, "guard.log");
        if (!log.isFile()) return "Belum ada log.";
        StringBuilder out = new StringBuilder();
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.FileReader(log))) {
            String line;
            java.util.List<String> lines = new java.util.ArrayList<>();
            while ((line = reader.readLine()) != null) {
                lines.add(line);
                if (lines.size() > maxLines) lines.remove(0);
            }
            for (String l : lines) out.append(l).append('\n');
        } catch (Exception ignored) {
        }
        return out.length() == 0 ? "Belum ada log." : out.toString();
    }
}
