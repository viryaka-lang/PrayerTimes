package com.ptimes.rabat;

import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Picks the city whose prayer times the app, widgets, alerts and Android Auto show. */
public class CityActivity extends BaseActivity {

    private List<Cities.City> all;
    private final List<Cities.City> shown = new ArrayList<>();
    private boolean arabic;
    private int chosen;
    private Adapter adapter;
    private View empty;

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
