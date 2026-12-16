package app.template.extension;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.RemoteViews;

/**
 * 4x2 home-screen dashboard widget displaying cycle day, active phase, next period date,
 * fertile/ovulation window, and today's predicted symptoms.
 */
@SuppressWarnings("unused")
public class ClueDashboardWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateWidgets(context, appWidgetManager, appWidgetIds);
    }

    public static void updateAll(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, ClueDashboardWidgetProvider.class));
            if (ids != null && ids.length > 0) {
                updateWidgets(context, mgr, ids);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void updateWidgets(Context context, AppWidgetManager mgr, int[] ids) {
        String pkg = context.getPackageName();
        int layoutId = context.getResources().getIdentifier("clue_dashboard_widget", "layout", pkg);
        int rootId = context.getResources().getIdentifier("clue_dash_root", "id", pkg);
        int ringId = context.getResources().getIdentifier("clue_dash_ring", "id", pkg);
        int barId = context.getResources().getIdentifier("clue_dash_bar", "id", pkg);
        int headerId = context.getResources().getIdentifier("clue_dash_header", "id", pkg);
        int badgeId = context.getResources().getIdentifier("clue_dash_badge", "id", pkg);
        int periodId = context.getResources().getIdentifier("clue_dash_period", "id", pkg);
        int fertileId = context.getResources().getIdentifier("clue_dash_fertile", "id", pkg);
        int footerId = context.getResources().getIdentifier("clue_dash_footer", "id", pkg);
        if (layoutId == 0) return;

        ClueWidgetBridge.Snapshot snap = ClueWidgetBridge.computeSnapshot(context);
        String theme = ClueWidgetBridge.readTheme(context);
        Bitmap ringBmp = ringId != 0 ? ClueWidgetGraphs.renderCycleRing(snap, theme, 240, true) : null;
        Bitmap barBmp = barId != 0 ? ClueWidgetGraphs.renderTimelineBar(snap, theme, 480, 20) : null;

        for (int id : ids) {
            RemoteViews views = new RemoteViews(pkg, layoutId);
            if (ringId != 0 && ringBmp != null) views.setImageViewBitmap(ringId, ringBmp);
            if (barId != 0 && barBmp != null) views.setImageViewBitmap(barId, barBmp);
            if (headerId != 0) views.setTextViewText(headerId, snap.dashHeader);
            if (badgeId != 0) {
                if (snap.phaseBadge != null && !snap.phaseBadge.isEmpty()) {
                    views.setViewVisibility(badgeId, View.VISIBLE);
                    views.setTextViewText(badgeId, snap.phaseBadge);
                } else {
                    views.setViewVisibility(badgeId, View.GONE);
                }
            }
            if (periodId != 0) views.setTextViewText(periodId, snap.dashPeriodLine);
            if (fertileId != 0) views.setTextViewText(fertileId, snap.dashFertileLine);
            if (footerId != 0) views.setTextViewText(footerId, snap.dashFooterLine);
            if (rootId != 0) views.setOnClickPendingIntent(rootId, ClueWidgetBridge.createLaunchIntent(context));
            mgr.updateAppWidget(id, views);
        }
    }
}
