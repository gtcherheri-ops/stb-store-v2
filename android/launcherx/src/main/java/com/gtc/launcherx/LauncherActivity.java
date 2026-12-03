package com.gtc.launcherx;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class LauncherActivity extends Activity {
  private static final String STORE_PACKAGE = "com.stbstore.client";
  private static final String PREFS_NAME = "launcherx";
  private static final String PREF_HINT = "hintShown";
  private static final String PREF_WALL_MODE = "wallpaper_mode";
  private static final String PREF_WALL_URI = "wallpaper_uri";
  private static final int REQ_WALLPAPER = 701;

  private GridView grid;
  private ImageView wallpaperView;
  private View wallpaperScrim;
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
    applyWallpaper();
    showHintOnce();
  }

  @Override
  protected void onResume() {
    super.onResume();
    loadApps();
  }

  private View buildUi() {
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(Color.parseColor("#0B1026"));

    wallpaperView = new ImageView(this);
    wallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);
    root.addView(wallpaperView, new FrameLayout.LayoutParams(
      FrameLayout.LayoutParams.MATCH_PARENT,
      FrameLayout.LayoutParams.MATCH_PARENT
    ));

    wallpaperScrim = new View(this);
    wallpaperScrim.setBackgroundColor(Color.parseColor("#66000000"));
    root.addView(wallpaperScrim, new FrameLayout.LayoutParams(
      FrameLayout.LayoutParams.MATCH_PARENT,
      FrameLayout.LayoutParams.MATCH_PARENT
    ));

    LinearLayout main = new LinearLayout(this);
    main.setOrientation(LinearLayout.HORIZONTAL);
    main.setPadding(dp(16), dp(14), dp(16), dp(14));
    root.addView(main, new FrameLayout.LayoutParams(
      FrameLayout.LayoutParams.MATCH_PARENT,
      FrameLayout.LayoutParams.MATCH_PARENT
    ));

    LinearLayout left = new LinearLayout(this);
    left.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
    leftParams.rightMargin = dp(12);
    main.addView(left, leftParams);

    left.addView(buildHeader(), new LinearLayout.LayoutParams(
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
    sectionParams.topMargin = dp(14);
    sectionParams.bottomMargin = dp(8);
    left.addView(section, sectionParams);

    grid = new GridView(this);
    grid.setNumColumns(GridView.AUTO_FIT);
    grid.setColumnWidth(dp(120));
    grid.setHorizontalSpacing(dp(10));
    grid.setVerticalSpacing(dp(10));
    grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    grid.setGravity(Gravity.CENTER);
    grid.setSelector(android.R.color.transparent);
    grid.setCacheColorHint(Color.TRANSPARENT);
    left.addView(grid, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.MATCH_PARENT,
      0,
      1f
    ));

    main.addView(buildSettingsPanel(), new LinearLayout.LayoutParams(
      dp(230),
      LinearLayout.LayoutParams.MATCH_PARENT
    ));

    return root;
  }

  private View buildHeader() {
    LinearLayout header = new LinearLayout(this);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);

    ImageView logo = new ImageView(this);
    logo.setImageResource(R.mipmap.ic_launcher);
    logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
    header.addView(logo, new LinearLayout.LayoutParams(dp(52), dp(52)));

    LinearLayout titleBox = new LinearLayout(this);
    titleBox.setOrientation(LinearLayout.VERTICAL);

    TextView title = new TextView(this);
    title.setText(R.string.brand);
    title.setTextColor(Color.WHITE);
    title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
    title.setTypeface(null, Typeface.BOLD);
    titleBox.addView(title, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    ));

    TextView subtitle = new TextView(this);
    subtitle.setText(R.string.tagline);
    subtitle.setTextColor(Color.parseColor("#C7D2FE"));
    subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    titleBox.addView(subtitle, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    ));

    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    titleParams.setMargins(dp(10), 0, dp(10), 0);
    header.addView(titleBox, titleParams);

    header.addView(actionButton(getString(R.string.open_store), "#22D3EE", this::openStore), new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    ));

    Button home = actionButton(getString(R.string.home_settings), "#FB923C", this::openHomeSettings);
    LinearLayout.LayoutParams homeParams = new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    );
    homeParams.leftMargin = dp(8);
    header.addView(home, homeParams);

    return header;
  }

  private View buildSettingsPanel() {
    LinearLayout panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(dp(12), dp(12), dp(12), dp(12));
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Color.parseColor("#CC111827"));
    bg.setCornerRadius(dp(14));
    bg.setStroke(dp(1), Color.parseColor("#3322D3EE"));
    panel.setBackground(bg);

    TextView title = new TextView(this);
    title.setText(R.string.stb_settings);
    title.setTextColor(Color.WHITE);
    title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
    title.setTypeface(null, Typeface.BOLD);
    panel.addView(title, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.MATCH_PARENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    ));

    TextView hint = new TextView(this);
    hint.setText(R.string.stb_settings_hint);
    hint.setTextColor(Color.parseColor("#94A3B8"));
    hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
    LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.MATCH_PARENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    );
    hintParams.bottomMargin = dp(10);
    panel.addView(hint, hintParams);

    ScrollView scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    panel.addView(scroll, new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.MATCH_PARENT,
      0,
      1f
    ));

    LinearLayout list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(list, new ScrollView.LayoutParams(
      ScrollView.LayoutParams.MATCH_PARENT,
      ScrollView.LayoutParams.WRAP_CONTENT
    ));

    addSettingButton(list, R.string.set_wifi, () -> openSetting(Settings.ACTION_WIFI_SETTINGS));
    addSettingButton(list, R.string.set_display, () -> openSetting(Settings.ACTION_DISPLAY_SETTINGS));
    addSettingButton(list, R.string.set_apps, () -> openSetting(Settings.ACTION_APPLICATION_SETTINGS));
    addSettingButton(list, R.string.set_sound, () -> openSetting(Settings.ACTION_SOUND_SETTINGS));
    addSettingButton(list, R.string.set_date, () -> openSetting(Settings.ACTION_DATE_SETTINGS));
    addSettingButton(list, R.string.set_all, () -> openSetting(Settings.ACTION_SETTINGS));

    View divider = new View(this);
    divider.setBackgroundColor(Color.parseColor("#334155"));
    LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
    divParams.topMargin = dp(8);
    divParams.bottomMargin = dp(8);
    list.addView(divider, divParams);

    addSettingButton(list, R.string.change_wallpaper, this::showWallpaperDialog);

    return panel;
  }

  private void addSettingButton(LinearLayout parent, int textRes, Runnable action) {
    Button b = new Button(this);
    b.setText(textRes);
    b.setAllCaps(false);
    b.setTextColor(Color.WHITE);
    b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    b.setPadding(dp(12), dp(10), dp(12), dp(10));
    b.setBackground(panelButtonBackground());
    b.setOnClickListener(v -> action.run());
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.MATCH_PARENT,
      LinearLayout.LayoutParams.WRAP_CONTENT
    );
    params.bottomMargin = dp(8);
    parent.addView(b, params);
  }

  private Button actionButton(String text, String color, Runnable action) {
    Button b = new Button(this);
    b.setText(text);
    b.setTextColor(Color.parseColor("#0B1026"));
    b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    b.setAllCaps(false);
    b.setMinWidth(dp(110));
    b.setPadding(dp(12), dp(8), dp(12), dp(8));
    b.setBackgroundColor(Color.parseColor(color));
    b.setOnClickListener(v -> action.run());
    return b;
  }

  private StateListDrawable panelButtonBackground() {
    StateListDrawable d = new StateListDrawable();
    d.addState(new int[]{android.R.attr.state_pressed}, panelBg("#334155", "#22D3EE"));
    d.addState(new int[]{android.R.attr.state_focused}, panelBg("#1F2937", "#FB923C"));
    d.addState(new int[]{}, panelBg("#1A2437", "#334155"));
    return d;
  }

  private GradientDrawable panelBg(String fill, String stroke) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(Color.parseColor(fill));
    g.setCornerRadius(dp(10));
    g.setStroke(dp(1), Color.parseColor(stroke));
    return g;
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
    openSetting(Settings.ACTION_HOME_SETTINGS);
  }

  private void openSetting(String action) {
    Intent intent = new Intent(action);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      if (intent.resolveActivity(getPackageManager()) != null) {
        startActivity(intent);
      } else {
        startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      }
    } catch (Exception e) {
      try {
        startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      } catch (Exception ignored) {
        Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show();
      }
    }
  }

  private void showWallpaperDialog() {
    final String[] labels = {
      getString(R.string.wall_default),
      getString(R.string.wall_navy),
      getString(R.string.wall_purple),
      getString(R.string.wall_teal),
      getString(R.string.wall_black),
      getString(R.string.wall_pick),
      getString(R.string.wall_reset)
    };
    new AlertDialog.Builder(this)
      .setTitle(R.string.change_wallpaper)
      .setItems(labels, (d, which) -> {
        SharedPreferences p = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (which == 0) savePreset(p, "default");
        else if (which == 1) savePreset(p, "navy");
        else if (which == 2) savePreset(p, "purple");
        else if (which == 3) savePreset(p, "teal");
        else if (which == 4) savePreset(p, "black");
        else if (which == 5) pickWallpaper();
        else if (which == 6) {
          p.edit().remove(PREF_WALL_MODE).remove(PREF_WALL_URI).apply();
          applyWallpaper();
        }
      })
      .setNegativeButton(android.R.string.cancel, null)
      .show();
  }

  private void savePreset(SharedPreferences p, String name) {
    p.edit().putString(PREF_WALL_MODE, "preset:" + name).remove(PREF_WALL_URI).apply();
    applyWallpaper();
  }

  private void pickWallpaper() {
    Intent intent;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
      intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
      intent.addCategory(Intent.CATEGORY_OPENABLE);
    } else {
      intent = new Intent(Intent.ACTION_GET_CONTENT);
    }
    intent.setType("image/*");
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try {
      startActivityForResult(Intent.createChooser(intent, getString(R.string.change_wallpaper)), REQ_WALLPAPER);
    } catch (Exception e) {
      Toast.makeText(this, R.string.file_picker_unavailable, Toast.LENGTH_LONG).show();
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode != REQ_WALLPAPER || resultCode != RESULT_OK || data == null) return;
    Uri uri = data.getData();
    if (uri == null) return;
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
        int flags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
        if (flags != 0) getContentResolver().takePersistableUriPermission(uri, flags);
      }
    } catch (Exception ignored) {
    }
    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
      .edit()
      .putString(PREF_WALL_MODE, "image")
      .putString(PREF_WALL_URI, uri.toString())
      .apply();
    applyWallpaper();
  }

  private void applyWallpaper() {
    SharedPreferences p = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    String mode = p.getString(PREF_WALL_MODE, "preset:default");
    if (mode == null) mode = "preset:default";

    wallpaperView.setImageDrawable(null);
    wallpaperScrim.setVisibility(View.GONE);

    if ("image".equals(mode)) {
      String uriStr = p.getString(PREF_WALL_URI, "");
      if (uriStr != null && !uriStr.isEmpty()) {
        Bitmap bmp = loadBitmap(Uri.parse(uriStr));
        if (bmp != null) {
          wallpaperView.setImageBitmap(bmp);
          wallpaperScrim.setVisibility(View.VISIBLE);
          return;
        }
      }
      mode = "preset:default";
    }

    if (mode.startsWith("preset:")) {
      String name = mode.substring("preset:".length());
      applyPreset(name);
    } else {
      applyPreset("default");
    }
  }

  private Bitmap loadBitmap(Uri uri) {
    try {
      BitmapFactory.Options bounds = new BitmapFactory.Options();
      bounds.inJustDecodeBounds = true;
      InputStream in1 = getContentResolver().openInputStream(uri);
      if (in1 != null) {
        BitmapFactory.decodeStream(in1, null, bounds);
        in1.close();
      }
      int max = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
      if (max <= 0) max = 1280;
      int sample = 1;
      while ((bounds.outWidth / sample) > max || (bounds.outHeight / sample) > max) sample *= 2;
      BitmapFactory.Options opts = new BitmapFactory.Options();
      opts.inSampleSize = Math.max(1, sample);
      opts.inPreferredConfig = Bitmap.Config.RGB_565;
      InputStream in2 = getContentResolver().openInputStream(uri);
      if (in2 == null) return null;
      Bitmap bmp = BitmapFactory.decodeStream(in2, null, opts);
      in2.close();
      return bmp;
    } catch (Exception e) {
      return null;
    }
  }

  private void applyPreset(String name) {
    wallpaperScrim.setVisibility(View.VISIBLE);
    int[] colors;
    if ("navy".equals(name)) colors = new int[]{Color.parseColor("#0B1026"), Color.parseColor("#111827")};
    else if ("purple".equals(name)) colors = new int[]{Color.parseColor("#1E1B4B"), Color.parseColor("#4C1D95")};
    else if ("teal".equals(name)) colors = new int[]{Color.parseColor("#042F2E"), Color.parseColor("#0F766E")};
    else if ("black".equals(name)) {
      wallpaperScrim.setVisibility(View.GONE);
      colors = new int[]{Color.parseColor("#050505"), Color.parseColor("#111111")};
    } else {
      colors = new int[]{Color.parseColor("#0B1026"), Color.parseColor("#3B1D6E"), Color.parseColor("#0B1026")};
    }
    GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
    gd.setCornerRadius(0f);
    wallpaperView.setImageDrawable(gd);
  }

  private void showHintOnce() {
    SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    if (prefs.getBoolean(PREF_HINT, false)) return;
    prefs.edit().putBoolean(PREF_HINT, true).apply();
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
    drawable.addState(new int[]{android.R.attr.state_pressed}, itemBg("#4422D3EE"));
    drawable.addState(new int[]{android.R.attr.state_focused}, itemBg("#55FB923C"));
    drawable.addState(new int[]{}, itemBg("#22FFFFFF"));
    return drawable;
  }

  private GradientDrawable itemBg(String color) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(Color.parseColor(color));
    g.setCornerRadius(dp(12));
    g.setStroke(dp(1), Color.parseColor("#33FFFFFF"));
    return g;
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
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.MATCH_PARENT,
          LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(6);
        cell.addView(label, lp);

        holder = new Holder(icon, label);
        cell.setTag(holder);
        view = cell;
      } else {
        holder = (Holder) view.getTag();
      }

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
