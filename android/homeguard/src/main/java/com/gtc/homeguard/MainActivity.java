package com.gtc.homeguard;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        status = findViewById(R.id.status);

        Button enable = findViewById(R.id.enable);
        enable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        Button open = findViewById(R.id.openGtc);
        open.setOnClickListener(v -> {
            Intent intent = getPackageManager().getLaunchIntentForPackage("com.gtc.launcherx");
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(intent);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        status.setText(isServiceEnabled() ? "Status: AKTIF ✓" : "Status: belum aktif");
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
