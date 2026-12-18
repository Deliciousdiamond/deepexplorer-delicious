package com.deliciousdiamond.deepexplorer;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

public final class WeatherWidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        DesktopWidgets.updateWeather(context);
    }

    @Override
    public void onEnabled(Context context) {
        DesktopWidgets.updateWeather(context);
    }
}
