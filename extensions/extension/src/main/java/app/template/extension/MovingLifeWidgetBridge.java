package app.template.extension;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Stores MovingLife weigh-ins into SharedPreferences and renders the weight + 7-day EMA
 * sparkline bitmap for the MovingLife Weight Trend home-screen widget.
 */
@SuppressWarnings("unused")
public class MovingLifeWidgetBridge {

    private static final String PREFS_NAME = "movinglife_better_widgets";
    private static final String KEY_WEIGHT = "latest_weight";
    private static final String KEY_PREV_WEIGHT = "prev_weight";
    private static final String KEY_FAT = "latest_fat";
    private static final String KEY_MUSCLE = "latest_muscle";
    private static final String KEY_BMI = "latest_bmi";
    private static final String KEY_BMR = "latest_bmr";
    private static final String KEY_DATE = "latest_date";
    private static final String KEY_HISTORY = "weight_history";
    private static final String KEY_FIRST_PATCH_TS = "first_patch_ts_sec";
    private static final String KEY_LATEST_TS = "insights_latest_ts_sec";
    private static final String KEY_META_AGE = "ins_meta_age";
    private static final String KEY_BONE_AGE = "ins_bone_age";
    private static final String KEY_MUSCLE_AGE = "ins_muscle_age";
    private static final String KEY_BODY_SCORE = "ins_body_score";
    private static final String KEY_NORM_FFMI = "ins_norm_ffmi";
    private static final String KEY_SMI = "ins_smi";
    private static final String KEY_CI = "ins_ci";
    private static final String KEY_BSA = "ins_bsa";
    private static final String KEY_HR_LOW = "ins_hr_low";
    private static final String KEY_HR_HIGH = "ins_hr_high";
    private static final String KEY_WATER_PCT = "ins_water_pct";
    private static final String KEY_PROTEIN_PCT = "ins_protein_pct";
    private static final String KEY_BONE_PCT = "ins_bone_pct";
    private static final String KEY_FFM_KG = "ins_ffm_kg";
    private static final String KEY_AMR = "ins_amr";
    private static final String KEY_CHRONO_AGE = "ins_chrono_age";
    private static final String KEY_BODY_AGE = "ins_body_age";
    private static final String KEY_SEX = "ins_sex";
    private static final String KEY_HYD_AGE = "ins_hyd_age";
    private static final String KEY_CARDIO_AGE = "ins_cardio_age";
    private static final String KEY_ECW_TBW = "ins_ecw_tbw";
    private static final String KEY_ARM_SYM = "ins_arm_sym";
    private static final String KEY_LEG_SYM = "ins_leg_sym";
    private static final String KEY_MFR = "ins_mfr";
    private static final String KEY_FAT_PCTILE = "ins_fat_pctile";
    private static final String KEY_FFMI_PCTILE = "ins_ffmi_pctile";
    private static final String KEY_WATER_TARGET_L = "ins_water_target_l";
    private static final String KEY_PLAN_W_START = "plan_w_start";
    private static final String KEY_PLAN_W_TARGET = "plan_w_target";
    private static final String KEY_PLAN_F_START = "plan_f_start";
    private static final String KEY_PLAN_F_TARGET = "plan_f_target";
    private static final String KEY_PLAN_START_SEC = "plan_start_sec";
    private static final String KEY_PLAN_END_SEC = "plan_end_sec";
    private static final String KEY_TS_HISTORY = "weight_ts_history";
    private static final String KEY_SEG_TS = "seg_latest_ts";
    private static final String KEY_SEG_DATA = "seg_data_csv";

    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static volatile Context appContext;
    private static volatile long firstPatchTsSec = 0L;

    public static void init(Context context) {
        if (context == null) return;
        appContext = context.getApplicationContext();
        try {
            SharedPreferences prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long ts = prefs.getLong(KEY_FIRST_PATCH_TS, 0L);
            if (ts <= 0L) {
                ts = System.currentTimeMillis() / 1000L;
                prefs.edit().putLong(KEY_FIRST_PATCH_TS, ts).apply();
            }
            firstPatchTsSec = ts;
        } catch (Throwable ignored) {
        }
    }

    /**
     * Immediately bootstraps the last 30 weigh-ins, latest clinical metrics, and active plan
     * directly from MovingLife's local GreenDAO SQLite databases (read-only), so Fitness Lab
     * and widgets are 100% populated on first launch with zero waiting or manual syncing.
     */
    public static void bootstrapFromLocalDb(Context context) {
        if (context == null) return;
        init(context);
        try {
            String[] dbNames = context.databaseList();
            if (dbNames == null) return;
            for (String dbName : dbNames) {
                if (dbName == null || dbName.endsWith("-journal") || dbName.endsWith("-wal") || dbName.endsWith("-shm")) {
                    continue;
                }
                File dbFile = context.getDatabasePath(dbName);
                if (dbFile == null || !dbFile.isFile() || !dbFile.canRead()) continue;
                SQLiteDatabase db = null;
                try {
                    db = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
                    if (hasTable(db, "SWEIGHT")) {
                        loadWeightsFromDb(db);
                    }
                    if (hasTable(db, "SUSER_PLAN")) {
                        loadActivePlanFromDb(db);
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (db != null) {
                        try {
                            db.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasTable(SQLiteDatabase db, String tableName) {
        Cursor c = null;
        try {
            c = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", new String[]{tableName});
            return c != null && c.moveToFirst();
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
    }

    private static void loadWeightsFromDb(SQLiteDatabase db) {
        Cursor c = null;
        try {
            c = db.rawQuery(
                    "SELECT TIMESTAMP, WEIGHT, FAT, MOISTURE, MUSCLE, BONE, BMR, AMR, EXTEND_DATA, LF_RF_IMPEDANCE " +
                            "FROM SWEIGHT WHERE WEIGHT > 5 ORDER BY TIMESTAMP DESC LIMIT 30",
                    null
            );
            if (c == null) return;
            boolean firstRow = true;
            while (c.moveToNext()) {
                long rawTs = c.getLong(0);
                long tsSec = rawTs > 1_000_000_000_000L ? (rawTs / 1000L) : rawTs;
                float weight = c.getFloat(1);
                if (weight <= 5f || weight > 400f) continue;
                recordHistorySample(tsSec, weight);
                if (firstRow) {
                    firstRow = false;
                    float fat = c.getFloat(2);
                    float moisture = c.getFloat(3);
                    float muscle = c.getFloat(4);
                    float bone = c.getFloat(5);
                    float bmr = c.getFloat(6);
                    float amr = c.getFloat(7);
                    String extJson = c.getString(8);
                    double imp = c.getDouble(9);

                    int heightCm = 170;
                    int age = 28;
                    int sex = 1;
                    int activity = 1;
                    if (extJson != null && !extJson.isEmpty()) {
                        try {
                            JSONObject j = new JSONObject(extJson);
                            int h = j.optInt("height", 0);
                            if (h > 50 && h <= 260) heightCm = h;
                            int a = j.optInt("age", 0);
                            if (a >= 10 && a <= 100) age = a;
                            if (j.has("sex")) sex = j.optInt("sex", 1);
                            if (j.has("activity")) activity = j.optInt("activity", 1);
                        } catch (Throwable ignored) {
                        }
                    }
                    MovingLifeAccuracyBridge.publishFromDbRow(
                            tsSec, weight, fat, moisture, muscle, bone, bmr, amr,
                            heightCm, age, sex, activity, imp
                    );
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
    }

    private static void loadActivePlanFromDb(SQLiteDatabase db) {
        Cursor c = null;
        try {
            c = db.rawQuery(
                    "SELECT WEIGHT_START, WEIGHT_TARGET, FAT_START, FAT_TARGET, START_TIME, END_TIME " +
                            "FROM SUSER_PLAN WHERE COMPLETED = 0 ORDER BY UPDATE_TIME DESC LIMIT 1",
                    null
            );
            if (c != null && c.moveToFirst()) {
                float wStart = c.getFloat(0);
                float wTarget = c.getFloat(1);
                float fStart = c.getFloat(2);
                float fTarget = c.getFloat(3);
                long startSec = c.getLong(4);
                long endSec = c.getLong(5);
                if (startSec > 1_000_000_000_000L) startSec /= 1000L;
                if (endSec > 1_000_000_000_000L) endSec /= 1000L;
                if (wTarget > 10f || fTarget > 2f) {
                    saveActivePlanPrefs(wStart, wTarget, fStart, fTarget, startSec, endSec);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
    }

    public static long getFirstPatchTimestampSec() {
        return firstPatchTsSec;
    }

    public static void seedIfEmpty(float weightKg, float fatPct, float musclePct, float bmi, int bmr) {
        Context ctx = appContext;
        if (ctx == null || weightKg <= 5f || weightKg > 400f) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            if (prefs.getFloat(KEY_WEIGHT, 0f) > 0f && prefs.getFloat(KEY_FAT, 0f) > 0f) return;
            SharedPreferences.Editor ed = prefs.edit();
            if (prefs.getFloat(KEY_WEIGHT, 0f) <= 0f) ed.putFloat(KEY_WEIGHT, weightKg);
            if (fatPct > 0f) ed.putFloat(KEY_FAT, fatPct);
            if (musclePct > 0f) ed.putFloat(KEY_MUSCLE, musclePct);
            if (bmi > 0f) ed.putFloat(KEY_BMI, bmi);
            if (bmr > 0) ed.putInt(KEY_BMR, bmr);
            if (prefs.getString(KEY_DATE, null) == null) ed.putString(KEY_DATE, "Latest");
            ed.apply();
        } catch (Throwable ignored) {
        }
    }

    public static void recordHistorySample(long tsSec, float weightKg) {
        Context ctx = appContext;
        if (ctx == null || tsSec <= 0L || weightKg <= 5f || weightKg > 400f) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String raw = prefs.getString(KEY_TS_HISTORY, "");
            java.util.TreeMap<Long, Float> map = new java.util.TreeMap<>();
            if (raw != null && !raw.isEmpty()) {
                for (String part : raw.split(",")) {
                    int idx = part.indexOf(':');
                    if (idx <= 0) continue;
                    try {
                        long t = Long.parseLong(part.substring(0, idx));
                        float w = Float.parseFloat(part.substring(idx + 1));
                        if (t > 0L && w > 5f && w < 400f) map.put(t, w);
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (map.containsKey(tsSec)) return;
            map.put(tsSec, weightKg);
            while (map.size() > 30) {
                map.pollFirstEntry();
            }
            StringBuilder tsSb = new StringBuilder();
            StringBuilder wSb = new StringBuilder();
            int i = 0;
            for (java.util.Map.Entry<Long, Float> e : map.entrySet()) {
                if (i > 0) {
                    tsSb.append(',');
                    wSb.append(',');
                }
                tsSb.append(e.getKey()).append(':').append(String.format(Locale.US, "%.2f", e.getValue()));
                wSb.append(String.format(Locale.US, "%.2f", e.getValue()));
                i++;
            }
            SharedPreferences.Editor ed = prefs.edit().putString(KEY_TS_HISTORY, tsSb.toString());
            if (map.size() >= 2) {
                ed.putString(KEY_HISTORY, wSb.toString());
                Float latest = map.lastEntry().getValue();
                java.util.Map.Entry<Long, Float> prevEntry = map.lowerEntry(map.lastKey());
                if (latest != null) ed.putFloat(KEY_WEIGHT, latest);
                if (prevEntry != null && prevEntry.getValue() != null) ed.putFloat(KEY_PREV_WEIGHT, prevEntry.getValue());
            }
            ed.apply();
        } catch (Throwable ignored) {
        }
    }

    public static void recordSegments(
            long tsSec,
            float lArmM, float rArmM, float lLegM, float rLegM, float trunkM,
            float lArmF, float rArmF, float lLegF, float rLegF, float trunkF
    ) {
        Context ctx = appContext;
        if (ctx == null || (lArmM <= 0.1f && trunkM <= 1f)) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long prevTs = prefs.getLong(KEY_SEG_TS, 0L);
            if (tsSec > 0L && prevTs > 0L && tsSec < prevTs) return;
            long effTs = tsSec > 0L ? tsSec : (System.currentTimeMillis() / 1000L);
            String csv = String.format(Locale.US,
                    "%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f",
                    lArmM, rArmM, lLegM, rLegM, trunkM, lArmF, rArmF, lLegF, rLegF, trunkF);
            prefs.edit().putLong(KEY_SEG_TS, effTs).putString(KEY_SEG_DATA, csv).apply();
        } catch (Throwable ignored) {
        }
    }

    public static final class SegmentSnapshot {
        public final boolean available;
        public final float lArmM, rArmM, lLegM, rLegM, trunkM;
        public final float lArmF, rArmF, lLegF, rLegF, trunkF;

        SegmentSnapshot(boolean available, float lArmM, float rArmM, float lLegM, float rLegM, float trunkM,
                        float lArmF, float rArmF, float lLegF, float rLegF, float trunkF) {
            this.available = available;
            this.lArmM = lArmM;
            this.rArmM = rArmM;
            this.lLegM = lLegM;
            this.rLegM = rLegM;
            this.trunkM = trunkM;
            this.lArmF = lArmF;
            this.rArmF = rArmF;
            this.lLegF = lLegF;
            this.rLegF = rLegF;
            this.trunkF = trunkF;
        }
    }

    public static SegmentSnapshot readSegmentSnapshot(Context context) {
        try {
            String raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SEG_DATA, null);
            if (raw != null && !raw.isEmpty()) {
                String[] p = raw.split(",");
                if (p.length == 10) {
                    return new SegmentSnapshot(
                            true,
                            Float.parseFloat(p[0]), Float.parseFloat(p[1]), Float.parseFloat(p[2]),
                            Float.parseFloat(p[3]), Float.parseFloat(p[4]), Float.parseFloat(p[5]),
                            Float.parseFloat(p[6]), Float.parseFloat(p[7]), Float.parseFloat(p[8]),
                            Float.parseFloat(p[9])
                    );
                }
            }
        } catch (Throwable ignored) {
        }
        return new SegmentSnapshot(false, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    public static void recordInsights(
            long tsSec,
            int chronoAge,
            int metabolicAge,
            int boneAge,
            int muscleAge,
            int bodyScore,
            float normFfmi,
            float smi,
            float cardiacIndex,
            float bsa,
            int hrLow,
            int hrHigh,
            float waterPct,
            float proteinPct,
            float bonePct,
            float ffmKg,
            int amr
    ) {
        Context ctx = appContext;
        if (ctx == null) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long prevTs = prefs.getLong(KEY_LATEST_TS, 0L);
            if (tsSec > 0L && prevTs > 0L && tsSec < prevTs) return;
            long effectiveTs = tsSec > 0L ? tsSec : (System.currentTimeMillis() / 1000L);

            prefs.edit()
                    .putLong(KEY_LATEST_TS, effectiveTs)
                    .putInt(KEY_CHRONO_AGE, chronoAge)
                    .putInt(KEY_META_AGE, metabolicAge)
                    .putInt(KEY_BONE_AGE, boneAge)
                    .putInt(KEY_MUSCLE_AGE, muscleAge)
                    .putInt(KEY_BODY_SCORE, bodyScore)
                    .putFloat(KEY_NORM_FFMI, normFfmi)
                    .putFloat(KEY_SMI, smi)
                    .putFloat(KEY_CI, cardiacIndex)
                    .putFloat(KEY_BSA, bsa)
                    .putInt(KEY_HR_LOW, hrLow)
                    .putInt(KEY_HR_HIGH, hrHigh)
                    .putFloat(KEY_WATER_PCT, waterPct)
                    .putFloat(KEY_PROTEIN_PCT, proteinPct)
                    .putFloat(KEY_BONE_PCT, bonePct)
                    .putFloat(KEY_FFM_KG, ffmKg)
                    .putInt(KEY_AMR, amr)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    public static void recordExtendedComparisons(
            long tsSec,
            int sex,
            int bodyAge,
            int hydrationAge,
            int cardioAge,
            float ecwTbwRatio,
            float armSymPct,
            float legSymPct,
            float muscleToFatRatio,
            int bodyFatPercentile,
            int ffmiPercentile,
            float waterTargetL
    ) {
        Context ctx = appContext;
        if (ctx == null) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long prevTs = prefs.getLong(KEY_LATEST_TS, 0L);
            if (tsSec > 0L && prevTs > 0L && tsSec < prevTs) return;

            prefs.edit()
                    .putInt(KEY_SEX, sex)
                    .putInt(KEY_BODY_AGE, bodyAge)
                    .putInt(KEY_HYD_AGE, hydrationAge)
                    .putInt(KEY_CARDIO_AGE, cardioAge)
                    .putFloat(KEY_ECW_TBW, ecwTbwRatio)
                    .putFloat(KEY_ARM_SYM, armSymPct)
                    .putFloat(KEY_LEG_SYM, legSymPct)
                    .putFloat(KEY_MFR, muscleToFatRatio)
                    .putInt(KEY_FAT_PCTILE, bodyFatPercentile)
                    .putInt(KEY_FFMI_PCTILE, ffmiPercentile)
                    .putFloat(KEY_WATER_TARGET_L, waterTargetL)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    public static void recordActivePlan(
            float wStart,
            float wTarget,
            float fStart,
            float fTarget,
            long startSec,
            long endSec
    ) {
        saveActivePlanPrefs(wStart, wTarget, fStart, fTarget, startSec, endSec);
        Context ctx = appContext;
        if (ctx != null) {
            MovingLifeWeightWidgetProvider.updateAll(ctx);
        }
    }

    private static void saveActivePlanPrefs(
            float wStart,
            float wTarget,
            float fStart,
            float fTarget,
            long startSec,
            long endSec
    ) {
        Context ctx = appContext;
        if (ctx == null) return;
        try {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putFloat(KEY_PLAN_W_START, wStart)
                    .putFloat(KEY_PLAN_W_TARGET, wTarget)
                    .putFloat(KEY_PLAN_F_START, fStart)
                    .putFloat(KEY_PLAN_F_TARGET, fTarget)
                    .putLong(KEY_PLAN_START_SEC, startSec)
                    .putLong(KEY_PLAN_END_SEC, endSec)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    public static final class InsightsSnapshot {
        public final float weightKg;
        public final float fatPct;
        public final float bmi;
        public final int bmr;
        public final int amr;
        public final int chronoAge;
        public final int metabolicAge;
        public final int boneAge;
        public final int muscleAge;
        public final int bodyScore;
        public final float normFfmi;
        public final float smi;
        public final float cardiacIndex;
        public final float bsa;
        public final int hrLow;
        public final int hrHigh;
        public final float waterPct;
        public final float proteinPct;
        public final float bonePct;
        public final float ffmKg;
        public final int sex;
        public final int bodyAge;
        public final int hydrationAge;
        public final int cardioAge;
        public final float ecwTbwRatio;
        public final float armSymPct;
        public final float legSymPct;
        public final float muscleToFatRatio;
        public final int bodyFatPercentile;
        public final int ffmiPercentile;
        public final float waterTargetL;
        public final float planWeightStart;
        public final float planWeightTarget;
        public final float planFatStart;
        public final float planFatTarget;
        public final long planStartSec;
        public final long planEndSec;
        public final List<Float> history;

        InsightsSnapshot(
                float weightKg, float fatPct, float bmi, int bmr, int amr,
                int chronoAge, int metabolicAge, int boneAge, int muscleAge, int bodyScore,
                float normFfmi, float smi, float cardiacIndex, float bsa,
                int hrLow, int hrHigh, float waterPct, float proteinPct, float bonePct, float ffmKg,
                int sex, int bodyAge, int hydrationAge, int cardioAge,
                float ecwTbwRatio, float armSymPct, float legSymPct, float muscleToFatRatio,
                int bodyFatPercentile, int ffmiPercentile, float waterTargetL,
                float planWeightStart, float planWeightTarget, float planFatStart, float planFatTarget,
                long planStartSec, long planEndSec, List<Float> history
        ) {
            this.weightKg = weightKg;
            this.fatPct = fatPct;
            this.bmi = bmi;
            this.bmr = bmr;
            this.amr = amr;
            this.chronoAge = chronoAge;
            this.metabolicAge = metabolicAge;
            this.boneAge = boneAge;
            this.muscleAge = muscleAge;
            this.bodyScore = bodyScore;
            this.normFfmi = normFfmi;
            this.smi = smi;
            this.cardiacIndex = cardiacIndex;
            this.bsa = bsa;
            this.hrLow = hrLow;
            this.hrHigh = hrHigh;
            this.waterPct = waterPct;
            this.proteinPct = proteinPct;
            this.bonePct = bonePct;
            this.ffmKg = ffmKg;
            this.sex = sex;
            this.bodyAge = bodyAge;
            this.hydrationAge = hydrationAge;
            this.cardioAge = cardioAge;
            this.ecwTbwRatio = ecwTbwRatio;
            this.armSymPct = armSymPct;
            this.legSymPct = legSymPct;
            this.muscleToFatRatio = muscleToFatRatio;
            this.bodyFatPercentile = bodyFatPercentile;
            this.ffmiPercentile = ffmiPercentile;
            this.waterTargetL = waterTargetL;
            this.planWeightStart = planWeightStart;
            this.planWeightTarget = planWeightTarget;
            this.planFatStart = planFatStart;
            this.planFatTarget = planFatTarget;
            this.planStartSec = planStartSec;
            this.planEndSec = planEndSec;
            this.history = history;
        }
    }

    public static InsightsSnapshot readInsightsSnapshot(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return new InsightsSnapshot(
                prefs.getFloat(KEY_WEIGHT, 0f),
                prefs.getFloat(KEY_FAT, 0f),
                prefs.getFloat(KEY_BMI, 0f),
                prefs.getInt(KEY_BMR, 0),
                prefs.getInt(KEY_AMR, 0),
                prefs.getInt(KEY_CHRONO_AGE, 0),
                prefs.getInt(KEY_META_AGE, 0),
                prefs.getInt(KEY_BONE_AGE, 0),
                prefs.getInt(KEY_MUSCLE_AGE, 0),
                prefs.getInt(KEY_BODY_SCORE, 0),
                prefs.getFloat(KEY_NORM_FFMI, 0f),
                prefs.getFloat(KEY_SMI, 0f),
                prefs.getFloat(KEY_CI, 0f),
                prefs.getFloat(KEY_BSA, 0f),
                prefs.getInt(KEY_HR_LOW, 0),
                prefs.getInt(KEY_HR_HIGH, 0),
                prefs.getFloat(KEY_WATER_PCT, 0f),
                prefs.getFloat(KEY_PROTEIN_PCT, 0f),
                prefs.getFloat(KEY_BONE_PCT, 0f),
                prefs.getFloat(KEY_FFM_KG, 0f),
                prefs.getInt(KEY_SEX, 1),
                prefs.getInt(KEY_BODY_AGE, 0),
                prefs.getInt(KEY_HYD_AGE, 0),
                prefs.getInt(KEY_CARDIO_AGE, 0),
                prefs.getFloat(KEY_ECW_TBW, 0.382f),
                prefs.getFloat(KEY_ARM_SYM, -1f),
                prefs.getFloat(KEY_LEG_SYM, -1f),
                prefs.getFloat(KEY_MFR, 0f),
                prefs.getInt(KEY_FAT_PCTILE, 50),
                prefs.getInt(KEY_FFMI_PCTILE, 50),
                prefs.getFloat(KEY_WATER_TARGET_L, 2.5f),
                prefs.getFloat(KEY_PLAN_W_START, 0f),
                prefs.getFloat(KEY_PLAN_W_TARGET, 0f),
                prefs.getFloat(KEY_PLAN_F_START, 0f),
                prefs.getFloat(KEY_PLAN_F_TARGET, 0f),
                prefs.getLong(KEY_PLAN_START_SEC, 0L),
                prefs.getLong(KEY_PLAN_END_SEC, 0L),
                parseHistory(prefs.getString(KEY_HISTORY, null))
        );
    }

    public static void recordMeasurement(float weightKg, float fatPct, float musclePct, float bmi, int bmr) {
        Context ctx = appContext;
        if (ctx == null || weightKg <= 5f || weightKg > 400f) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            float prev = prefs.getFloat(KEY_WEIGHT, 0f);
            List<Float> hist = parseHistory(prefs.getString(KEY_HISTORY, null));
            hist.add(weightKg);
            if (hist.size() > 14) {
                hist = new ArrayList<>(hist.subList(hist.size() - 14, hist.size()));
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < hist.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(String.format(Locale.US, "%.2f", hist.get(i)));
            }

            SharedPreferences.Editor ed = prefs.edit();
            if (prev > 0f) ed.putFloat(KEY_PREV_WEIGHT, prev);
            ed.putFloat(KEY_WEIGHT, weightKg);
            if (fatPct > 0f) ed.putFloat(KEY_FAT, fatPct);
            if (musclePct > 0f) ed.putFloat(KEY_MUSCLE, musclePct);
            if (bmi > 0f) ed.putFloat(KEY_BMI, bmi);
            if (bmr > 0) ed.putInt(KEY_BMR, bmr);
            ed.putString(KEY_DATE, LocalDate.now().format(SHORT_DATE));
            ed.putString(KEY_HISTORY, sb.toString());
            ed.apply();

            MovingLifeWeightWidgetProvider.updateAll(ctx);
        } catch (Throwable ignored) {
        }
    }

    public static final class Snapshot {
        public final boolean synced;
        public final String weightText;
        public final String deltaText;
        public final String metricsLine;
        public final String dateText;
        public final List<Float> history;

        Snapshot(boolean synced, String weightText, String deltaText, String metricsLine, String dateText, List<Float> history) {
            this.synced = synced;
            this.weightText = weightText;
            this.deltaText = deltaText;
            this.metricsLine = metricsLine;
            this.dateText = dateText;
            this.history = history;
        }
    }

    public static Snapshot computeSnapshot(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            float w = prefs.getFloat(KEY_WEIGHT, 0f);
            if (w <= 0f) {
                return new Snapshot(false, "--.- kg", "", "Weigh in once to sync", "MovingLife", new ArrayList<Float>());
            }
            float prev = prefs.getFloat(KEY_PREV_WEIGHT, 0f);
            float fat = prefs.getFloat(KEY_FAT, 0f);
            float muscle = prefs.getFloat(KEY_MUSCLE, 0f);
            float bmi = prefs.getFloat(KEY_BMI, 0f);
            int bmr = prefs.getInt(KEY_BMR, 0);
            String date = prefs.getString(KEY_DATE, "Latest");

            String weightText = String.format(Locale.US, "%.1f kg", w);
            String deltaText = "";
            if (prev > 0f) {
                float d = w - prev;
                if (Math.abs(d) >= 0.05f) {
                    deltaText = String.format(Locale.US, "%+.1f kg", d);
                } else {
                    deltaText = "0.0 kg";
                }
            }

            List<String> parts = new ArrayList<>();
            if (fat > 0f) parts.add(String.format(Locale.US, "Fat %.1f%%", fat));
            if (muscle > 0f) parts.add(String.format(Locale.US, "Muscle %.1f%%", muscle));
            if (bmi > 0f) parts.add(String.format(Locale.US, "BMI %.1f", bmi));
            if (bmr > 0) parts.add(bmr + " kcal");

            float pStart = prefs.getFloat(KEY_PLAN_W_START, 0f);
            float pTarget = prefs.getFloat(KEY_PLAN_W_TARGET, 0f);
            if (pTarget > 10f && Math.abs(pStart - pTarget) >= 0.2f) {
                float pct = Math.max(0f, Math.min(100f, ((pStart - w) / (pStart - pTarget)) * 100f));
                date = String.format(Locale.US, "Goal %.1f kg \u00B7 %.0f%%", pTarget, pct);
            }

            StringBuilder metrics = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) metrics.append(" \u00B7 ");
                metrics.append(parts.get(i));
            }
            if (metrics.length() == 0) metrics.append("Weight synced");

            List<Float> hist = parseHistory(prefs.getString(KEY_HISTORY, null));
            return new Snapshot(true, weightText, deltaText, metrics.toString(), date, hist);
        } catch (Throwable ignored) {
            return new Snapshot(false, "--.- kg", "", "Tap to open MovingLife", "MovingLife", new ArrayList<Float>());
        }
    }

    public static boolean isDarkMode(Context context) {
        int mask = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask == Configuration.UI_MODE_NIGHT_YES;
    }

    public static Bitmap renderSparkline(List<Float> values, boolean dark, int widthPx, int heightPx) {
        int safeW = Math.max(widthPx, 200);
        int safeH = Math.max(heightPx, 44);
        Bitmap bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        int rawColor = dark ? 0x55FFFFFF : 0x452B2B28;
        int trendColor = dark ? 0xFF5CC8E8 : 0xFF1C7898;
        int dotColor = dark ? 0xFFFCFCF8 : 0xFF2B2B28;

        if (values == null || values.size() < 2) {
            Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            linePaint.setColor(rawColor);
            linePaint.setStrokeWidth(Math.max(safeH * 0.08f, 3f));
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            float y = safeH / 2f;
            canvas.drawLine(safeH * 0.25f, y, safeW - safeH * 0.25f, y, linePaint);
            return bmp;
        }

        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (float v : values) {
            if (v < min) min = v;
            if (v > max) max = v;
        }
        float span = Math.max(max - min, 0.8f);
        float padX = safeH * 0.22f;
        float padY = safeH * 0.22f;
        float usableW = safeW - 2f * padX;
        float usableH = safeH - 2f * padY;

        Path rawPath = new Path();
        Path emaPath = new Path();
        double alpha = 2.0 / (7.0 + 1.0);
        double ema = values.get(0);
        float lastX = 0f;
        float lastY = 0f;

        for (int i = 0; i < values.size(); i++) {
            float v = values.get(i);
            ema = i == 0 ? v : (alpha * v + (1.0 - alpha) * ema);
            float x = padX + usableW * ((float) i / (values.size() - 1));
            float yRaw = padY + usableH * (1f - ((v - min) / span));
            float yEma = padY + usableH * (1f - (((float) ema - min) / span));
            if (i == 0) {
                rawPath.moveTo(x, yRaw);
                emaPath.moveTo(x, yEma);
            } else {
                rawPath.lineTo(x, yRaw);
                emaPath.lineTo(x, yEma);
            }
            lastX = x;
            lastY = yEma;
        }

        Paint rawPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rawPaint.setStyle(Paint.Style.STROKE);
        rawPaint.setColor(rawColor);
        rawPaint.setStrokeWidth(Math.max(safeH * 0.06f, 2.5f));
        rawPaint.setStrokeCap(Paint.Cap.ROUND);
        rawPaint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(rawPath, rawPaint);

        Paint trendPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trendPaint.setStyle(Paint.Style.STROKE);
        trendPaint.setColor(trendColor);
        trendPaint.setStrokeWidth(Math.max(safeH * 0.095f, 4f));
        trendPaint.setStrokeCap(Paint.Cap.ROUND);
        trendPaint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(emaPath, trendPaint);

        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(dotColor);
        canvas.drawCircle(lastX, lastY, Math.max(safeH * 0.11f, 5f), dotPaint);

        return bmp;
    }

    public static PendingIntent createLaunchIntent(Context context) {
        Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (launch == null) {
            launch = new Intent(Intent.ACTION_MAIN);
            launch.setPackage(context.getPackageName());
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(context, 0, launch, flags);
    }

    private static List<Float> parseHistory(String raw) {
        List<Float> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split(",")) {
            try {
                float v = Float.parseFloat(part.trim());
                if (v > 5f && v < 400f) out.add(v);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }
}
