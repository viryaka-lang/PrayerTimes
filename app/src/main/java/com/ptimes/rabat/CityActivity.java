package com.ptimes.rabat;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Picks the city whose prayer times the app, widgets, alerts and Android Auto show. */
public class CityActivity extends BaseActivity {

    private static final int REQUEST_LOCATION = 1;

    private List<Cities.City> all;
    private final List<Cities.City> shown = new ArrayList<>();
    private boolean arabic;
    private int chosen;
    private Adapter adapter;
    private View empty;
    private Switch autoSwitch;
    private TextView autoStatus;
    /** Set when Android stopped showing the location prompt, so a tap opens the app's settings. */
    private boolean locationBlocked;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_city);
        padForBarsAndKeyboard(findViewById(R.id.root));
        findViewById(R.id.back).setOnClickListener(v -> finish());

        arabic = AppSettings.isArabic(this);
        chosen = AppSettings.cityCode(this);
        all = Cities.sorted(arabic);
        empty = findViewById(R.id.empty);

        ListView list = findViewById(R.id.list);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> choose(shown.get(position)));

        autoSwitch = findViewById(R.id.auto_switch);
        autoStatus = findViewById(R.id.auto_status);
        findViewById(R.id.auto_row).setOnClickListener(v -> toggleAuto());

        EditText search = findViewById(R.id.search);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                filter(s.toString());
            }
        });
        filter("");
        // Start with the current city in view.
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).code == chosen) {
                list.setSelectionFromTop(i, 0);
                break;
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isRecreating()) return;
        // Permission may have been granted in the system settings meanwhile.
        if (AppSettings.autoCity(this) && AutoCity.hasPermission(this)) {
            locate();
        } else {
            showAuto(null, false);
        }
    }

    private void toggleAuto() {
        if (AppSettings.autoCity(this) && AutoCity.hasPermission(this)) {
            AppSettings.setAutoCity(this, false);
            showAuto(null, false);
        } else if (AutoCity.hasPermission(this)) {
            AppSettings.setAutoCity(this, true);
            locate();
        } else if (locationBlocked) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } else {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQUEST_LOCATION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQUEST_LOCATION) return;
        if (AutoCity.hasPermission(this)) {
            AppSettings.setAutoCity(this, true);
            locate();
        } else {
            locationBlocked = !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION);
            showAuto(null, true);
        }
    }

    private void locate() {
        autoSwitch.setChecked(true);
        autoStatus.setText(R.string.city_auto_locating);
        AutoCity.update(this, match -> {
            if (isDestroyed()) return;
            if (match != null) {
                chosen = AppSettings.cityCode(this);
                adapter.notifyDataSetChanged();
            }
            showAuto(match, false);
        });
    }

    /** The switch and the line under it; {@code match} is the latest location result, if any. */
    private void showAuto(AutoCity.Match match, boolean denied) {
        boolean on = AppSettings.autoCity(this) && AutoCity.hasPermission(this);
        autoSwitch.setChecked(on);
        if (denied || (AppSettings.autoCity(this) && !AutoCity.hasPermission(this))) {
            autoStatus.setText(R.string.city_auto_denied);
        } else if (!on) {
            autoStatus.setText(R.string.city_auto_off);
        } else if (match == null) {
            autoStatus.setText(R.string.city_auto_no_fix);
        } else {
            autoStatus.setText(getString(R.string.city_auto_on, match.city.name(arabic),
                    Math.round(match.km)));
        }
    }

    /** Like {@link #padForSystemBars}, but also keeps the list's end above the keyboard. */
    private static void padForBarsAndKeyboard(View root) {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                top = insets.getInsets(WindowInsets.Type.systemBars()).top;
                bottom = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()).bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, top, 0, bottom);
            return insets;
        });
    }

    private void filter(String query) {
        String q = fold(query);
        shown.clear();
        for (Cities.City city : all) {
            if (q.isEmpty() || fold(city.name).contains(q) || fold(city.nameAr).contains(q)) shown.add(city);
        }
        adapter.notifyDataSetChanged();
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void choose(Cities.City city) {
        AppSettings.setAutoCity(this, false); // a city picked by hand stays put
        if (city.code != AppSettings.cityCode(this)) {
            AppSettings.setCity(this, city.code);
            PrayerWidget.updateAll(this);
            PrayerAlerts.schedule(this);
            Reminders.schedule(this);
        }
        finish();
    }

    /**
     * Lower case without accents, apostrophes, dashes or spaces, and Arabic letters that are
     * often written interchangeably made the same, so "fes", "Fès", "tan tan" and "طنطان"
     * find what they should.
     */
    static String fold(String s) {
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(t.length());
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            if (c == ' ' || c == '-' || c == '\'' || c == '’' || c == 'ـ') continue;
            switch (c) {
                case 'أ': case 'إ': case 'آ': c = 'ا'; break;
                case 'ة': c = 'ه'; break;
                case 'ى': c = 'ي'; break;
                default: break;
            }
            out.append(c);
        }
        return out.toString();
    }

    private final class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return shown.get(position).code;
        }

        @Override
        public View getView(int position, View view, ViewGroup parent) {
            if (view == null) view = getLayoutInflater().inflate(R.layout.row_city, parent, false);
            Cities.City city = shown.get(position);
            boolean current = city.code == chosen;
            TextView name = view.findViewById(R.id.name);
            name.setText(city.name(arabic));
            name.setTextColor(getColor(current ? R.color.gold : R.color.text));
            ((TextView) view.findViewById(R.id.name_other)).setText(city.name(!arabic));
            view.findViewById(R.id.check).setVisibility(current ? View.VISIBLE : View.INVISIBLE);
            view.setContentDescription(current
                    ? getString(R.string.city_current, city.name(arabic)) : city.name(arabic));
            return view;
        }
    }
}
