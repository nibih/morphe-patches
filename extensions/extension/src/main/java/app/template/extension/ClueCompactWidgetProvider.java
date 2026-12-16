package app.template.extension;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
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
        int titleId = context.getResources().getIdentifier("clue_compact_title", "id", pkg);
        int subtitleId = context.getResources().getIdentifier("clue_compact_subtitle", "id", pkg);
        int badgeId = context.getResources().getIdentifier("clue_compact_badge", "id", pkg);
        if (layoutId == 0) return;

        ClueWidgetBridge.Snapshot snap = ClueWidgetBridge.computeSnapshot(context);
        for (int id : ids) {
            RemoteViews views = new RemoteViews(pkg, layoutId);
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
