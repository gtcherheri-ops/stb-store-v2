package com.gtc.homeguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Receives the result of a PackageInstaller session so the user sees whether GTC installed. */
public class InstallResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (status == PackageInstaller.STATUS_SUCCESS) {
            GtcLog.note(context, "install result: SUCCESS");
            Toast.makeText(context, "GTC Launcher terpasang ✓", Toast.LENGTH_LONG).show();
        } else {
            GtcLog.note(context, "install result: FAILED status=" + status + " msg=" + message);
            Toast.makeText(context, "Install gagal: " + status, Toast.LENGTH_LONG).show();
        }
    }
}
