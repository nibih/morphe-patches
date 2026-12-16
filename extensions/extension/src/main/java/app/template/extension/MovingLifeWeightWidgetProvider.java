package app.template.extension;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

/**
 * Full-width MovingLife Weight & 7-day EMA Trend home-screen widget.
 */
@SuppressWarnings("unused")
public class MovingLifeWeightWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateWidgets(context, appWidgetManager, appWidgetIds);
    }

    @Override
    public void onAppWidgetOptionsChanged(
            Context context,
            AppWidgetManager appWidgetManager,
            int appWidgetId,
            Bundle newOptions
    ) {
        updateWidgets(context, appWidgetManager, new int[]{appWidgetId});
    }

    public static void updateAll(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, MovingLifeWeightWidgetProvider.class));
            if (ids != null && ids.length > 0) {
                updateWidgets(context, mgr, ids);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void updateWidgets(Context context, AppWidgetManager mgr, int[] ids) {
        MovingLifeWidgetBridge.bootstrapFromLocalDb(context);
        String pkg = context.getPackageName();
        int layoutId = context.getResources().getIdentifier("ml_weight_widget", "layout", pkg);
        int rootId = context.getResources().getIdentifier("ml_widget_root", "id", pkg);
        int bgId = context.getResources().getIdentifier("ml_widget_bg", "id", pkg);
        int weightId = context.getResources().getIdentifier("ml_widget_weight", "id", pkg);
        int deltaId = context.getResources().getIdentifier("ml_widget_delta", "id", pkg);
        int dateId = context.getResources().getIdentifier("ml_widget_date", "id", pkg);
        int metricsId = context.getResources().getIdentifier("ml_widget_metrics", "id", pkg);
        int chartId = context.getResources().getIdentifier("ml_widget_chart", "id", pkg);
        if (layoutId == 0) return;

        MovingLifeWidgetBridge.Snapshot snap = MovingLifeWidgetBridge.computeSnapshot(context);
        boolean dark = MovingLifeWidgetBridge.isDarkMode(context);
        int bgRes = context.getResources().getIdentifier(dark ? "ml_bg_dark" : "ml_bg_light", "drawable", pkg);
        int titleColor = dark ? 0xFFFCFCF8 : 0xFF2B2B28;
        int subColor = dark ? 0xB8FCFCF8 : 0xFF6E6A65;
        int accentColor = dark ? 0xFF5CC8E8 : 0xFF1C7898;
        float density = context.getResources().getDisplayMetrics().density;

        for (int id : ids) {
            Bundle opts = mgr.getAppWidgetOptions(id);
            int widthDp = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300) : 300;
            int heightDp = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110) : 110;
            if (widthDp <= 0) widthDp = 300;
            if (heightDp <= 0) heightDp = 110;

            float chartWdp = Math.max(widthDp - 32f, 160f);
            float chartHdp = heightDp >= 140 ? 42f : 30f;
            float scale = Math.min(density, 720f / chartWdp);
            int chartW = Math.max(240, Math.round(chartWdp * scale));
            int chartH = Math.max(44, Math.round(chartHdp * scale));
            Bitmap spark = chartId != 0 ? MovingLifeWidgetBridge.renderSparkline(snap.history, dark, chartW, chartH) : null;

            RemoteViews views = new RemoteViews(pkg, layoutId);
            if (bgId != 0 && bgRes != 0) views.setImageViewResource(bgId, bgRes);
            if (chartId != 0 && spark != null) views.setImageViewBitmap(chartId, spark);

            if (weightId != 0) {
                views.setTextViewText(weightId, snap.weightText);
                views.setTextColor(weightId, titleColor);
                views.setTextViewTextSize(weightId, TypedValue.COMPLEX_UNIT_SP, widthDp >= 320 ? 22f : 19f);
            }
            if (deltaId != 0) {
                if (snap.deltaText != null && !snap.deltaText.isEmpty()) {
                    views.setViewVisibility(deltaId, View.VISIBLE);
                    views.setTextViewText(deltaId, snap.deltaText);
                    views.setTextColor(deltaId, accentColor);
                } else {
                    views.setViewVisibility(deltaId, View.GONE);
                }
            }
            if (dateId != 0) {
                views.setTextViewText(dateId, snap.dateText);
                views.setTextColor(dateId, subColor);
            }
            if (metricsId != 0) {
                views.setTextViewText(metricsId, snap.metricsLine);
                views.setTextColor(metricsId, subColor);
            }
            if (rootId != 0) views.setOnClickPendingIntent(rootId, MovingLifeWidgetBridge.createLaunchIntent(context));
            mgr.updateAppWidget(id, views);
        }
    }
}
