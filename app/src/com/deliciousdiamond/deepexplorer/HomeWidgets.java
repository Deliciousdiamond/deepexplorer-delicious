package com.deliciousdiamond.deepexplorer;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Builds the optional cards under the home search box and the small manager dialog
 * behind Settings → 首页组件.
 *
 * <p>Everything is plain framework View code: the app ships no AndroidX and no image
 * or networking library, so the weather card talks to the keyless wttr.in JSON endpoint
 * and every other card is local.</p>
 */
final class HomeWidgets {
    private static final long WEATHER_TTL_MS = 30L * 60L * 1000L;
    private static final long WEATHER_RETRY_MS = 60L * 1000L;

    private static final String WEATHER_FILE = "deepexplorer_weather";

    private final MainActivity activity;
    private final LinearLayout container;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final QuoteRepository quotes;

    private WidgetStore.Item[] items;
    private Typeface typeface = Typeface.DEFAULT;
    private int accentColor;

    private boolean destroyed;
    private boolean weatherLoading;
    private static final int WEATHER_ERROR_NONE = 0;
    private static final int WEATHER_ERROR_NETWORK = 1;
    private static final int WEATHER_ERROR_CITY = 2;

    private String weatherErrorCity;
    private long weatherErrorAt;
    private int weatherErrorCode = WEATHER_ERROR_NONE;

    private Dialog managerDialog;
    private Dialog editDialog;

    HomeWidgets(MainActivity activity, LinearLayout container) {
        this.activity = activity;
        this.container = container;
        this.items = WidgetStore.load(activity);
        this.accentColor = activity.getResources().getColor(R.color.primary);
        this.quotes = new QuoteRepository(activity, io, main);
    }

    void setAccent(int color) {
        accentColor = color;
    }

    void setTypeface(Typeface face) {
        typeface = face == null ? Typeface.DEFAULT : face;
        applyTypeface(container);
    }

    /** Rebuilds every enabled card; square cards pair up two per row. */
    void refresh() {
        if (destroyed || container == null) return;
        container.removeAllViews();
        boolean any = false;
        int i = 0;
        while (i < items.length) {
            WidgetStore.Item item = items[i];
            if (item == null || !item.enabled) {
                i++;
                continue;
            }
            any = true;
            if (isSquare(item)) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setWeightSum(2f);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.bottomMargin = dp(10);
                row.setLayoutParams(rowParams);
                addSquareCard(row, item);
                WidgetStore.Item next = i + 1 < items.length ? items[i + 1] : null;
                if (next != null && next.enabled && isSquare(next)) {
                    addSquareCard(row, next);
                    i += 2;
                } else {
                    View spacer = new View(activity);
                    row.addView(spacer, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    i++;
                }
                container.addView(row);
            } else {
                View card = buildCard(item);
                if (card != null) container.addView(card);
                i++;
            }
        }
        if (!any) addEmptyState();
        DesktopWidgets.updateAll(activity);
        WidgetStore.Item quote = WidgetStore.find(items, WidgetStore.QUOTE);
        if (quote != null && quote.enabled) {
            quotes.refreshQuote(false, new Runnable() {
                @Override
                public void run() {
                    refresh();
                }
            });
        }
    }

    private boolean isSquare(WidgetStore.Item item) {
        return WidgetStore.NOTE.equals(item.type) || WidgetStore.TODO.equals(item.type)
                || WidgetStore.POMODORO.equals(item.type);
    }

    private void addSquareCard(LinearLayout row, WidgetStore.Item item) {
        View card = buildCard(item);
        if (card == null) return;
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        params.leftMargin = dp(4);
        params.rightMargin = dp(4);
        card.setLayoutParams(params);
        row.addView(card);
    }

    private void addEmptyState() {
        LinearLayout empty = new LinearLayout(activity);
        empty.setOrientation(LinearLayout.VERTICAL);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        empty.setPadding(0, dp(46), 0, dp(18));
        ImageView mark = new ImageView(activity);
        mark.setImageResource(R.drawable.ic_empty_widgets);
        mark.setImageTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.on_surface_variant)));
        mark.setAlpha(0.16f);
        empty.addView(mark, new LinearLayout.LayoutParams(dp(112), dp(112)));
        TextView title = text(activity.getString(R.string.home_empty_widgets), 15f,
                color(R.color.on_surface), true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(12);
        empty.addView(title, titleParams);
        TextView body = text(activity.getString(R.string.home_empty_body), 12f,
                color(R.color.on_surface_variant), false);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(dp(3), 1f);
        body.setPadding(dp(28), dp(7), dp(28), 0);
        empty.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Button action = new Button(activity);
        action.setText(R.string.home_empty_action);
        action.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        action.setTextColor(color(R.color.primary));
        action.setAllCaps(false);
        action.setBackgroundResource(R.drawable.bg_button_tonal);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        actionParams.topMargin = dp(14);
        empty.addView(action, actionParams);
        action.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                activity.openWidgetManager();
            }
        });
        container.addView(empty, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    void destroy() {
        destroyed = true;
        io.shutdownNow();
        main.removeCallbacksAndMessages(null);
        if (editDialog != null) {
            editDialog.dismiss();
            editDialog = null;
        }
        if (managerDialog != null) {
            managerDialog.dismiss();
            managerDialog = null;
        }
    }

    // ---------------------------------------------------------------- cards

    private View buildCard(final WidgetStore.Item item) {
        if (WidgetStore.WEATHER.equals(item.type)) return buildWeatherCard(item);
        if (WidgetStore.ADDRESS.equals(item.type)) return buildAddressCard(item);
        if (WidgetStore.NOTE.equals(item.type)) return buildNoteCard(item);
        if (WidgetStore.QUOTE.equals(item.type)) return buildQuoteCard(item);
        if (WidgetStore.TODO.equals(item.type)) return buildTodoCard(item);
        if (WidgetStore.POMODORO.equals(item.type)) return buildPomodoroCard();
        return null;
    }

    private LinearLayout baseCard() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_widget_card);
        card.setPadding(dp(16), dp(13), dp(16), dp(13));
        card.setElevation(dp(2));
        card.setClickable(true);
        card.setFocusable(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(10);
        card.setLayoutParams(params);
        return card;
    }

    private TextView text(String value, float sizeSp, int color, boolean medium) {
        TextView view = new TextView(activity);
        view.setText(value == null ? "" : value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setTypeface(medium ? Typeface.create(typeface, Typeface.BOLD) : typeface);
        return view;
    }

    private int color(int id) {
        return activity.getResources().getColor(id);
    }

    private View buildWeatherCard(final WidgetStore.Item item) {
        String city = item.title == null || item.title.trim().isEmpty()
                ? activity.getString(R.string.weather_default_city) : item.title.trim();

        Weather weather = readWeather();
        boolean fresh = weather != null && weather.city.equals(city)
                && System.currentTimeMillis() - weather.time < WEATHER_TTL_MS;
        boolean failed = weatherErrorCity != null && weatherErrorCity.equals(city)
                && System.currentTimeMillis() - weatherErrorAt < WEATHER_RETRY_MS;
        int kind = weather != null && weather.city.equals(city) ? weather.kind : KIND_UNKNOWN;

        FrameLayout root = new FrameLayout(activity);
        LinearLayout.LayoutParams rootParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rootParams.bottomMargin = dp(10);
        root.setLayoutParams(rootParams);
        root.setClickable(true);
        root.setFocusable(true);
        root.setElevation(dp(2));
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, weatherPalette(kind));
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1), color(R.color.outline));
        root.setBackground(new RippleDrawable(
                android.content.res.ColorStateList.valueOf(color(R.color.ripple)),
                background, new ColorDrawable(Color.WHITE)));

        ImageView watermark = new ImageView(activity);
        watermark.setImageResource(weatherIcon(kind));
        watermark.setImageTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.on_surface)));
        watermark.setAlpha(0.13f);
        FrameLayout.LayoutParams markParams = new FrameLayout.LayoutParams(
                dp(92), dp(92), Gravity.BOTTOM | Gravity.END);
        markParams.setMargins(0, 0, dp(8), 0);
        root.addView(watermark, markParams);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(13), dp(16), dp(13));
        root.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(city, 13f, color(R.color.on_surface_variant), false);
        name.setMaxLines(1);
        header.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView hint = text(activity.getString(R.string.widget_refresh_hint),
                10f, color(R.color.on_surface_variant), false);
        header.addView(hint);
        card.addView(header);

        if (weather != null && weather.city.equals(city) && !weather.place.isEmpty()) {
            TextView placeView = text(weather.place, 10f, color(R.color.on_surface_variant), false);
            placeView.setPadding(0, dp(3), 0, 0);
            placeView.setMaxLines(2);
            placeView.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(placeView);
        }

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        row.setPadding(0, dp(6), 0, 0);

        String tempText;
        String descText;
        String metaText;
        if (weather != null && weather.city.equals(city)) {
            tempText = Math.round(weather.temperature) + "°";
            descText = weather.description;
            metaText = activity.getString(R.string.widget_weather_updated,
                    new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(weather.time)));
        } else if (failed) {
            tempText = "--";
            descText = activity.getString(weatherErrorCode == WEATHER_ERROR_CITY
                    ? R.string.widget_weather_city_missing : R.string.widget_weather_failed);
            metaText = "";
        } else {
            tempText = "--";
            descText = activity.getString(R.string.widget_weather_loading);
            metaText = "";
        }

        TextView temp = text(tempText, 34f, accentColor, true);
        row.addView(temp);
        TextView desc = text(descText, 12f, color(R.color.on_surface), false);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descParams.leftMargin = dp(10);
        descParams.bottomMargin = dp(6);
        row.addView(desc, descParams);
        card.addView(row);

        if (weather != null && weather.city.equals(city)) {
            java.util.ArrayList<String> parts = new java.util.ArrayList<>();
            if (!Double.isNaN(weather.feels)) {
                parts.add("体感 " + Math.round(weather.feels) + "°");
            }
            if (weather.humidity >= 0) parts.add("湿度 " + weather.humidity + "%");
            if (!Double.isNaN(weather.wind)) {
                parts.add("风 " + Math.round(weather.wind) + " km/h");
            }
            if (!Double.isNaN(weather.high) && !Double.isNaN(weather.low)) {
                parts.add("最高 " + Math.round(weather.high) + "° / 最低 " + Math.round(weather.low) + "°");
            }
            if (!parts.isEmpty()) {
                StringBuilder extraText = new StringBuilder();
                for (int i = 0; i < parts.size(); i++) {
                    if (i > 0) extraText.append(" · ");
                    extraText.append(parts.get(i));
                }
                TextView extra = text(extraText.toString(), 11f,
                        color(R.color.on_surface_variant), false);
                extra.setPadding(0, dp(3), 0, 0);
                extra.setSingleLine(true);
                extra.setEllipsize(TextUtils.TruncateAt.END);
                card.addView(extra);
            }
        }

        if (!metaText.isEmpty()) {
            TextView meta = text(metaText, 10f, color(R.color.on_surface_variant), false);
            meta.setPadding(0, dp(2), 0, 0);
            card.addView(meta);
        }

        addWatermark(card, weatherIcon(kind));
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (weatherErrorCode == WEATHER_ERROR_CITY) {
                    showEditor(item);
                    return;
                }
                weatherErrorCity = null;
                weatherErrorAt = 0L;
                weatherErrorCode = WEATHER_ERROR_NONE;
                refresh();
            }
        });

        if (!fresh) loadWeather(item);
        return root;
    }

    private int[] weatherPalette(int kind) {
        int base0;
        int base1;
        switch (kind) {
            case KIND_SUN:
                base0 = 0xFFFFF4D6; base1 = 0xFFFFDFA0; break;
            case KIND_CLOUD:
                base0 = 0xFFF1F3F4; base1 = 0xFFDDE2E6; break;
            case KIND_RAIN:
                base0 = 0xFFE3F0FF; base1 = 0xFFC6DDF7; break;
            case KIND_SNOW:
                base0 = 0xFFF2F8FF; base1 = 0xFFDDEBF8; break;
            case KIND_THUNDER:
                base0 = 0xFFEAE4F6; base1 = 0xFFD5C9E9; break;
            case KIND_FOG:
                base0 = 0xFFECEFF1; base1 = 0xFFD8DEE2; break;
            default:
                base0 = 0xFFF5F6F8; base1 = 0xFFE9EDF0; break;
        }
        int bg = activity.themeBackgroundColor();
        return new int[]{blend(base0, bg, 0.72f), blend(base1, bg, 0.78f)};
    }

    private int weatherIcon(int kind) {
        switch (kind) {
            case KIND_SUN: return R.drawable.ic_weather_sun;
            case KIND_CLOUD: return R.drawable.ic_weather_cloud;
            case KIND_RAIN: return R.drawable.ic_weather_rain;
            case KIND_SNOW: return R.drawable.ic_weather_snow;
            case KIND_THUNDER: return R.drawable.ic_weather_thunder;
            case KIND_FOG: return R.drawable.ic_weather_fog;
            default: return R.drawable.ic_weather_cloud;
        }
    }

    private static int blend(int from, int to, float amount) {
        float a = Math.max(0f, Math.min(1f, amount));
        int r = (int) (((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * a);
        int g = (int) (((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * a);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * a);
        return Color.rgb(r, g, b);
    }

    private LinearLayout buildAddressCard(final WidgetStore.Item item) {
        final LinearLayout card = baseCard();
        final String url = item.value == null ? "" : item.value.trim();
        String title = item.title == null || item.title.trim().isEmpty()
                ? hostOf(url) : item.title.trim();

        card.addView(text(activity.getString(R.string.widget_address), 11f,
                color(R.color.on_surface_variant), false));
        TextView name = text(title, 16f, color(R.color.on_surface), true);
        name.setPadding(0, dp(3), 0, 0);
        name.setMaxLines(1);
        card.addView(name);
        TextView link = text(url, 11f, accentColor, false);
        link.setPadding(0, dp(3), 0, 0);
        link.setMaxLines(1);
        card.addView(link);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    activity.openFromWidget(url);
                } else {
                    showEditor(item);
                }
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showEditor(item);
                return true;
            }
        });
        return card;
    }

    private LinearLayout buildNoteCard(final WidgetStore.Item item) {
        final LinearLayout card = baseCard();
        card.setMinimumHeight(dp(148));
        card.addView(text(activity.getString(R.string.widget_note), 11f,
                color(R.color.on_surface_variant), false));
        String body = item.value == null ? "" : item.value.trim();
        TextView content = text(body.isEmpty()
                        ? activity.getString(R.string.widget_note_empty) : body,
                13f, body.isEmpty() ? color(R.color.on_surface_variant) : color(R.color.on_surface),
                false);
        content.setPadding(0, dp(4), 0, 0);
        content.setMaxLines(5);
        content.setLineSpacing(dp(2), 1f);
        card.addView(content);
        addWatermark(card, R.drawable.ic_note);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditor(item);
            }
        });
        return card;
    }

    private LinearLayout buildClockCard() {
        final LinearLayout card = baseCard();
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        String date = new SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(new Date());
        card.addView(text(time, 34f, accentColor, true));
        TextView day = text(date, 11f, color(R.color.on_surface_variant), false);
        day.setPadding(0, dp(2), 0, 0);
        card.addView(day);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refresh();
            }
        });
        return card;
    }

    private LinearLayout buildBatteryCard() {
        final LinearLayout card = baseCard();
        int percent = -1;
        int status = BatteryManager.BATTERY_STATUS_UNKNOWN;
        try {
            Intent battery = activity.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) percent = Math.round(level * 100f / scale);
                status = battery.getIntExtra(BatteryManager.EXTRA_STATUS,
                        BatteryManager.BATTERY_STATUS_UNKNOWN);
            }
        } catch (Throwable ignored) {
        }
        card.addView(text(percent >= 0 ? percent + "%" : "--", 34f, accentColor, true));
        String detail;
        if (percent < 0) {
            detail = activity.getString(R.string.widget_battery_unknown);
        } else if (status == BatteryManager.BATTERY_STATUS_FULL) {
            detail = activity.getString(R.string.widget_battery_full);
        } else if (status == BatteryManager.BATTERY_STATUS_CHARGING) {
            detail = activity.getString(R.string.widget_battery_charging);
        } else {
            detail = activity.getString(R.string.widget_battery);
        }
        TextView sub = text(detail, 11f, color(R.color.on_surface_variant), false);
        sub.setPadding(0, dp(2), 0, 0);
        card.addView(sub);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refresh();
            }
        });
        return card;
    }

    private LinearLayout buildQuoteCard(final WidgetStore.Item item) {
        final LinearLayout card = baseCard();
        QuoteRepository.Quote quote = quotes.current();
        TextView body = text(quote.text, 14f, color(R.color.on_surface), false);
        body.setMaxLines(4);
        body.setEllipsize(TextUtils.TruncateAt.END);
        body.setLineSpacing(dp(2), 1f);
        card.addView(body);

        String attribution = quote.attribution();
        String hint = activity.getString(R.string.widget_quote_hint);
        TextView footer = text(attribution.isEmpty() ? hint : attribution + " · " + hint,
                10f, color(R.color.on_surface_variant), false);
        footer.setPadding(0, dp(8), 0, 0);
        card.addView(footer);
        addWatermark(card, R.drawable.ic_quote);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                quotes.refreshQuote(true, new Runnable() {
                    @Override
                    public void run() {
                        refresh();
                    }
                });
            }
        });
        return card;
    }

    private View buildPomodoroCard() {
        final LinearLayout card = baseCard();
        card.setMinimumHeight(dp(148));
        card.addView(text(activity.getString(R.string.widget_pomodoro), 11f,
                color(R.color.on_surface_variant), false));
        card.addView(text(Pomodoro.formatted(), 32f, accentColor, true));
        TextView status = text(Pomodoro.running
                ? activity.getString(R.string.pomodoro_running)
                : activity.getString(R.string.pomodoro_tap), 11f,
                color(R.color.on_surface_variant), false);
        status.setPadding(0, dp(2), 0, 0);
        card.addView(status);
        addWatermark(card, R.drawable.ic_timer);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                activity.openPomodoroPage();
            }
        });
        return card;
    }

    private View buildTodoCard(final WidgetStore.Item item) {
        final LinearLayout card = baseCard();
        card.setMinimumHeight(dp(148));
        TextView label = text(activity.getString(R.string.widget_todo), 11f,
                color(R.color.on_surface_variant), false);
        card.addView(label);

        String[] lines = (item.value == null ? "" : item.value).split("\n");
        int shown = 0;
        for (int i = 0; i < lines.length && shown < 4; i++) {
            final String line = lines[i].trim();
            if (line.isEmpty()) continue;
            shown++;
            final int index = i;
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(5), 0, 0);
            row.setClickable(true);
            TextView bullet = text(isDone(item.done, index) ? "●" : "○", 12f,
                    isDone(item.done, index) ? color(R.color.on_surface_variant) : accentColor, false);
            row.addView(bullet);
            final TextView task = text(line, 13f, color(R.color.on_surface), false);
            task.setSingleLine(true);
            task.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams taskParams = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            taskParams.leftMargin = dp(7);
            row.addView(task, taskParams);
            applyTodoStyle(task, isDone(item.done, index));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    final boolean done = !isDone(item.done, index);
                    item.done = setDone(item.done, index, done);
                    WidgetStore.save(activity, items);
                    bullet.setText(done ? "●" : "○");
                    bullet.setTextColor(done ? color(R.color.on_surface_variant) : accentColor);
                    if (done) {
                        task.animate().alpha(0.5f).setDuration(140).withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                applyTodoStyle(task, true);
                            }
                        }).start();
                    } else {
                        applyTodoStyle(task, false);
                        task.setAlpha(0.5f);
                        task.animate().alpha(1f).setDuration(140).start();
                    }
                }
            });
            card.addView(row);
        }
        if (shown == 0) {
            TextView empty = text(activity.getString(R.string.widget_todo_empty), 12f,
                    color(R.color.on_surface_variant), false);
            empty.setPadding(0, dp(8), 0, 0);
            card.addView(empty);
        }
        addWatermark(card, R.drawable.ic_todo);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditor(item);
            }
        });
        return card;
    }

    private void applyTodoStyle(TextView view, boolean done) {
        view.setTextColor(done ? color(R.color.on_surface_variant) : color(R.color.on_surface));
        int flags = view.getPaintFlags();
        if (done) flags |= android.graphics.Paint.STRIKE_THRU_TEXT_FLAG;
        else flags &= ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG;
        view.setPaintFlags(flags);
        view.setAlpha(done ? 0.55f : 1f);
    }

    private static boolean isDone(String done, int index) {
        if (done == null || done.isEmpty()) return false;
        for (String part : done.split(",")) {
            try {
                if (Integer.parseInt(part.trim()) == index) return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static String setDone(String done, int index, boolean value) {
        java.util.TreeSet<Integer> set = new java.util.TreeSet<>();
        if (done != null && !done.isEmpty()) {
            for (String part : done.split(",")) {
                try { set.add(Integer.parseInt(part.trim())); } catch (Throwable ignored) { }
            }
        }
        if (value) set.add(index); else set.remove(index);
        StringBuilder out = new StringBuilder();
        for (int valueIndex : set) {
            if (out.length() > 0) out.append(',');
            out.append(valueIndex);
        }
        return out.toString();
    }

    private String hostOf(String url) {
        try {
            String host = Uri.parse(url).getHost();
            if (host != null && !host.isEmpty()) return host;
        } catch (Throwable ignored) {
        }
        return activity.getString(R.string.widget_address);
    }

    // -------------------------------------------------------------- manager

    void showManager() {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_widgets);
        managerDialog = dialog;

        LinearLayout rows = dialog.findViewById(R.id.widget_rows);
        for (WidgetStore.Item item : items) {
            rows.addView(buildManagerRow(dialog, item));
        }
        dialog.findViewById(R.id.widgets_close).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                if (managerDialog == dialog) managerDialog = null;
            }
        });
        dialog.show();
        styleDialog(dialog, 0.92f, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private View buildManagerRow(final Dialog manager, final WidgetStore.Item item) {
        View row = activity.getLayoutInflater().inflate(R.layout.item_widget, null, false);
        TextView title = row.findViewById(R.id.widget_row_title);
        TextView sub = row.findViewById(R.id.widget_row_sub);
        final ImageView plus = row.findViewById(R.id.widget_row_plus);
        final ImageView check = row.findViewById(R.id.widget_row_check);
        final ImageView trash = row.findViewById(R.id.widget_row_trash);

        title.setText(titleOf(item));
        sub.setText(summaryOf(item));
        applyToggleState(item, plus, check, trash);

        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setWidgetEnabled(item, true, plus, check, trash);
            }
        });
        trash.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setWidgetEnabled(item, false, plus, check, trash);
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!WidgetStore.QUOTE.equals(item.type)
                        && !WidgetStore.POMODORO.equals(item.type)) {
                    showEditor(item);
                }
            }
        });
        return row;
    }

    private void applyToggleState(WidgetStore.Item item, ImageView plus,
                                  ImageView check, ImageView trash) {
        boolean on = item.enabled;
        plus.setVisibility(on ? View.GONE : View.VISIBLE);
        plus.setAlpha(1f);
        plus.setScaleX(1f);
        plus.setScaleY(1f);
        plus.setRotation(0f);
        check.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        check.setAlpha(on ? 1f : 0f);
        check.setScaleX(on ? 1f : 0.4f);
        check.setScaleY(on ? 1f : 0.4f);
        check.setTranslationX(on ? -dp(36) : 0f);
        trash.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        trash.setAlpha(on ? 1f : 0f);
        trash.setScaleX(on ? 1f : 0.6f);
        trash.setScaleY(on ? 1f : 0.6f);
    }

    private void setWidgetEnabled(final WidgetStore.Item item, final boolean enabled,
                                  final ImageView plus, final ImageView check,
                                  final ImageView trash) {
        if (item.enabled == enabled) return;
        item.enabled = enabled;
        WidgetStore.save(activity, items);
        refresh();
        Toast.makeText(activity, enabled ? R.string.widget_enabled : R.string.widget_disabled,
                Toast.LENGTH_SHORT).show();
        if (enabled) {
            plus.animate().alpha(0f).scaleX(0f).scaleY(0f).rotation(90f)
                    .setDuration(140).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            plus.setVisibility(View.GONE);
                            check.setVisibility(View.VISIBLE);
                            check.setAlpha(0f);
                            check.setScaleX(0.4f);
                            check.setScaleY(0.4f);
                            check.setTranslationX(0f);
                            trash.setVisibility(View.VISIBLE);
                            trash.setAlpha(0f);
                            trash.setScaleX(0.6f);
                            trash.setScaleY(0.6f);
                            check.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160)
                                    .withEndAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            check.animate().translationX(-dp(36)).setDuration(120).start();
                                        }
                                    }).start();
                            trash.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start();
                        }
                    }).start();
        } else {
            trash.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(120)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            trash.setVisibility(View.INVISIBLE);
                        }
                    }).start();
            check.animate().translationX(0f).setDuration(110).withEndAction(new Runnable() {
                @Override
                public void run() {
                    check.animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).setDuration(120)
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    check.setVisibility(View.INVISIBLE);
                                }
                            }).start();
                    plus.setVisibility(View.VISIBLE);
                    plus.setAlpha(0f);
                    plus.setScaleX(0.4f);
                    plus.setScaleY(0.4f);
                    plus.setRotation(-90f);
                    plus.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
                            .setDuration(180).start();
                }
            }).start();
        }
    }

    private void addWatermark(LinearLayout card, int iconRes) {
        ImageView mark = new ImageView(activity);
        mark.setImageResource(iconRes);
        mark.setImageTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.on_surface_variant)));
        mark.setAlpha(0.34f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(20), dp(20));
        params.gravity = Gravity.END;
        params.topMargin = dp(4);
        card.addView(mark, params);
    }

    private String titleOf(WidgetStore.Item item) {
        if (WidgetStore.WEATHER.equals(item.type)) return activity.getString(R.string.widget_weather);
        if (WidgetStore.ADDRESS.equals(item.type)) return activity.getString(R.string.widget_address);
        if (WidgetStore.NOTE.equals(item.type)) return activity.getString(R.string.widget_note);
        if (WidgetStore.QUOTE.equals(item.type)) return activity.getString(R.string.widget_quote);
        if (WidgetStore.TODO.equals(item.type)) return activity.getString(R.string.widget_todo);
        return activity.getString(R.string.widget_pomodoro);
    }

    /** Keeps the manager rows in sync after an edit, without closing the dialog. */
    private void updateManagerSummaries() {
        if (managerDialog == null) return;
        LinearLayout rows = managerDialog.findViewById(R.id.widget_rows);
        if (rows == null) return;
        for (int i = 0; i < rows.getChildCount() && i < items.length; i++) {
            TextView sub = rows.getChildAt(i).findViewById(R.id.widget_row_sub);
            if (sub != null) sub.setText(summaryOf(items[i]));
        }
    }

    private String summaryOf(WidgetStore.Item item) {
        if (WidgetStore.WEATHER.equals(item.type)) {
            return item.title == null || item.title.trim().isEmpty()
                    ? activity.getString(R.string.weather_no_city) : item.title;
        }
        if (WidgetStore.ADDRESS.equals(item.type)) {
            return item.title + " · " + item.value;
        }
        if (WidgetStore.NOTE.equals(item.type)) {
            String body = item.value == null ? "" : item.value.trim().replace('\n', ' ');
            if (body.isEmpty()) return activity.getString(R.string.weather_no_content);
            return body.length() > 40 ? body.substring(0, 40) + "…" : body;
        }
        if (WidgetStore.QUOTE.equals(item.type)) return activity.getString(R.string.widget_quote_summary);
        if (WidgetStore.TODO.equals(item.type)) {
            String body = item.value == null ? "" : item.value.trim().replace('\n', ' ');
            return body.isEmpty() ? activity.getString(R.string.widget_todo_empty) : body;
        }
        if (WidgetStore.POMODORO.equals(item.type)) {
            return activity.getString(R.string.widget_pomodoro_summary);
        }
        return activity.getString(R.string.widget_note_summary);
    }

    // --------------------------------------------------------------- editor

    private void showEditor(final WidgetStore.Item item) {
        if (WidgetStore.QUOTE.equals(item.type) || WidgetStore.POMODORO.equals(item.type)) return;
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_widget_edit);
        editDialog = dialog;

        TextView title = dialog.findViewById(R.id.widget_edit_title);
        TextView labelA = dialog.findViewById(R.id.widget_edit_label_a);
        TextView labelB = dialog.findViewById(R.id.widget_edit_label_b);
        final EditText fieldA = dialog.findViewById(R.id.widget_edit_a);
        final EditText fieldB = dialog.findViewById(R.id.widget_edit_b);

        title.setText(activity.getString(R.string.widget_edit_title) + " · " + titleOf(item));

        if (WidgetStore.WEATHER.equals(item.type)) {
            labelA.setText(R.string.widget_weather_city);
            fieldA.setText(item.title);
            fieldA.setHint(R.string.widget_weather_city_hint);
            labelB.setVisibility(View.GONE);
            fieldB.setVisibility(View.GONE);
        } else if (WidgetStore.ADDRESS.equals(item.type)) {
            labelA.setText(R.string.widget_address_title);
            fieldA.setText(item.title);
            fieldA.setHint(R.string.widget_address_hint);
            labelB.setText(R.string.widget_address_url);
            fieldB.setText(item.value);
            fieldB.setHint(R.string.widget_address_url_hint);
            fieldB.setSingleLine(true);
            fieldB.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            fieldB.setMinLines(1);
            fieldB.setMaxLines(1);
            setFieldHeight(fieldB, dp(50));
        } else if (WidgetStore.TODO.equals(item.type)) {
            labelA.setText(R.string.widget_todo_label);
            fieldA.setText(item.value);
            fieldA.setHint(R.string.widget_todo_hint);
            fieldA.setSingleLine(false);
            fieldA.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            fieldA.setMinLines(4);
            fieldA.setMaxLines(8);
            fieldA.setGravity(Gravity.TOP | Gravity.START);
            setFieldHeight(fieldA, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelB.setVisibility(View.GONE);
            fieldB.setVisibility(View.GONE);
        } else {
            labelA.setText(R.string.widget_note_label);
            fieldA.setText(item.value);
            fieldA.setHint(R.string.widget_note_hint);
            fieldA.setSingleLine(false);
            fieldA.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            fieldA.setMinLines(4);
            fieldA.setMaxLines(8);
            fieldA.setGravity(Gravity.TOP | Gravity.START);
            setFieldHeight(fieldA, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelB.setVisibility(View.GONE);
            fieldB.setVisibility(View.GONE);
        }

        dialog.findViewById(R.id.widget_edit_cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        dialog.findViewById(R.id.widget_edit_save).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String a = fieldA.getText().toString().trim();
                String b = fieldB.getText().toString().trim();
                if (WidgetStore.WEATHER.equals(item.type)) {
                    if (a.isEmpty()) {
                        Toast.makeText(activity, R.string.widget_weather_city_hint, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    item.title = a;
                } else if (WidgetStore.ADDRESS.equals(item.type)) {
                    if (!b.startsWith("http://") && !b.startsWith("https://")) {
                        Toast.makeText(activity, R.string.widget_address_invalid, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    item.title = a.isEmpty() ? hostOf(b) : a;
                    item.value = b;
                } else if (WidgetStore.TODO.equals(item.type)) {
                    item.value = fieldA.getText().toString();
                    item.done = "";
                } else {
                    item.value = fieldA.getText().toString();
                }
                WidgetStore.save(activity, items);
                if (WidgetStore.WEATHER.equals(item.type)) {
                    weatherErrorCity = null;
                    weatherErrorAt = 0L;
                }
                updateManagerSummaries();
                refresh();
                dialog.dismiss();
            }
        });
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                if (editDialog == dialog) editDialog = null;
            }
        });
        dialog.show();
        styleDialog(dialog, 0.92f, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void setFieldHeight(View view, int height) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params != null) {
            params.height = height;
            view.setLayoutParams(params);
        }
    }

    private void styleDialog(Dialog dialog, float widthRatio, int height) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.34f);
        int screenWidth = activity.getResources().getDisplayMetrics().widthPixels;
        window.setLayout(Math.min((int) (screenWidth * widthRatio), dp(430)), height);
        window.setGravity(Gravity.CENTER);
    }

    // -------------------------------------------------------------- weather

    private static final class Weather {
        String city = "";
        double temperature;
        String description = "";
        String place = "";
        int kind;
        double feels = Double.NaN;
        int humidity = -1;
        double wind = Double.NaN;
        double high = Double.NaN;
        double low = Double.NaN;
        long time;
    }

    private static final class GeoPlace {
        double latitude;
        double longitude;
        String note = "";
    }

    private void loadWeather(final WidgetStore.Item item) {
        if (destroyed || weatherLoading) return;
        final String city = item.title == null || item.title.trim().isEmpty()
                ? activity.getString(R.string.weather_default_city) : item.title.trim();
        final Weather cached = readWeather();
        long now = System.currentTimeMillis();
        if (cached != null && cached.city.equals(city) && now - cached.time < WEATHER_TTL_MS) {
            return;
        }
        weatherLoading = true;
        io.execute(new Runnable() {
            @Override
            public void run() {
                WeatherFetch result = null;
                try {
                    result = fetchWeather(city);
                } catch (Throwable ignored) {
                }
                final WeatherFetch fetched = result;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        weatherLoading = false;
                        if (destroyed) return;
                        if (fetched == null || fetched.weather == null) {
                            weatherErrorCity = city;
                            weatherErrorAt = System.currentTimeMillis();
                            weatherErrorCode = fetched != null && fetched.cityNotFound
                                    ? WEATHER_ERROR_CITY : WEATHER_ERROR_NETWORK;
                        } else {
                            saveWeather(fetched.weather);
                            weatherErrorCity = null;
                            weatherErrorAt = 0L;
                            weatherErrorCode = WEATHER_ERROR_NONE;
                        }
                        refresh();
                    }
                });
            }
        });
    }

    private static final class WeatherFetch {
        Weather weather;
        boolean cityNotFound;
    }

    private WeatherFetch fetchWeather(String city) throws Exception {
        WeatherFetch result = new WeatherFetch();
        GeoPlace place = resolvePlace(city);
        if (place == null) {
            result.cityNotFound = true;
            return result;
        }
        String source = SettingsStore.getWeatherSource(activity);
        Weather weather = null;
        if ("metno".equals(source)) {
            weather = fetchMetNo(place);
        } else {
            try {
                weather = fetchWttr(place);
            } catch (Throwable ignored) {
                // fall through to the secondary source
            }
            if (weather == null) weather = fetchMetNo(place);
        }
        if (weather == null) return result;
        weather.city = city;
        weather.place = place.note;
        result.weather = weather;
        return result;
    }

    private Weather fetchWttr(GeoPlace place) throws Exception {
        // wttr.in accepts a "lat,lon" path and needs no API key. Asking by coordinate
        // avoids its own weak geocoder silently picking a different place.
        String url = String.format(Locale.US,
                "https://wttr.in/%.4f,%.4f?format=j1", place.latitude, place.longitude);
        JSONObject root = new JSONObject(httpGet(url, 256 * 1024));
        JSONArray conditions = root.optJSONArray("current_condition");
        if (conditions == null || conditions.length() == 0) return null;
        JSONObject current = conditions.optJSONObject(0);
        if (current == null) return null;
        double temperature = current.optDouble("temp_C", Double.NaN);
        if (Double.isNaN(temperature)) return null;
        Weather weather = new Weather();
        weather.temperature = temperature;
        int code = current.optInt("weatherCode", -1);
        weather.description = describeWeather(code);
        weather.kind = kindFromWeatherCode(code);
        weather.feels = current.optDouble("FeelsLikeC", temperature);
        weather.humidity = current.optInt("humidity", -1);
        weather.wind = current.optDouble("windspeedKmph", Double.NaN);
        JSONArray days = root.optJSONArray("weather");
        if (days != null && days.length() > 0) {
            JSONObject day = days.optJSONObject(0);
            if (day != null) {
                weather.high = day.optDouble("maxtempC", Double.NaN);
                weather.low = day.optDouble("mintempC", Double.NaN);
            }
        }
        weather.time = System.currentTimeMillis();
        return weather;
    }

    /** Keyless fallback when wttr.in is unavailable. */
    private Weather fetchMetNo(GeoPlace place) throws Exception {
        String url = String.format(Locale.US,
                "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
                place.latitude, place.longitude);
        JSONObject root = new JSONObject(httpGet(url, 256 * 1024));
        JSONObject properties = root.optJSONObject("properties");
        JSONArray series = properties == null ? null : properties.optJSONArray("timeseries");
        if (series == null || series.length() == 0) return null;
        JSONObject first = series.optJSONObject(0);
        if (first == null) return null;
        JSONObject data = first.optJSONObject("data");
        if (data == null) return null;
        JSONObject instant = data.optJSONObject("instant");
        JSONObject details = instant == null ? null : instant.optJSONObject("details");
        if (details == null) return null;
        double temperature = details.optDouble("air_temperature", Double.NaN);
        if (Double.isNaN(temperature)) return null;
        String symbol = "";
        JSONObject next = data.optJSONObject("next_1_hours");
        if (next != null) {
            JSONObject summary = next.optJSONObject("summary");
            if (summary != null) symbol = summary.optString("symbol_code", "");
        }
        Weather weather = new Weather();
        weather.temperature = temperature;
        weather.description = describeMetNo(symbol);
        weather.kind = kindFromMetNo(symbol);
        weather.humidity = details.optInt("relative_humidity", -1);
        weather.wind = details.optDouble("wind_speed", Double.NaN);
        weather.feels = temperature;
        weather.time = System.currentTimeMillis();
        return weather;
    }

    private String describeMetNo(String symbol) {
        String code = symbol == null ? "" : symbol.toLowerCase(Locale.US);
        if (code.contains("thunder")) return activity.getString(R.string.weather_thunder);
        if (code.contains("heavysnow")) return activity.getString(R.string.weather_heavy_snow);
        if (code.contains("lightsnow")) return activity.getString(R.string.weather_light_snow);
        if (code.contains("snow")) return activity.getString(R.string.weather_snow);
        if (code.contains("sleet")) return activity.getString(R.string.weather_sleet);
        if (code.contains("heavyrain")) return activity.getString(R.string.weather_heavy_rain);
        if (code.contains("lightrain") || code.contains("drizzle")) {
            return activity.getString(R.string.weather_light_rain);
        }
        if (code.contains("rain")) return activity.getString(R.string.weather_rain);
        if (code.contains("fog")) return activity.getString(R.string.weather_fog);
        if (code.contains("partlycloudy")) return activity.getString(R.string.weather_partly_cloudy);
        if (code.contains("cloudy")) return activity.getString(R.string.weather_cloudy);
        if (code.contains("fair")) return activity.getString(R.string.weather_mostly_sunny);
        if (code.contains("clearsky")) return activity.getString(R.string.weather_sunny);
        return activity.getString(R.string.weather_unknown);
    }

    /** Resolves a city name, with a 7-day cache; null means the geocoder knows no such place. */
    private GeoPlace resolvePlace(String city) throws Exception {
        SharedPreferences prefs = activity.getSharedPreferences(WEATHER_FILE, Context.MODE_PRIVATE);
        long cachedAt = prefs.getLong("geo_time", 0L);
        if (city.equals(prefs.getString("geo_city", ""))
                && System.currentTimeMillis() - cachedAt < 7L * 24L * 60L * 60L * 1000L) {
            GeoPlace cached = new GeoPlace();
            cached.latitude = Double.longBitsToDouble(prefs.getLong("geo_lat", 0L));
            cached.longitude = Double.longBitsToDouble(prefs.getLong("geo_lon", 0L));
            cached.note = prefs.getString("geo_note", "");
            return cached;
        }
        GeoPlace place = null;
        if (city.matches("[A-Za-z]{3}")) {
            place = lookupAirport(city);
        }
        if (place == null) {
            place = geocodeCity(city);
        }
        if (place == null) return null;
        prefs.edit().putString("geo_city", city)
                .putLong("geo_lat", Double.doubleToLongBits(place.latitude))
                .putLong("geo_lon", Double.doubleToLongBits(place.longitude))
                .putString("geo_note", place.note)
                .putLong("geo_time", System.currentTimeMillis()).apply();
        return place;
    }

    private GeoPlace lookupAirport(String code) {
        try {
            String url = "https://airport-data.com/api/ap_info.json?iata="
                    + URLEncoder.encode(code.toUpperCase(Locale.US), "UTF-8");
            JSONObject root = new JSONObject(httpGet(url, 64 * 1024));
            double latitude = parseDouble(root.optString("latitude", ""));
            double longitude = parseDouble(root.optString("longitude", ""));
            String name = root.optString("name", "").trim();
            if (Double.isNaN(latitude) || Double.isNaN(longitude) || name.isEmpty()) return null;
            String location = root.optString("location", "").trim();
            String note = activity.getString(R.string.weather_airport_note,
                    name + (location.isEmpty() ? "" : " · " + location));
            GeoPlace place = new GeoPlace();
            place.latitude = latitude;
            place.longitude = longitude;
            place.note = note;
            return place;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (Throwable ignored) {
            return Double.NaN;
        }
    }

    private GeoPlace geocodeCity(String city) throws Exception {
        GeoPlace place = geocodeOnce(city);
        // Open-Meteo indexes many Chinese cities only with the 市 suffix, e.g.
        // 台北 is stored as 台北市. Retry once before declaring the city unknown.
        if (place == null && city.matches(".*[\\u4E00-\\u9FFF].*") && !city.endsWith("市")) {
            place = geocodeOnce(city + "市");
        }
        return place;
    }

    private GeoPlace geocodeOnce(String city) throws Exception {
        String url = "https://geocoding-api.open-meteo.com/v1/search?name="
                + URLEncoder.encode(city, "UTF-8") + "&count=1&language=zh&format=json";
        JSONObject root = new JSONObject(httpGet(url, 128 * 1024));
        JSONArray results = root.optJSONArray("results");
        if (results == null || results.length() == 0) return null;
        JSONObject place = results.optJSONObject(0);
        if (place == null) return null;
        double latitude = place.optDouble("latitude", Double.NaN);
        double longitude = place.optDouble("longitude", Double.NaN);
        if (Double.isNaN(latitude) || Double.isNaN(longitude)) return null;
        GeoPlace result = new GeoPlace();
        result.latitude = latitude;
        result.longitude = longitude;
        return result;
    }

    /** Maps the WWO condition codes returned by wttr.in to short Chinese labels. */
    private static final int KIND_UNKNOWN = 0;
    private static final int KIND_SUN = 1;
    private static final int KIND_CLOUD = 2;
    private static final int KIND_RAIN = 3;
    private static final int KIND_SNOW = 4;
    private static final int KIND_THUNDER = 5;
    private static final int KIND_FOG = 6;

    private int kindFromWeatherCode(int code) {
        switch (code) {
            case 113: return KIND_SUN;
            case 116: case 119: case 122: return KIND_CLOUD;
            case 143: case 248: case 260: return KIND_FOG;
            case 176: case 263: case 266: case 293: case 296: case 299:
            case 302: case 305: case 308: case 353: case 356: case 359: return KIND_RAIN;
            case 179: case 182: case 185: case 227: case 230: case 320: case 323:
            case 326: case 329: case 332: case 335: case 338: case 350: case 368:
            case 371: case 374: case 377: return KIND_SNOW;
            case 200: case 386: case 389: case 392: case 395: return KIND_THUNDER;
            default: return KIND_UNKNOWN;
        }
    }

    private int kindFromMetNo(String symbol) {
        String code = symbol == null ? "" : symbol.toLowerCase(Locale.US);
        if (code.contains("thunder")) return KIND_THUNDER;
        if (code.contains("snow") || code.contains("sleet")) return KIND_SNOW;
        if (code.contains("rain") || code.contains("drizzle")) return KIND_RAIN;
        if (code.contains("fog")) return KIND_FOG;
        if (code.contains("cloud")) return KIND_CLOUD;
        if (code.contains("fair") || code.contains("clearsky")) return KIND_SUN;
        return KIND_UNKNOWN;
    }

    private String describeWeather(int code) {
        switch (code) {
            case 113: return activity.getString(R.string.weather_sunny);
            case 116: return activity.getString(R.string.weather_mostly_sunny);
            case 119: return activity.getString(R.string.weather_partly_cloudy);
            case 122: return activity.getString(R.string.weather_cloudy);
            case 143: case 248: case 260: return activity.getString(R.string.weather_fog);
            case 176: case 263: case 266: case 293: case 296: case 353: return activity.getString(R.string.weather_light_rain);
            case 299: case 302: case 356: return activity.getString(R.string.weather_rain);
            case 305: case 308: case 359: return activity.getString(R.string.weather_heavy_rain);
            case 179: case 323: case 326: case 368: return activity.getString(R.string.weather_light_snow);
            case 329: case 332: case 371: return activity.getString(R.string.weather_snow);
            case 335: case 338: return activity.getString(R.string.weather_heavy_snow);
            case 182: case 185: case 281: case 284: case 311: case 314:
            case 317: case 320: case 362: case 365: case 374: case 377:
                return activity.getString(R.string.weather_sleet);
            case 200: case 386: case 389: case 392: case 395: return activity.getString(R.string.weather_thunder);
            case 227: case 230: return activity.getString(R.string.weather_blizzard);
            case 350: return activity.getString(R.string.weather_ice);
            default: return activity.getString(R.string.weather_unknown);
        }
    }

    private static String httpGet(String url, int max) throws Exception {
        HttpURLConnection connection = null;
        InputStream input = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
            connection.setRequestProperty("User-Agent", "DeepExplorer/1.9");
            input = connection.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int total = 0;
            int n;
            while (total < max && (n = input.read(buffer)) > 0) {
                out.write(buffer, 0, n);
                total += n;
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            if (input != null) try { input.close(); } catch (Throwable ignored) { }
            if (connection != null) try { connection.disconnect(); } catch (Throwable ignored) { }
        }
    }

    private Weather readWeather() {
        SharedPreferences prefs = activity.getSharedPreferences(WEATHER_FILE, Context.MODE_PRIVATE);
        String city = prefs.getString("city", "");
        long time = prefs.getLong("time", 0L);
        if (city == null || city.isEmpty() || time <= 0L) return null;
        Weather weather = new Weather();
        weather.city = city;
        weather.temperature = Double.longBitsToDouble(prefs.getLong("temp_bits", 0L));
        weather.description = prefs.getString("desc", "");
        weather.place = prefs.getString("place", "");
        weather.kind = prefs.getInt("kind", 0);
        weather.feels = prefs.getFloat("feels", Float.NaN);
        weather.humidity = prefs.getInt("humidity", -1);
        weather.wind = prefs.getFloat("wind", Float.NaN);
        weather.high = prefs.getFloat("high", Float.NaN);
        weather.low = prefs.getFloat("low", Float.NaN);
        weather.time = time;
        return weather;
    }

    private void saveWeather(Weather weather) {
        activity.getSharedPreferences(WEATHER_FILE, Context.MODE_PRIVATE).edit()
                .putString("city", weather.city)
                .putLong("temp_bits", Double.doubleToLongBits(weather.temperature))
                .putString("desc", weather.description)
                .putString("place", weather.place)
                .putInt("kind", weather.kind)
                .putFloat("feels", (float) weather.feels)
                .putInt("humidity", weather.humidity)
                .putFloat("wind", (float) weather.wind)
                .putFloat("high", (float) weather.high)
                .putFloat("low", (float) weather.low)
                .putLong("time", weather.time)
                .apply();
    }

    // --------------------------------------------------------------- helper

    private void applyTypeface(View view) {
        if (view == null) return;
        if (view instanceof TextView) {
            TextView textView = (TextView) view;
            boolean medium = textView.getTypeface() != null && textView.getTypeface().isBold();
            textView.setTypeface(medium ? Typeface.create(typeface, Typeface.BOLD) : typeface);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) applyTypeface(group.getChildAt(i));
        }
    }

    private int dp(float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                activity.getResources().getDisplayMetrics());
    }
}
