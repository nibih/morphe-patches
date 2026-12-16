package app.template.extension;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Provides MovingLife's Smart Plan Coach, Fun Body Ages (Metabolic/Bone/Muscle),
 * and Clinical Physiology (Cardiac Index, Mosteller BSA, FFMI, SMI, Zone 2 HR, 4-Compartment %)
 * as an in-app overlay on PlanActivity and WeightReportActivity.
 */
@SuppressWarnings("unused")
public class MovingLifePlansBridge {

    private static final String PILL_TAG = "ml_insights_coach_pill";
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    public static void onPlanLoaded(Object planObj) {
        if (planObj == null) return;
        try {
            int completed = getIntField(planObj, "completed", 0);
            if (completed != 0) return;

            float wStart = getFloatField(planObj, "weightStart", 0f);
            float wTarget = getFloatField(planObj, "weightTarget", 0f);
            if (wStart <= 5f) wStart = getFloatField(planObj, "weight", 0f);
            float fStart = getFloatField(planObj, "fatStart", 0f);
            if (fStart <= 1f) fStart = getFloatField(planObj, "fat", 0f);
            float fTarget = getFloatField(planObj, "fatTarget", 0f);
            long startSec = normalizeSec(getLongField(planObj, "startTime", 0L));
            long endSec = normalizeSec(getLongField(planObj, "endTime", 0L));

            if (wTarget > 10f || fTarget > 2f) {
                MovingLifeWidgetBridge.recordActivePlan(wStart, wTarget, fStart, fTarget, startSec, endSec);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void attachCoachOverlay(final Activity activity) {
        if (activity == null) return;
        try {
            MovingLifeWidgetBridge.init(activity);
            final View contentView = activity.findViewById(android.R.id.content);
            if (!(contentView instanceof FrameLayout)) return;
            final FrameLayout root = (FrameLayout) contentView;
            root.post(new Runnable() {
                @Override
                public void run() {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (root.findViewWithTag(PILL_TAG) != null) return;

                    TextView pill = new TextView(activity);
                    pill.setTag(PILL_TAG);
                    pill.setText("Insights & Coach");
                    pill.setTextColor(0xFFFFFFFF);
                    pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    pill.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                    pill.setPadding(dp(activity, 14), dp(activity, 9), dp(activity, 14), dp(activity, 9));
                    pill.setElevation(dp(activity, 4));

                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(dp(activity, 20));
                    bg.setColor(0xFF1C7898);
                    pill.setBackground(bg);

                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.BOTTOM | Gravity.END
                    );
                    lp.rightMargin = dp(activity, 16);
                    lp.bottomMargin = dp(activity, 76);

                    pill.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showCoachDialog(activity);
                        }
                    });
                    root.addView(pill, lp);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void showCoachDialog(Activity activity) {
        MovingLifeWidgetBridge.InsightsSnapshot s = MovingLifeWidgetBridge.readInsightsSnapshot(activity);
        boolean dark = (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        int bgColor = dark ? 0xFF1B1B20 : 0xFFFCFCF8;
        int tileColor = dark ? 0xFF26262D : 0xFFF3F1EB;
        int textColor = dark ? 0xFFFCFCF8 : 0xFF2B2B28;
        int mutedColor = dark ? 0x99FCFCF8 : 0xFF78746E;
        int accentColor = dark ? 0xFF5CC8E8 : 0xFF1C7898;

        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(bgColor);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 16));
        scroll.addView(root);

        addSectionHeader(activity, root, "6 BODY AGES & SCORE", mutedColor);
        if (s.weightKg <= 5f) {
            addTile(activity, root, tileColor, textColor, mutedColor,
                    "No weigh-in synced yet",
                    "Step on your scale or open History once to populate Body Ages, Cardiac Index, Benchmarks, and Plan Coach.");
        } else {
            int overallBodyAge = s.bodyAge > 0 ? s.bodyAge : s.metabolicAge;
            int ageDiff = overallBodyAge - s.chronoAge;
            String ageDeltaStr = ageDiff == 0 ? "Same as real age" : (ageDiff < 0 ? ((-ageDiff) + " yrs younger") : (ageDiff + " yrs older"));
            addTile(activity, root, tileColor, accentColor, textColor,
                    String.format(Locale.US, "Body Score: %d / 100   \u00B7   Body Age: %d yrs (%s)",
                            s.bodyScore, overallBodyAge, ageDeltaStr),
                    String.format(Locale.US, "Metabolic: %d yrs   \u00B7   Muscle: %d yrs   \u00B7   Bone: %d yrs\nHydration: %d yrs   \u00B7   Cardio: %d yrs   \u00B7   Real: %d yrs",
                            s.metabolicAge, s.muscleAge, s.boneAge, s.hydrationAge, s.cardioAge, s.chronoAge));

            addSectionHeader(activity, root, "COMPARATIVE BENCHMARKS & ARCHETYPE", mutedColor);
            String archetype = classifyArchetype(s.fatPct, s.normFfmi, s.sex);
            float ffmiCeiling = s.sex == 1 ? 25.0f : 21.0f;
            int ceilingPct = Math.max(10, Math.min(100, Math.round((s.normFfmi / ffmiCeiling) * 100f)));
            addTile(activity, root, tileColor, textColor, mutedColor,
                    String.format(Locale.US, "Archetype: %s   \u00B7   Muscle/Fat Ratio: %.2fx",
                            archetype, s.muscleToFatRatio),
                    String.format(Locale.US, "Leaner than %d%% of peers (Top %d%%)   \u00B7   FFMI Top %d%% (%d%% of nat. ceiling)\nDaily Hydration Target: %.1f L/day",
                            100 - s.bodyFatPercentile, s.bodyFatPercentile, s.ffmiPercentile, ceilingPct, s.waterTargetL));

            addSectionHeader(activity, root, "SYMMETRY, WATER RETENTION & FUN FACTS", mutedColor);
            String bloatStatus = s.ecwTbwRatio <= 0.375f ? "Very lean / dry"
                    : (s.ecwTbwRatio <= 0.392f ? "Balanced hydration" : "Holding extra water");
            String symLine = (s.armSymPct > 0f && s.legSymPct > 0f)
                    ? String.format(Locale.US, "Arm Symmetry: %.1f%%   \u00B7   Leg Symmetry: %.1f%%", s.armSymPct, s.legSymPct)
                    : "Segmental Symmetry: Weigh in with 8-electrode handle for L/R balance";
            int tdeeEst = s.amr > 0 ? s.amr : Math.round(s.bmr * 1.375f);
            float walkHours = tdeeEst / 280.0f;
            String funLine = String.format(Locale.US, "Daily burn (%d kcal) \u2248 %.1f hrs of brisk walking", tdeeEst, walkHours);
            addTile(activity, root, tileColor, textColor, mutedColor,
                    String.format(Locale.US, "Water Retention (ECW/TBW): %.3f (%s)", s.ecwTbwRatio, bloatStatus),
                    symLine + "\n" + funLine);

            addSectionHeader(activity, root, "CLINICAL PHYSIOLOGY", mutedColor);
            addTile(activity, root, tileColor, textColor, mutedColor,
                    String.format(Locale.US, "Cardiac Index: %.2f L/min/m\u00B2   \u00B7   Mosteller BSA: %.2f m\u00B2",
                            s.cardiacIndex, s.bsa),
                    String.format(Locale.US, "Norm FFMI: %.1f   \u00B7   SMI: %.2f kg/m\u00B2   \u00B7   Zone 2 HR: %d\u2013%d bpm",
                            s.normFfmi, s.smi, s.hrLow, s.hrHigh));

            addTile(activity, root, tileColor, textColor, mutedColor,
                    String.format(Locale.US, "4-Compartment Conservation (FFM %.1f kg)", s.ffmKg),
                    String.format(Locale.US, "Fat %.1f%%   \u00B7   Water %.1f%%   \u00B7   Protein %.1f%%   \u00B7   Bone %.1f%%",
                            s.fatPct, s.waterPct, s.proteinPct, s.bonePct));

            addSectionHeader(activity, root, "SMART PLAN COACH", mutedColor);
            int tdee = s.amr > 0 ? s.amr : Math.round(s.bmr * 1.375f);
            int proteinG = Math.max(60, Math.round(s.ffmKg * 2.0f));

            if (s.planWeightTarget > 10f && s.planEndSec > 0L) {
                long nowSec = System.currentTimeMillis() / 1000L;
                double daysLeft = Math.max(1.0, (s.planEndSec - nowSec) / 86400.0);
                double kgDelta = s.planWeightTarget - s.weightKg;
                double kgPerWeek = (kgDelta / daysLeft) * 7.0;
                String mode = Math.abs(kgDelta) < 0.8 ? "Body Recomposition" : (kgDelta < 0 ? "Fat Loss Cut" : "Lean Gain");
                String paceTag = Math.abs(kgPerWeek) <= 0.75 ? "Sustainable pace" : "Aggressive pace";

                int dailyDeltaKcal = (int) Math.round((kgDelta * 7700.0) / daysLeft);
                int targetKcal = Math.max(Math.max(1200, s.bmr), Math.min(4800, tdee + dailyDeltaKcal));

                String projection = computeProjectionLine(s.history, s.weightKg, s.planWeightTarget, s.planEndSec);
                addTile(activity, root, tileColor, accentColor, textColor,
                        String.format(Locale.US, "%s \u00B7 Target %.1f kg (%+.2f kg/wk \u00B7 %s)",
                                mode, s.planWeightTarget, kgPerWeek, paceTag),
                        String.format(Locale.US, "Daily Calories: %d kcal (TDEE %d)   \u00B7   Protein: %d g/day\n%s",
                                targetKcal, tdee, proteinG, projection));
            } else {
                int cutKcal = Math.max(Math.max(1200, s.bmr), tdee - 440);
                int bulkKcal = tdee + 275;
                addTile(activity, root, tileColor, accentColor, textColor,
                        String.format(Locale.US, "Maintenance: %d kcal/day   \u00B7   Protein: %d g/day", tdee, proteinG),
                        String.format(Locale.US, "Steady Cut (-0.4 kg/wk): %d kcal/day\nLean Gain (+0.25 kg/wk): %d kcal/day",
                                cutKcal, bulkKcal));
            }
        }

        new AlertDialog.Builder(activity)
                .setTitle("MovingLife Insights & Coach")
                .setView(scroll)
                .setPositiveButton("Close", null)
                .show();
    }

    private static String classifyArchetype(float fatPct, float normFfmi, int sex) {
        float leanCut = sex == 1 ? 15.0f : 23.0f;
        float modCut = sex == 1 ? 21.0f : 29.0f;
        float highMuscle = sex == 1 ? 20.0f : 16.8f;
        if (fatPct <= leanCut && normFfmi >= highMuscle) return "Lean Athletic";
        if (fatPct <= leanCut) return "Endurance / Shredded";
        if (normFfmi >= highMuscle && fatPct <= modCut) return "Muscular Build";
        if (fatPct <= modCut) return "Balanced Fit";
        return "Recomp Opportunity";
    }

    private static String computeProjectionLine(List<Float> hist, float currentW, float targetW, long endSec) {
        if (hist == null || hist.size() < 3) {
            return "Deadline: " + LocalDate.ofEpochDay(endSec / 86400L).format(SHORT_DATE) + " (weigh in 3+ times for EMA ETA)";
        }
        double alpha = 2.0 / (7.0 + 1.0);
        double emaStart = hist.get(0);
        double emaEnd = emaStart;
        for (int i = 1; i < hist.size(); i++) {
            emaEnd = alpha * hist.get(i) + (1.0 - alpha) * emaEnd;
        }
        double slopePerEntry = (emaEnd - emaStart) / Math.max(1, hist.size() - 1);
        double remaining = targetW - currentW;
        if (Math.abs(remaining) < 0.2) {
            return "Status: At target weight!";
        }
        if ((remaining < 0 && slopePerEntry < -0.02) || (remaining > 0 && slopePerEntry > 0.02)) {
            long daysEst = Math.min(3650L, Math.max(1L, Math.round(remaining / slopePerEntry)));
            LocalDate eta = LocalDate.now().plusDays(daysEst);
            LocalDate deadline = Instant.ofEpochSecond(endSec).atZone(ZoneId.systemDefault()).toLocalDate();
            long diffDays = deadline.toEpochDay() - eta.toEpochDay();
            String vs = diffDays >= 0 ? (diffDays + "d ahead of plan") : ((-diffDays) + "d behind plan");
            return "EMA Projection: " + eta.format(SHORT_DATE) + " (" + vs + ")";
        }
        return "EMA Trend: Flat vs. goal \u2014 follow the daily kcal target above to get on track.";
    }

    private static void addSectionHeader(Activity act, LinearLayout root, String title, int color) {
        TextView tv = new TextView(act);
        tv.setText(title);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(act, 10);
        lp.bottomMargin = dp(act, 5);
        root.addView(tv, lp);
    }

    private static void addTile(Activity act, LinearLayout root, int bgColor, int titleColor, int bodyColor, String title, String body) {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(act, 14));
        gd.setColor(bgColor);
        card.setBackground(gd);

        TextView tvTitle = new TextView(act);
        tvTitle.setText(title);
        tvTitle.setTextColor(titleColor);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvTitle.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        card.addView(tvTitle);

        TextView tvBody = new TextView(act);
        tvBody.setText(body);
        tvBody.setTextColor(bodyColor);
        tvBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(act, 3);
        card.addView(tvBody, bLp);

        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(act, 6);
        root.addView(card, cLp);
    }

    private static long normalizeSec(long raw) {
        return raw > 1_000_000_000_000L ? (raw / 1000L) : raw;
    }

    private static float getFloatField(Object obj, String name, float fallback) {
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.getFloat(obj);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int getIntField(Object obj, String name, int fallback) {
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(obj);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static long getLongField(Object obj, String name, long fallback) {
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.getLong(obj);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int dp(Activity act, int v) {
        return Math.round(v * act.getResources().getDisplayMetrics().density);
    }
}
