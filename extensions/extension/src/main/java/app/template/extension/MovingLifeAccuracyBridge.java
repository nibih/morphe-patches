package app.template.extension;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Improves MovingLife's 4-electrode and 8-electrode body composition calculations:
 * - Fixes region/locale and activity level inputs on com.example.jnipack.Info
 * - Replaces crude vendor BMR/AMR with Katch-McArdle / Mifflin-St Jeor / Cunningham
 * - Supports optional DEXA/caliper calibration offset while preserving 8-electrode segments
 * - Supports Sun et al. (2003) clinical BIA or 50/50 blend on 4-electrode scales
 * - Enforces exact BMI, Fat + FFM = Weight, and plausibility guardrails
 */
@SuppressWarnings("unused")
public class MovingLifeAccuracyBridge {

    public static String readBmrFormula() {
        return "katch_mcardle"; // Patched at build time by MovingLifeAccuracyPatch.
    }

    public static String readActivityLevel() {
        return "auto"; // Patched at build time by MovingLifeAccuracyPatch.
    }

    public static String readRegionMode() {
        return "locale"; // Patched at build time by MovingLifeAccuracyPatch.
    }

    public static String readFourEleModel() {
        return "vendor"; // Patched at build time by MovingLifeAccuracyPatch.
    }

    public static String readFatOffsetPct() {
        return "0.0"; // Patched at build time by MovingLifeAccuracyPatch.
    }

    public static void prepareInfo(Object infoObj) {
        if (infoObj == null) return;
        try {
            String regionMode = readRegionMode();
            if ("locale".equals(regionMode)) {
                String currentNat = getStringField(infoObj, "bhNationality");
                if (currentNat == null || currentNat.isEmpty() || "CN".equalsIgnoreCase(currentNat)) {
                    String country = Locale.getDefault().getCountry();
                    if (country != null && !country.isEmpty()) {
                        setField(infoObj, "bhNationality", country.toUpperCase(Locale.US));
                    }
                }
            }

            int overrideLevel = parseActivityLevelOverride(readActivityLevel());
            if (overrideLevel >= 0) {
                setField(infoObj, "bhActivityLevel", overrideLevel);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void refineEightElectrodeResult(Object infoObj, Object resObj) {
        if (infoObj == null || resObj == null) return;
        try {
            int status = getIntField(resObj, "result", -1);
            if (status != 0 && getFloatField(resObj, "bhBodyFatRate", 0f) <= 0f) return;

            float weightKg = getFloatField(infoObj, "bhWeightKg", 0f);
            float heightCm = getFloatField(infoObj, "bhHeightCm", 0f);
            int age = getIntField(infoObj, "bhAge", 30);
            int sex = getIntField(infoObj, "bhSex", 1);
            int actLevel = getIntField(infoObj, "bhActivityLevel", 1);
            if (weightKg <= 5f || weightKg > 400f || heightCm <= 50f || heightCm > 260f) return;

            float heightM = heightCm / 100f;
            float exactBmi = round1(weightKg / (heightM * heightM));
            setField(resObj, "bhBMI", exactBmi);
            setField(resObj, "bhIdealWeightKg", round1(22.0f * heightM * heightM));

            float origFatRate = getFloatField(resObj, "bhBodyFatRate", 0f);
            if (origFatRate <= 1f || origFatRate >= 75f) return;

            float offset = parseFloatSafe(readFatOffsetPct(), 0f);
            float newFatRate = clamp(origFatRate + offset, 3f, 70f);
            float origFatKg = getFloatField(resObj, "bhBodyFatKg", weightKg * (origFatRate / 100f));
            float newFatKg = weightKg * (newFatRate / 100f);
            float newFfmKg = Math.max(weightKg - newFatKg, 5f);

            setField(resObj, "bhBodyFatRate", round1(newFatRate));
            setField(resObj, "bhBodyFatKg", round2(newFatKg));
            setField(resObj, "bhBodyFatFreeMassKg", round2(newFfmKg));

            // Keep segmental fat & muscle ratios consistent if a calibration offset was applied.
            if (Math.abs(newFatRate - origFatRate) >= 0.05f && origFatKg > 0.1f) {
                float origFfm = Math.max(weightKg - origFatKg, 5f);
                float fatScale = newFatKg / origFatKg;
                float ffmScale = newFfmKg / origFfm;

                scaleFloatField(resObj, "bhMuscleKg", ffmScale, 2);
                scaleFloatField(resObj, "bhSkeletalMuscleKg", ffmScale, 2);
                scaleFloatField(resObj, "bhWaterKg", ffmScale, 2);
                scaleFloatField(resObj, "bhProteinKg", ffmScale, 2);
                scaleFloatField(resObj, "bhBodyFatSubCutKg", fatScale, 2);

                setField(resObj, "bhMuscleRate", round1((getFloatField(resObj, "bhMuscleKg", 0f) / weightKg) * 100f));
                setField(resObj, "bhSkeletalMuscleRate", round1((getFloatField(resObj, "bhSkeletalMuscleKg", 0f) / weightKg) * 100f));
                setField(resObj, "bhWaterRate", round1((getFloatField(resObj, "bhWaterKg", 0f) / weightKg) * 100f));
                setField(resObj, "bhProteinRate", round1((getFloatField(resObj, "bhProteinKg", 0f) / weightKg) * 100f));
                setField(resObj, "bhBodyFatSubCutRate", round1((getFloatField(resObj, "bhBodyFatSubCutKg", 0f) / weightKg) * 100f));

                String[] segFatKg = {"bhBodyFatKgLeftArm", "bhBodyFatKgRightArm", "bhBodyFatKgLeftLeg", "bhBodyFatKgRightLeg", "bhBodyFatKgTrunk"};
                String[] segFatRate = {"bhBodyFatRateLeftArm", "bhBodyFatRateRightArm", "bhBodyFatRateLeftLeg", "bhBodyFatRateRightLeg", "bhBodyFatRateTrunk"};
                String[] segMuscleKg = {"bhMuscleKgLeftArm", "bhMuscleKgRightArm", "bhMuscleKgLeftLeg", "bhMuscleKgRightLeg", "bhMuscleKgTrunk"};
                for (String f : segFatKg) scaleFloatField(resObj, f, fatScale, 2);
                for (String f : segFatRate) scaleFloatField(resObj, f, fatScale, 1);
                for (String f : segMuscleKg) scaleFloatField(resObj, f, ffmScale, 2);
            }

            applyClinicalEnergy(resObj, weightKg, heightCm, age, sex, actLevel, newFfmKg);

            float muscleRate = getFloatField(resObj, "bhMuscleRate", 0f);
            MovingLifeWidgetBridge.recordMeasurement(weightKg, newFatRate, muscleRate, exactBmi, getIntField(resObj, "bhBMR", 0));
        } catch (Throwable ignored) {
        }
    }

    public static void refineFourElectrodeResult(Object infoObj, Object resObj) {
        if (infoObj == null || resObj == null) return;
        try {
            int status = getIntField(resObj, "result", -1);
            if (status != 0 && getFloatField(resObj, "bhBodyFatRate", 0f) <= 0f) return;

            float weightKg = getFloatField(infoObj, "bhWeightKg", 0f);
            float heightCm = getFloatField(infoObj, "bhHeightCm", 0f);
            int age = getIntField(infoObj, "bhAge", 30);
            int sex = getIntField(infoObj, "bhSex", 1);
            int actLevel = getIntField(infoObj, "bhActivityLevel", 1);
            if (weightKg <= 5f || weightKg > 400f || heightCm <= 50f || heightCm > 260f) return;

            float heightM = heightCm / 100f;
            float exactBmi = round1(weightKg / (heightM * heightM));
            setField(resObj, "bhBMI", exactBmi);
            setField(resObj, "bhIdealWeightKg", round1(22.0f * heightM * heightM));

            float origFatRate = getFloatField(resObj, "bhBodyFatRate", 0f);
            if (origFatRate <= 1f || origFatRate >= 75f) return;

            float modelFatRate = origFatRate;
            String fourModel = readFourEleModel();
            float res50 = getFloatField(resObj, "bhRes", 0f);
            if (("sun2003".equals(fourModel) || "blend".equals(fourModel)) && res50 >= 250f && res50 <= 1200f) {
                float sunFfm = computeSun2003Ffm(weightKg, heightCm, res50, sex);
                if (sunFfm > 10f && sunFfm < weightKg * 0.96f) {
                    float sunFatRate = clamp(((weightKg - sunFfm) / weightKg) * 100f, 3f, 70f);
                    modelFatRate = "sun2003".equals(fourModel) ? sunFatRate : (origFatRate + sunFatRate) * 0.5f;
                }
            }

            float offset = parseFloatSafe(readFatOffsetPct(), 0f);
            float newFatRate = clamp(modelFatRate + offset, 3f, 70f);
            float origFatKg = getFloatField(resObj, "bhBodyFatKg", weightKg * (origFatRate / 100f));
            float newFatKg = weightKg * (newFatRate / 100f);
            float newFfmKg = Math.max(weightKg - newFatKg, 5f);

            setField(resObj, "bhBodyFatRate", round1(newFatRate));
            setField(resObj, "bhBodyFatKg", round2(newFatKg));
            setField(resObj, "bhBodyFatFreeMassKg", round2(newFfmKg));

            if (Math.abs(newFatRate - origFatRate) >= 0.05f && origFatKg > 0.1f) {
                float origFfm = Math.max(weightKg - origFatKg, 5f);
                float fatScale = newFatKg / origFatKg;
                float ffmScale = newFfmKg / origFfm;

                scaleFloatField(resObj, "bhMuscleKg", ffmScale, 2);
                scaleFloatField(resObj, "bhSkeletalMuscleKg", ffmScale, 2);
                scaleFloatField(resObj, "bhWaterKg", ffmScale, 2);
                scaleFloatField(resObj, "bhProteinKg", ffmScale, 2);
                scaleFloatField(resObj, "bhBodyFatSubCutKg", fatScale, 2);

                setField(resObj, "bhMuscleRate", round1((getFloatField(resObj, "bhMuscleKg", 0f) / weightKg) * 100f));
                setField(resObj, "bhSkeletalMuscleRate", round1((getFloatField(resObj, "bhSkeletalMuscleKg", 0f) / weightKg) * 100f));
                setField(resObj, "bhWaterRate", round1((getFloatField(resObj, "bhWaterKg", 0f) / weightKg) * 100f));
                setField(resObj, "bhProteinRate", round1((getFloatField(resObj, "bhProteinKg", 0f) / weightKg) * 100f));
                setField(resObj, "bhBodyFatSubCutRate", round1((getFloatField(resObj, "bhBodyFatSubCutKg", 0f) / weightKg) * 100f));
            }

            applyClinicalEnergy(resObj, weightKg, heightCm, age, sex, actLevel, newFfmKg);

            float muscleRate = getFloatField(resObj, "bhMuscleRate", 0f);
            MovingLifeWidgetBridge.recordMeasurement(weightKg, newFatRate, muscleRate, exactBmi, getIntField(resObj, "bhBMR", 0));
        } catch (Throwable ignored) {
        }
    }

    /**
     * Non-destructively refines historical SWeight rows as GreenDAO loads them from SQLite.
     * Pre-patch rows receive optional 4-electrode model & fatOffsetPct once; all rows get
     * idempotent exact BMI, clinical BMR, and clinical AMR.
     */
    public static void refineLoadedSWeight(Object sWeightObj) {
        if (sWeightObj == null) return;
        try {
            float weightKg = invokeFloatGetter(sWeightObj, "getWeight", 0f);
            if (weightKg <= 5f || weightKg > 400f) return;

            Object ext = invokeObjGetter(sWeightObj, "getWeightExtendData");
            if (ext == null) return;

            int heightCmInt = getDeclaredIntField(ext, "height", 0);
            if (heightCmInt <= 50 || heightCmInt > 260) return;
            float heightCm = (float) heightCmInt;
            float heightM = heightCm / 100f;
            int age = getDeclaredIntField(ext, "age", 30);
            int sex = getDeclaredIntField(ext, "sex", 1);
            int actLevel = getDeclaredIntField(ext, "activity", 1);
            int overrideAct = parseActivityLevelOverride(readActivityLevel());
            if (overrideAct >= 0) actLevel = overrideAct;

            float exactBmi = round1(weightKg / (heightM * heightM));
            setDeclaredField(sWeightObj, "bmi", exactBmi);

            float origFatRate = invokeFloatGetter(sWeightObj, "getFat", 0f);
            if (origFatRate <= 1f || origFatRate >= 75f) return;

            long rawTs = invokeLongGetter(sWeightObj, "getTimestamp", 0L);
            long tsSec = rawTs > 1_000_000_000_000L ? (rawTs / 1000L) : rawTs;
            long firstPatchTs = MovingLifeWidgetBridge.getFirstPatchTimestampSec();
            boolean isPrePatch = tsSec > 0L && firstPatchTs > 0L && tsSec < firstPatchTs;

            float newFatRate = origFatRate;
            if (isPrePatch) {
                boolean isHand = invokeBoolGetter(sWeightObj, "isHand", false);
                if (!isHand) {
                    double res50 = invokeDoubleGetter(sWeightObj, "getLfRfImpedance", 0.0);
                    String fourModel = readFourEleModel();
                    if (("sun2003".equals(fourModel) || "blend".equals(fourModel)) && res50 >= 250.0 && res50 <= 1200.0) {
                        float sunFfm = computeSun2003Ffm(weightKg, heightCm, (float) res50, sex);
                        if (sunFfm > 10f && sunFfm < weightKg * 0.96f) {
                            float sunFatRate = clamp(((weightKg - sunFfm) / weightKg) * 100f, 3f, 70f);
                            newFatRate = "sun2003".equals(fourModel) ? sunFatRate : (origFatRate + sunFatRate) * 0.5f;
                        }
                    }
                }
                float offset = parseFloatSafe(readFatOffsetPct(), 0f);
                newFatRate = clamp(newFatRate + offset, 3f, 70f);
            }

            float origFfmKg = Math.max(weightKg * (1f - origFatRate / 100f), 5f);
            float newFfmKg = Math.max(weightKg * (1f - newFatRate / 100f), 5f);

            if (isPrePatch && Math.abs(newFatRate - origFatRate) >= 0.05f) {
                float ffmScale = newFfmKg / origFfmKg;
                setDeclaredField(sWeightObj, "fat", round1(newFatRate));
                float origMuscle = invokeFloatGetter(sWeightObj, "getMuscle", 0f);
                if (origMuscle > 0f) setDeclaredField(sWeightObj, "muscle", round1(origMuscle * ffmScale));
                float origMoisture = invokeFloatGetter(sWeightObj, "getMoisture", 0f);
                if (origMoisture > 0f) setDeclaredField(sWeightObj, "moisture", round1(origMoisture * ffmScale));
            }

            String formula = readBmrFormula();
            int bmrInt = (int) invokeFloatGetter(sWeightObj, "getBmr", 0f);
            if (!"vendor".equals(formula)) {
                double bmr;
                if ("mifflin".equals(formula)) {
                    boolean isMale = (sex == 1);
                    bmr = (10.0 * weightKg) + (6.25 * heightCm) - (5.0 * age) + (isMale ? 5.0 : -161.0);
                } else if ("cunningham".equals(formula)) {
                    bmr = 500.0 + (22.0 * newFfmKg);
                } else {
                    bmr = 370.0 + (21.6 * newFfmKg);
                }
                bmrInt = Math.max(700, Math.min(4500, (int) Math.round(bmr)));
                int amrInt = Math.max(bmrInt, Math.min(7000, (int) Math.round(bmrInt * activityMultiplier(actLevel))));
                setDeclaredField(sWeightObj, "bmr", (float) bmrInt);
                setDeclaredField(sWeightObj, "amr", (float) amrInt);
            }

            float muscleRate = invokeFloatGetter(sWeightObj, "getMuscle", 0f);
            MovingLifeWidgetBridge.seedIfEmpty(weightKg, round1(newFatRate), muscleRate, exactBmi, bmrInt);
        } catch (Throwable ignored) {
        }
    }

    private static void applyClinicalEnergy(
            Object resObj,
            float weightKg,
            float heightCm,
            int age,
            int sex,
            int actLevel,
            float ffmKg
    ) {
        String formula = readBmrFormula();
        if ("vendor".equals(formula)) return;

        double bmr;
        if ("mifflin".equals(formula)) {
            boolean isMale = (sex == 1);
            bmr = (10.0 * weightKg) + (6.25 * heightCm) - (5.0 * age) + (isMale ? 5.0 : -161.0);
        } else if ("cunningham".equals(formula)) {
            bmr = 500.0 + (22.0 * ffmKg);
        } else {
            // Default: Katch-McArdle (gold standard when lean body mass is known)
            bmr = 370.0 + (21.6 * ffmKg);
        }

        int bmrInt = Math.max(700, Math.min(4500, (int) Math.round(bmr)));
        double mult = activityMultiplier(actLevel);
        int amrInt = Math.max(bmrInt, Math.min(7000, (int) Math.round(bmrInt * mult)));

        setField(resObj, "bhBMR", bmrInt);
        setField(resObj, "bhAMR", amrInt);
        setField(resObj, "bhDCI", amrInt);
    }

    /**
     * Sun et al. (2003) NIH/NHANES DEXA-validated 50kHz BIA fat-free mass equation.
     */
    private static float computeSun2003Ffm(float weightKg, float heightCm, float resOhm, int sex) {
        double h2r = (heightCm * heightCm) / resOhm;
        if (sex == 1) {
            return (float) (-10.678 + 0.262 * weightKg + 0.652 * h2r + 0.015 * resOhm);
        } else {
            return (float) (-9.529 + 0.168 * weightKg + 0.696 * h2r + 0.016 * resOhm);
        }
    }

    private static double activityMultiplier(int actLevel) {
        switch (actLevel) {
            case 0: return 1.20; // Sedentary
            case 1: return 1.375; // Lightly active
            case 2: return 1.55; // Moderately active
            case 3: return 1.725; // Very active / Athlete
            case 4: return 1.90; // Extra active
            default: return 1.375;
        }
    }

    private static int parseActivityLevelOverride(String raw) {
        if ("sedentary".equals(raw)) return 0;
        if ("light".equals(raw)) return 1;
        if ("moderate".equals(raw)) return 2;
        if ("athlete".equals(raw)) return 3;
        return -1;
    }

    private static void scaleFloatField(Object target, String name, float scale, int decimals) {
        float val = getFloatField(target, name, -1f);
        if (val > 0f) {
            float scaled = val * scale;
            setField(target, name, decimals == 1 ? round1(scaled) : round2(scaled));
        }
    }

    private static float getFloatField(Object obj, String name, float fallback) {
        try {
            Field f = obj.getClass().getField(name);
            return f.getFloat(obj);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int getIntField(Object obj, String name, int fallback) {
        try {
            Field f = obj.getClass().getField(name);
            return f.getInt(obj);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static String getStringField(Object obj, String name) {
        try {
            Field f = obj.getClass().getField(name);
            Object v = f.get(obj);
            return v instanceof String ? (String) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void setField(Object obj, String name, Object value) {
        try {
            Field f = obj.getClass().getField(name);
            f.set(obj, value);
        } catch (Throwable ignored) {
        }
    }

    private static float parseFloatSafe(String raw, float fallback) {
        try {
            return Float.parseFloat(raw.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static float round1(float v) {
        return Math.round(v * 10f) / 10f;
    }

    private static float round2(float v) {
        return Math.round(v * 100f) / 100f;
    }

    private static float invokeFloatGetter(Object obj, String method, float fallback) {
        try {
            Method m = obj.getClass().getMethod(method);
            Object v = m.invoke(obj);
            return v instanceof Number ? ((Number) v).floatValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static double invokeDoubleGetter(Object obj, String method, double fallback) {
        try {
            Method m = obj.getClass().getMethod(method);
            Object v = m.invoke(obj);
            return v instanceof Number ? ((Number) v).doubleValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static long invokeLongGetter(Object obj, String method, long fallback) {
        try {
            Method m = obj.getClass().getMethod(method);
            Object v = m.invoke(obj);
            return v instanceof Number ? ((Number) v).longValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static boolean invokeBoolGetter(Object obj, String method, boolean fallback) {
        try {
            Method m = obj.getClass().getMethod(method);
            Object v = m.invoke(obj);
            return v instanceof Boolean ? (Boolean) v : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static Object invokeObjGetter(Object obj, String method) {
        try {
            Method m = obj.getClass().getMethod(method);
            return m.invoke(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int getDeclaredIntField(Object obj, String name, int fallback) {
        Class<?> cur = obj.getClass();
        while (cur != null && cur != Object.class) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f.getInt(obj);
            } catch (Throwable ignored) {
                cur = cur.getSuperclass();
            }
        }
        return fallback;
    }

    private static void setDeclaredField(Object obj, String name, Object value) {
        Class<?> cur = obj.getClass();
        while (cur != null && cur != Object.class) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                f.set(obj, value);
                return;
            } catch (Throwable ignored) {
                cur = cur.getSuperclass();
            }
        }
    }
}
