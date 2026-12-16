package app.template.extension;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Caches Clue's cycle and symptom prediction data into SharedPreferences so custom
 * home-screen widgets stay live without touching obfuscated DB internals.
 */
@SuppressWarnings("unused")
public class ClueWidgetBridge {

    private static final String PREFS_NAME = "clue_better_widgets";
    private static final String KEY_CYCLE_START = "cycle_start";
    private static final String KEY_CYCLE_END = "cycle_end";
    private static final String KEY_CYCLE_LENGTH = "cycle_length";
    private static final String KEY_PERIOD_LENGTH = "period_length";
    private static final String KEY_PREDICTIONS = "symptom_predictions";

    private static final Pattern CYCLE_START_RE = Pattern.compile("Cycle\\(start=(\\d{4}-\\d{2}-\\d{2})");
    private static final Pattern CYCLE_END_RE = Pattern.compile(", end=(\\d{4}-\\d{2}-\\d{2})");
    private static final Pattern CYCLE_LEN_RE = Pattern.compile("cycleLength=(\\d+)");
    private static final Pattern PERIOD_LEN_RE = Pattern.compile("periodLength=(\\d+)");
    private static final Pattern PRED_RANGE_RE =
            Pattern.compile("PredictionRange\\(type=([^,\\)]+),\\s*startDay=(\\d+),\\s*endDay=(\\d+)\\)");

    private static volatile Context appContext;

    public static void init(Context context) {
        if (context != null) {
            appContext = context.getApplicationContext();
        }
    }

    public static void onCurrentCycle(Object response) {
        try {
            Context ctx = appContext;
            if (ctx == null || response == null) return;

            String text = String.valueOf(response);
            SharedPreferences.Editor ed = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
            boolean changed = false;

            Matcher mStart = CYCLE_START_RE.matcher(text);
            if (mStart.find()) {
                ed.putString(KEY_CYCLE_START, mStart.group(1));
                changed = true;
            }
            Matcher mEnd = CYCLE_END_RE.matcher(text);
            if (mEnd.find()) {
                ed.putString(KEY_CYCLE_END, mEnd.group(1));
                changed = true;
            }
            Matcher mLen = CYCLE_LEN_RE.matcher(text);
            if (mLen.find()) {
                ed.putInt(KEY_CYCLE_LENGTH, Integer.parseInt(mLen.group(1)));
                changed = true;
            }
            Matcher mPer = PERIOD_LEN_RE.matcher(text);
            if (mPer.find()) {
                ed.putInt(KEY_PERIOD_LENGTH, Integer.parseInt(mPer.group(1)));
                changed = true;
            }

            if (changed) {
                ed.apply();
                refreshAllWidgets(ctx);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onSymptomPredictions(Object response) {
        try {
            Context ctx = appContext;
            if (ctx == null || response == null) return;

            String text = String.valueOf(response);
            Matcher m = PRED_RANGE_RE.matcher(text);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                if (sb.length() > 0) sb.append('|');
                sb.append(m.group(1).trim())
                        .append(':')
                        .append(m.group(2))
                        .append(':')
                        .append(m.group(3));
            }
            if (sb.length() > 0) {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_PREDICTIONS, sb.toString())
                        .apply();
                refreshAllWidgets(ctx);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void refreshAllWidgets(Context context) {
        if (context == null) return;
        ClueCompactWidgetProvider.updateAll(context);
        ClueDiscreetWidgetProvider.updateAll(context);
    }

    public static PendingIntent createLaunchIntent(Context context) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (intent == null) {
            intent = new Intent();
            intent.setClassName(context.getPackageName(), "com.helloclue.ui.MainActivity");
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(context, 0, intent, flags);
    }

    public static final class Snapshot {
        public final String compactTitle;
        public final String compactSubtitle;
        public final String discreetText;

        Snapshot(String compactTitle, String compactSubtitle, String discreetText) {
            this.compactTitle = compactTitle;
            this.compactSubtitle = compactSubtitle;
            this.discreetText = discreetText;
        }
    }

    public static Snapshot computeSnapshot(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String startStr = prefs.getString(KEY_CYCLE_START, null);
            if (startStr == null) {
                return new Snapshot("Clue", "Open Clue once to sync", "--");
            }

            LocalDate start = LocalDate.parse(startStr);
            LocalDate today = LocalDate.now();
            int cycleDay = (int) ChronoUnit.DAYS.between(start, today) + 1;
            if (cycleDay < 1) cycleDay = 1;

            int cycleLen = prefs.getInt(KEY_CYCLE_LENGTH, 28);
            int periodLen = prefs.getInt(KEY_PERIOD_LENGTH, 5);

            String endStr = prefs.getString(KEY_CYCLE_END, null);
            LocalDate nextPeriod = null;
            if (endStr != null) {
                try {
                    LocalDate endDate = LocalDate.parse(endStr);
                    if (!endDate.isBefore(start)) {
                        nextPeriod = endDate.plusDays(1);
                    }
                } catch (Throwable ignored) {
                }
            }
            if (nextPeriod == null) {
                nextPeriod = start.plusDays(Math.max(cycleLen, 15));
            }

            long daysUntil = ChronoUnit.DAYS.between(today, nextPeriod);

            String title;
            String discreet;
            if (cycleDay <= periodLen) {
                int left = Math.max(periodLen - cycleDay, 0);
                title = left > 0
                        ? "Period Day " + cycleDay + " \u00B7 " + left + "d left"
                        : "Period Day " + cycleDay;
                discreet = "P" + cycleDay;
            } else if (daysUntil > 0) {
                title = "Cycle Day " + cycleDay + " \u00B7 Period in " + daysUntil + "d";
                discreet = "D" + cycleDay + " \u00B7 -" + daysUntil + "d";
            } else if (daysUntil == 0) {
                title = "Cycle Day " + cycleDay + " \u00B7 Period expected today";
                discreet = "D" + cycleDay + " \u00B7 0d";
            } else {
                long late = -daysUntil;
                title = "Cycle Day " + cycleDay + " \u00B7 " + late + "d late";
                discreet = "D" + cycleDay + " \u00B7 +" + late + "d";
            }

            String preds = formatMatchingPredictions(prefs.getString(KEY_PREDICTIONS, null), cycleDay);
            String subtitle = preds != null
                    ? "Predicted: " + preds
                    : "Avg " + cycleLen + "d cycle \u00B7 " + periodLen + "d period";

            return new Snapshot(title, subtitle, discreet);
        } catch (Throwable t) {
            return new Snapshot("Clue", "Tap to open", "--");
        }
    }

    private static String formatMatchingPredictions(String raw, int cycleDay) {
        if (raw == null || raw.isEmpty()) return null;
        Set<String> matched = new LinkedHashSet<>();
        for (String entry : raw.split("\\|")) {
            String[] parts = entry.split(":");
            if (parts.length != 3) continue;
            try {
                int s = Integer.parseInt(parts[1]);
                int e = Integer.parseInt(parts[2]);
                if (cycleDay >= s && cycleDay <= e) {
                    matched.add(prettifyLabel(parts[0]));
                    if (matched.size() >= 3) break;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        if (matched.isEmpty()) return null;
        List<String> list = new ArrayList<>(matched);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(list.get(i));
        }
        return out.toString();
    }

    private static String prettifyLabel(String raw) {
        String spaced = raw.replace('_', ' ').replace('-', ' ').trim();
        if (spaced.isEmpty()) return raw;
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }
}
