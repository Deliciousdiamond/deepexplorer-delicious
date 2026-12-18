package com.deliciousdiamond.deepexplorer;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

public final class QuoteWidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        DesktopWidgets.updateQuote(context);
    }

    @Override
    public void onEnabled(Context context) {
        DesktopWidgets.updateQuote(context);
    }
}
