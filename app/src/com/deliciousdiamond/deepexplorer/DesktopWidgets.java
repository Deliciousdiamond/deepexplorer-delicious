package com.deliciousdiamond.deepexplorer;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** Pushes cached home-widget data into the launcher AppWidgets. */
final class DesktopWidgets {
    private DesktopWidgets() {
    }

    static void updateAll(Context context) {
        updateWeather(context);
        updateQuote(context);
        updateNote(context);
        updateTodo(context);
        updatePomodoro(context);
    }

    static void updateWeather(Context c) {
        int[] ids = ids(c, WeatherWidgetProvider.class);
        if (ids.length == 0) return;
        SharedPreferences p = c.getSharedPreferences("deepexplorer_weather", Context.MODE_PRIVATE);
        String city = p.getString("city", "");
        double temp = Double.longBitsToDouble(p.getLong("temp_bits", 0L));
        String desc = p.getString("desc", "");
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_weather);
            v.setTextViewText(R.id.widget_city, city.isEmpty() ? c.getString(R.string.widget_weather) : city);
            v.setTextViewText(R.id.widget_temp, city.isEmpty() ? "--°" : Math.round(temp) + "°");
            v.setTextViewText(R.id.widget_desc, desc.isEmpty() ? c.getString(R.string.pomodoro_tap) : desc);
            v.setOnClickPendingIntent(R.id.widget_temp, open(c));
            AppWidgetManager.getInstance(c).updateAppWidget(id, v);
        }
    }

    static void updateQuote(Context c) {
        int[] ids = ids(c, QuoteWidgetProvider.class);
        if (ids.length == 0) return;
        String text = c.getString(R.string.widget_quote_hint);
        String by = "";
        try {
            SharedPreferences p = c.getSharedPreferences("deepexplorer_quotes", Context.MODE_PRIVATE);
            JSONArray array = new JSONArray(p.getString("cache", "[]"));
            if (array.length() > 0) {
                int index = Math.max(0, p.getInt("index", 0)) % array.length();
                JSONObject item = array.optJSONObject(index);
                if (item != null) {
                    text = item.optString("t", text);
                    String who = item.optString("w", "");
                    String from = item.optString("f", "");
                    by = !who.isEmpty() && !from.isEmpty() ? "—— " + who + "《" + from + "》"
                            : (!who.isEmpty() ? "—— " + who : (!from.isEmpty() ? "—— " + from : ""));
                }
            }
        } catch (Throwable ignored) {
        }
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_quote);
            v.setTextViewText(R.id.widget_quote_text, text);
            v.setTextViewText(R.id.widget_quote_by, by);
            v.setOnClickPendingIntent(R.id.widget_quote_text, open(c));
            AppWidgetManager.getInstance(c).updateAppWidget(id, v);
        }
    }

    static void updateNote(Context c) {
        int[] ids = ids(c, NoteWidgetProvider.class);
        if (ids.length == 0) return;
        WidgetStore.Item item = WidgetStore.find(WidgetStore.load(c), WidgetStore.NOTE);
        String body = item == null || item.value == null ? "" : item.value.trim();
        if (body.isEmpty()) body = c.getString(R.string.widget_note_empty);
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_note);
            v.setTextViewText(R.id.widget_note_text, body);
            v.setOnClickPendingIntent(R.id.widget_note_text, open(c));
            AppWidgetManager.getInstance(c).updateAppWidget(id, v);
        }
    }

    static void updateTodo(Context c) {
        int[] ids = ids(c, TodoWidgetProvider.class);
        if (ids.length == 0) return;
        WidgetStore.Item item = WidgetStore.find(WidgetStore.load(c), WidgetStore.TODO);
        StringBuilder out = new StringBuilder();
        int shown = 0;
        if (item != null && item.value != null) {
            String[] lines = item.value.split("\\n");
            for (int i = 0; i < lines.length && shown < 4; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) continue;
                boolean done = isDone(item.done, i);
                if (out.length() > 0) out.append('\n');
                out.append(done ? "✓ " : "○ ").append(line);
                shown++;
            }
        }
        if (out.length() == 0) out.append(c.getString(R.string.widget_todo_empty));
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_todo);
            v.setTextViewText(R.id.widget_todo_text, out.toString());
            v.setOnClickPendingIntent(R.id.widget_todo_text, open(c));
            AppWidgetManager.getInstance(c).updateAppWidget(id, v);
        }
    }

    static void updatePomodoro(Context c) {
        int[] ids = ids(c, PomodoroWidgetProvider.class);
        if (ids.length == 0) return;
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_pomodoro);
            v.setTextViewText(R.id.widget_pomodoro_time, Pomodoro.formatted());
            v.setTextViewText(R.id.widget_pomodoro_status,
                    Pomodoro.running ? c.getString(R.string.pomodoro_running) : c.getString(R.string.pomodoro_tap));
            v.setOnClickPendingIntent(R.id.widget_pomodoro_time, open(c));
            AppWidgetManager.getInstance(c).updateAppWidget(id, v);
        }
    }

    private static int[] ids(Context c, Class<? extends AppWidgetProvider> cls) {
        try {
            return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, cls));
        } catch (Throwable t) {
            return new int[0];
        }
    }

    private static PendingIntent open(Context c) {
        Intent intent = new Intent(c, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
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
}
