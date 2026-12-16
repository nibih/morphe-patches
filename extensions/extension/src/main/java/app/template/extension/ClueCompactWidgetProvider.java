package app.template.extension;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.RemoteViews;

/**
 * Compact 2x1 / 4x1 home-screen widget displaying cycle day, next period countdown,
 * and today's predicted symptoms (when available).
 */
@SuppressWarnings("unused")
public class ClueCompactWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateWidgets(context, appWidgetManager, appWidgetIds);
    }

    public static void updateAll(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, ClueCompactWidgetProvider.class));
            if (ids != null && ids.length > 0) {
                updateWidgets(context, mgr, ids);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void updateWidgets(Context context, AppWidgetManager mgr, int[] ids) {
        String pkg = context.getPackageName();
        int layoutId = context.getResources().getIdentifier("clue_compact_widget", "layout", pkg);
        int rootId = context.getResources().getIdentifier("clue_compact_root", "id", pkg);
        int ringId = context.getResources().getIdentifier("clue_compact_ring", "id", pkg);
        int barId = context.getResources().getIdentifier("clue_compact_bar", "id", pkg);
        int titleId = context.getResources().getIdentifier("clue_compact_title", "id", pkg);
        int subtitleId = context.getResources().getIdentifier("clue_compact_subtitle", "id", pkg);
        int badgeId = context.getResources().getIdentifier("clue_compact_badge", "id", pkg);
        if (layoutId == 0) return;

        ClueWidgetBridge.Snapshot snap = ClueWidgetBridge.computeSnapshot(context);
        String theme = ClueWidgetBridge.readTheme(context);
        Bitmap ringBmp = ringId != 0 ? ClueWidgetGraphs.renderCycleRing(snap, theme, 128, false) : null;
        Bitmap barBmp = barId != 0 ? ClueWidgetGraphs.renderTimelineBar(snap, theme, 420, 18) : null;

        for (int id : ids) {
            RemoteViews views = new RemoteViews(pkg, layoutId);
            if (ringId != 0 && ringBmp != null) views.setImageViewBitmap(ringId, ringBmp);
            if (barId != 0 && barBmp != null) views.setImageViewBitmap(barId, barBmp);
            if (titleId != 0) views.setTextViewText(titleId, snap.compactTitle);
            if (subtitleId != 0) views.setTextViewText(subtitleId, snap.compactSubtitle);
            if (badgeId != 0) {
                if (snap.phaseBadge != null && !snap.phaseBadge.isEmpty()) {
                    views.setViewVisibility(badgeId, View.VISIBLE);
                    views.setTextViewText(badgeId, snap.phaseBadge);
                } else {
                    views.setViewVisibility(badgeId, View.GONE);
                }
            }
            if (rootId != 0) views.setOnClickPendingIntent(rootId, ClueWidgetBridge.createLaunchIntent(context));
            mgr.updateAppWidget(id, views);
        }
    }
}
