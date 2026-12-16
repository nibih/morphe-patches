package app.template.extension;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * Live on-device runtime preferences for MovingLife 2.0 (theme, accent, kg/lb units,
 * BMR formula, activity level, DEXA fat calibration offset, active user profile,
 * manual tape measurements, custom goals, and per-widget styles).
 * Overrides patch-time defaults immediately without re-patching.
 */
@SuppressWarnings("unused")
public class MovingLifePrefs {

    private static final String PREFS = "movinglife_v2_prefs";
    private static final String KEY_THEME = "rt_theme";
    private static final String KEY_ACCENT = "rt_accent";
    private static final String KEY_IMPERIAL = "rt_imperial";
    private static final String KEY_BMR_FORMULA = "rt_bmr_formula";
    private static final String KEY_ACTIVITY = "rt_activity";
    private static final String KEY_FAT_OFFSET = "rt_fat_offset";
    private static final String KEY_USER_ID = "rt_selected_user_id";

    private static final String KEY_TAPE_NECK = "tape_neck_cm";
    private static final String KEY_TAPE_WAIST = "tape_waist_cm";
    private static final String KEY_TAPE_HIP = "tape_hip_cm";
    private static final String KEY_TAPE_CHEST = "tape_chest_cm";
    private static final String KEY_TAPE_ARM = "tape_arm_cm";
    private static final String KEY_TAPE_THIGH = "tape_thigh_cm";

    private static final String KEY_GOAL_WEIGHT = "custom_goal_weight_kg";
    private static final String KEY_GOAL_FAT = "custom_goal_fat_pct";
    private static final String KEY_GOAL_END_SEC = "custom_goal_end_sec";
    private static final String KEY_GOAL_START_KG = "custom_goal_start_kg";

    private static final String PREFIX_W_THEME = "ml_w_theme_";
    private static final String PREFIX_W_OPACITY = "ml_w_opacity_";
    private static final String KEY_W_DEF_THEME = "ml_w_def_theme";
    private static final String KEY_W_DEF_OPACITY = "ml_w_def_opacity";

    private static volatile Context appCtx;

    public static void init(Context context) {
        if (context != null) {
            appCtx = context.getApplicationContext();
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        Context c = ctx != null ? ctx.getApplicationContext() : appCtx;
        return c != null ? c.getSharedPreferences(PREFS, Context.MODE_PRIVATE) : null;
    }

    // --- Theme & Accent ---

    public static String getThemeStyle(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            String v = p.getString(KEY_THEME, null);
            if (v != null && !v.isEmpty()) return v;
        }
        return MovingLifeThemeEngine.readThemeStyle();
    }

    public static void setThemeStyle(Context ctx, String style) {
        SharedPreferences p = prefs(ctx);
        if (p != null && style != null) p.edit().putString(KEY_THEME, style).apply();
    }

    public static String getAccent(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            String v = p.getString(KEY_ACCENT, null);
            if (v != null && !v.isEmpty()) return v;
        }
        return MovingLifeThemeEngine.readAccent();
    }

    public static void setAccent(Context ctx, String accent) {
        SharedPreferences p = prefs(ctx);
        if (p != null && accent != null) p.edit().putString(KEY_ACCENT, accent).apply();
    }

    // --- Units (kg/cm vs lb/in) ---

    public static boolean isImperial(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p != null && p.getBoolean(KEY_IMPERIAL, false);
    }

    public static void initUnitFromDbIfUnset(Context ctx, boolean imperial) {
        SharedPreferences p = prefs(ctx);
        if (p != null && !p.contains(KEY_IMPERIAL)) {
            p.edit().putBoolean(KEY_IMPERIAL, imperial).apply();
        }
    }

    public static void setImperial(Context ctx, boolean imperial) {
        SharedPreferences p = prefs(ctx);
        if (p != null) p.edit().putBoolean(KEY_IMPERIAL, imperial).apply();
    }

    public static float displayWeight(float kg, boolean imperial) {
        return imperial ? (kg * 2.2046226f) : kg;
    }

    public static String weightUnit(boolean imperial) {
        return imperial ? "lb" : "kg";
    }

    public static String formatWeight(float kg, boolean imperial) {
        return String.format(Locale.US, "%.1f %s", displayWeight(kg, imperial), weightUnit(imperial));
    }

    public static String formatWeightDelta(float deltaKg, boolean imperial) {
        float v = displayWeight(deltaKg, imperial);
        if (Math.abs(v) < 0.05f) return "0.0 " + weightUnit(imperial);
        return String.format(Locale.US, "%+.1f %s", v, weightUnit(imperial));
    }

    // --- Calculation Engine Overrides ---

    public static String getBmrFormula(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            String v = p.getString(KEY_BMR_FORMULA, null);
            if (v != null && !v.isEmpty()) return v;
        }
        return MovingLifeAccuracyBridge.readBmrFormula();
    }

    public static void setBmrFormula(Context ctx, String formula) {
        SharedPreferences p = prefs(ctx);
        if (p != null && formula != null) p.edit().putString(KEY_BMR_FORMULA, formula).apply();
    }

    public static String getActivityLevel(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            String v = p.getString(KEY_ACTIVITY, null);
            if (v != null && !v.isEmpty()) return v;
        }
        return MovingLifeAccuracyBridge.readActivityLevel();
    }

    public static void setActivityLevel(Context ctx, String level) {
        SharedPreferences p = prefs(ctx);
        if (p != null && level != null) p.edit().putString(KEY_ACTIVITY, level).apply();
    }

    public static float getFatOffsetPct(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p != null && p.contains(KEY_FAT_OFFSET)) {
            return p.getFloat(KEY_FAT_OFFSET, 0f);
        }
        try {
            return Float.parseFloat(MovingLifeAccuracyBridge.readFatOffsetPct().trim());
        } catch (Throwable ignored) {
            return 0f;
        }
    }

    public static void setFatOffsetPct(Context ctx, float offsetPct) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            float clamped = Math.max(-6.0f, Math.min(6.0f, offsetPct));
            p.edit().putFloat(KEY_FAT_OFFSET, clamped).apply();
        }
    }

    // --- Active Multi-User Profile ---

    public static String getSelectedUserId(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p != null ? p.getString(KEY_USER_ID, null) : null;
    }

    public static void setSelectedUserId(Context ctx, String userId) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            if (userId == null) p.edit().remove(KEY_USER_ID).apply();
            else p.edit().putString(KEY_USER_ID, userId).apply();
        }
    }

    // --- Manual Tape Measurements (cm) ---

    public static void saveManualTape(Context ctx, float neck, float waist, float hip, float chest, float arm, float thigh) {
        SharedPreferences p = prefs(ctx);
        if (p == null) return;
        SharedPreferences.Editor ed = p.edit();
        if (neck > 0f) ed.putFloat(KEY_TAPE_NECK, neck);
        if (waist > 0f) ed.putFloat(KEY_TAPE_WAIST, waist);
        if (hip > 0f) ed.putFloat(KEY_TAPE_HIP, hip);
        if (chest > 0f) ed.putFloat(KEY_TAPE_CHEST, chest);
        if (arm > 0f) ed.putFloat(KEY_TAPE_ARM, arm);
        if (thigh > 0f) ed.putFloat(KEY_TAPE_THIGH, thigh);
        ed.apply();
    }

    public static float[] getManualTape(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p == null) return new float[]{0, 0, 0, 0, 0, 0};
        return new float[]{
                p.getFloat(KEY_TAPE_NECK, 0f),
                p.getFloat(KEY_TAPE_WAIST, 0f),
                p.getFloat(KEY_TAPE_HIP, 0f),
                p.getFloat(KEY_TAPE_CHEST, 0f),
                p.getFloat(KEY_TAPE_ARM, 0f),
                p.getFloat(KEY_TAPE_THIGH, 0f),
        };
    }

    // --- Custom 2.0 Goal ---

    public static void saveCustomGoal(Context ctx, float startKg, float targetKg, float targetFatPct, long endSec) {
        SharedPreferences p = prefs(ctx);
        if (p == null) return;
        p.edit()
                .putFloat(KEY_GOAL_START_KG, startKg)
                .putFloat(KEY_GOAL_WEIGHT, targetKg)
                .putFloat(KEY_GOAL_FAT, targetFatPct)
                .putLong(KEY_GOAL_END_SEC, endSec)
                .apply();
    }

    public static void clearCustomGoal(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p == null) return;
        p.edit().remove(KEY_GOAL_START_KG).remove(KEY_GOAL_WEIGHT).remove(KEY_GOAL_FAT).remove(KEY_GOAL_END_SEC).apply();
    }

    public static float getCustomGoalWeightKg(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p != null ? p.getFloat(KEY_GOAL_WEIGHT, 0f) : 0f;
    }

    public static float getCustomGoalStartKg(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p != null ? p.getFloat(KEY_GOAL_START_KG, 0f) : 0f;
    }

    public static float getCustomGoalFatPct(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p != null ? p.getFloat(KEY_GOAL_FAT, 0f) : 0f;
    }

    public static long getCustomGoalEndSec(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p != null ? p.getLong(KEY_GOAL_END_SEC, 0L) : 0L;
    }

    // --- Per-Widget Theme & Opacity ---

    public static String getWidgetTheme(Context ctx, int appWidgetId) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            String specific = p.getString(PREFIX_W_THEME + appWidgetId, null);
            if (specific != null && !specific.isEmpty()) return specific;
            String def = p.getString(KEY_W_DEF_THEME, null);
            if (def != null && !def.isEmpty()) return def;
        }
        return "auto";
    }

    public static int getWidgetOpacity(Context ctx, int appWidgetId) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            if (p.contains(PREFIX_W_OPACITY + appWidgetId)) {
                return clampOpacity(p.getInt(PREFIX_W_OPACITY + appWidgetId, 100));
            }
            if (p.contains(KEY_W_DEF_OPACITY)) {
                return clampOpacity(p.getInt(KEY_W_DEF_OPACITY, 100));
            }
        }
        return "transparent".equals(getWidgetTheme(ctx, appWidgetId)) ? 0 : 100;
    }

    public static void saveWidgetStyle(Context ctx, int appWidgetId, String theme, int opacity, boolean applyAll) {
        SharedPreferences p = prefs(ctx);
        if (p == null) return;
        int op = clampOpacity(opacity);
        SharedPreferences.Editor ed = p.edit();
        if (applyAll) {
            for (String k : p.getAll().keySet()) {
                if (k.startsWith(PREFIX_W_THEME) || k.startsWith(PREFIX_W_OPACITY)) ed.remove(k);
            }
            ed.putString(KEY_W_DEF_THEME, theme);
            ed.putInt(KEY_W_DEF_OPACITY, op);
        } else {
            ed.putString(PREFIX_W_THEME + appWidgetId, theme);
            ed.putInt(PREFIX_W_OPACITY + appWidgetId, op);
        }
        ed.apply();
    }

    public static void deleteWidgetStyle(Context ctx, int[] ids) {
        SharedPreferences p = prefs(ctx);
        if (p == null || ids == null) return;
        SharedPreferences.Editor ed = p.edit();
        for (int id : ids) {
            ed.remove(PREFIX_W_THEME + id);
            ed.remove(PREFIX_W_OPACITY + id);
        }
        ed.apply();
    }

    private static int clampOpacity(int op) {
        return Math.max(0, Math.min(100, op));
    }
}
