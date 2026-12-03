package com.gtc.launcherx;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class LauncherActivity extends Activity {
  private static final String STORE_PACKAGE = "com.stbstore.client";
  private static final String PREFS_NAME = "launcherx";
  private static final String PREF_HINT = "hintShown";

  private GridView grid;
  private final List<AppInfo> apps = new ArrayList<>();

  private static final class AppInfo {
    final String label;
    final String packageName;
    final String className;

    AppInfo(String label, String packageName, String className) {
      this.label = label;
      this.packageName = packageName;
      this.className = className;
    }
  }

  private static final class Holder {
    final ImageView icon;
    final TextView label;

    Holder(ImageView icon, TextView label) {
      this.icon = icon;
      this.label = label;
    }
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(buildUi());
    showHintOnce();
  }

  @Override
  protected void onResume() {
    super.onResume();
    loadApps();
  }

  private View buildUi() {
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Color.parseColor("#0B1026"));
    root.setPadding(dp(20), dp(18), dp(20), dp(18));

    LinearLayout header = new LinearLayout(this);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);

    ImageView logo = new ImageView(this);
    logo.setImageResource(R.mipmap.ic_launcher);
    logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
    header.addView(logo, new LinearLayout.LayoutParams(dp(56), dp(56)));

    LinearLayout titleBox = new LinearLayout(this);
    titleBox.setOrientation(LinearLayout.VERTICAL);

    TextView title = new TextView(this);
    title.setText(R.string.brand);
    title.setTextColor(Color.WHITE);
    title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
    title.setTypeface(null, Typeface.BOLD);
    titleBox.addView(title, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    ));

    TextView subtitle = new TextView(this);
    subtitle.setText(R.string.tagline);
    subtitle.setTextColor(Color.parseColor("#C7D2FE"));
    subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    titleBox.addView(subtitle, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    ));

    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    titleParams.setMargins(dp(12), 0, dp(12), 0);
    header.addView(titleBox, titleParams);

    Button storeButton = new Button(this);
    storeButton.setText(R.string.open_store);
    storeButton.setTextColor(Color.parseColor("#0B1026"));
    storeButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
    storeButton.setAllCaps(false);
    storeButton.setMinWidth(dp(130));
    storeButton.setBackgroundColor(Color.parseColor("#22D3EE"));
    storeButton.setOnClickListener(v -> openStore());
    header.addView(storeButton, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    ));

    Button homeButton = new Button(this);
    homeButton.setText(R.string.home_settings);
    homeButton.setTextColor(Color.parseColor("#0B1026"));
    homeButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
    homeButton.setAllCaps(false);
    homeButton.setMinWidth(dp(120));
    homeButton.setBackgroundColor(Color.parseColor("#FB923C"));
    homeButton.setOnClickListener(v -> openHomeSettings());

    LinearLayout.LayoutParams homeParams = new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    );
    homeParams.setMargins(dp(10), 0, 0, 0);
    header.addView(homeButton, homeParams);

    root.addView(header, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.MATCH_PARENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    ));

    TextView section = new TextView(this);
    section.setText(R.string.choose_app);
    section.setTextColor(Color.parseColor("#22D3EE"));
    section.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
    section.setTypeface(null, Typeface.BOLD);
    LinearLayout.LayoutParams sectionParams = new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    );
    sectionParams.topMargin = dp(18);
    sectionParams.bottomMargin = dp(8);
    root.addView(section, sectionParams);

    grid = new GridView(this);
    grid.setNumColumns(GridView.AUTO_FIT);
    grid.setColumnWidth(dp(130));
    grid.setHorizontalSpacing(dp(12));
    grid.setVerticalSpacing(dp(12));
    grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    grid.setGravity(Gravity.CENTER);
    grid.setSelector(android.R.color.transparent);
    grid.setCacheColorHint(Color.TRANSPARENT);
    root.addView(grid, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.MATCH_PARENT,
      0,
      1f
    ));

    return root;
  }

  private void loadApps() {
    Intent intent = new Intent(Intent.ACTION_MAIN);
    intent.addCategory(Intent.CATEGORY_LAUNCHER);
    List<ResolveInfo> resolved = getPackageManager().queryIntentActivities(intent, 0);

    apps.clear();
    for (ResolveInfo info : resolved) {
      String packageName = info.activityInfo.applicationInfo.packageName;
      if (packageName.equals(getPackageName())) continue;

      CharSequence labelValue = info.loadLabel(getPackageManager());
      String label = labelValue == null ? "" : labelValue.toString().trim();
      if (label.isEmpty()) label = info.activityInfo.name;

      apps.add(new AppInfo(label, packageName, info.activityInfo.name));
    }
    Collections.sort(apps, (a, b) -> a.label.compareToIgnoreCase(b.label));
    grid.setAdapter(new AppAdapter(apps));
  }

  private void openStore() {
    Intent intent = getPackageManager().getLaunchIntentForPackage(STORE_PACKAGE);
    if (intent == null) {
      Toast.makeText(this, R.string.store_missing, Toast.LENGTH_LONG).show();
      return;
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      startActivity(intent);
    } catch (Exception e) {
      Toast.makeText(this, "Toko belum bisa dibuka", Toast.LENGTH_LONG).show();
    }
  }

  private void openHomeSettings() {
    Intent intent = new Intent(Settings.ACTION_HOME_SETTINGS);
    if (intent.resolveActivity(getPackageManager()) == null) {
      intent = new Intent(Settings.ACTION_SETTINGS);
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      startActivity(intent);
    } catch (ActivityNotFoundException e) {
      try {
        startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      } catch (Exception ignored) {
        Toast.makeText(this, "Pengaturan tidak tersedia", Toast.LENGTH_SHORT).show();
      }
    }
  }

  private void showHintOnce() {
    if (getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_HINT, false)) return;
    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_HINT, true).apply();

    new AlertDialog.Builder(this)
      .setTitle(R.string.hint_title)
      .setMessage(R.string.hint_body)
      .setPositiveButton(R.string.hint_ok, null)
      .show();
  }

  private void launch(AppInfo app) {
    try {
      Intent intent = new Intent(Intent.ACTION_MAIN);
      intent.setClassName(app.packageName, app.className);
      intent.addCategory(Intent.CATEGORY_LAUNCHER);
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      startActivity(intent);
    } catch (Exception e) {
      Toast.makeText(this, "App tidak bisa dibuka", Toast.LENGTH_SHORT).show();
    }
  }

  private StateListDrawable itemBackground() {
    StateListDrawable drawable = new StateListDrawable();
    drawable.addState(
      new int[]{android.R.attr.state_pressed},
      new ColorDrawable(Color.parseColor("#3322D3EE"))
    );
    drawable.addState(
      new int[]{android.R.attr.state_focused},
      new ColorDrawable(Color.parseColor("#33FB923C"))
    );
    drawable.addState(
      new int[]{},
      new ColorDrawable(Color.parseColor("#11FFFFFF"))
    );
    return drawable;
  }

  private int dp(int value) {
    return Math.round(TypedValue.applyDimension(
      TypedValue.COMPLEX_UNIT_DIP,
      value,
      getResources().getDisplayMetrics()
    ));
  }

  @SuppressWarnings("deprecation")
  @Override
  public void onBackPressed() {
    // Launcher: tombol BACK tidak menutup launcher.
  }

  private final class AppAdapter extends BaseAdapter {
    private final List<AppInfo> items;

    AppAdapter(List<AppInfo> items) {
      this.items = items;
    }

    @Override
    public int getCount() {
      return items.size();
    }

    @Override
    public Object getItem(int position) {
      return items.get(position);
    }

    @Override
    public long getItemId(int position) {
      return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
      View view = convertView;
      Holder holder;

      if (view == null) {
        LinearLayout cell = new LinearLayout(LauncherActivity.this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(6), dp(10), dp(6), dp(10));
        cell.setFocusable(true);
        cell.setBackground(itemBackground());

        ImageView icon = new ImageView(LauncherActivity.this);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        cell.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));

        TextView label = new TextView(LauncherActivity.this);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(Color.WHITE);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        cell.addView(label, new LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.MATCH_PARENT,
          LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        cell.setTag(new Holder(icon, label));
        view = cell;
      }

      holder = (Holder) view.getTag();
      AppInfo app = items.get(position);

      try {
        holder.icon.setImageDrawable(getPackageManager().getApplicationIcon(app.packageName));
      } catch (Exception e) {
        holder.icon.setImageResource(android.R.drawable.sym_def_app_icon);
      }

      holder.label.setText(app.label);
      view.setContentDescription(app.label);
      view.setOnClickListener(v -> launch(app));
      return view;
    }
  }
}
