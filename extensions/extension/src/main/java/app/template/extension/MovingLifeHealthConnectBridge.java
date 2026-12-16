package app.template.extension;

import android.content.Context;
import android.content.pm.PackageManager;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Runtime Health Connect body-composition sync bridge for MovingLife 2.0.
 * Intercepts HealthConnectClient.insertRecords(List, Continuation) and, whenever MovingLife
 * writes a WeightRecord, automatically appends LeanBodyMassRecord, BoneMassRecord,
 * BodyWaterMassRecord, and BasalMetabolicRateRecord for every permission the user has granted.
 */
@SuppressWarnings("unused")
public class MovingLifeHealthConnectBridge {

    private static final String WEIGHT_RECORD = "androidx.health.connect.client.records.WeightRecord";
    private static final String LEAN_RECORD = "androidx.health.connect.client.records.LeanBodyMassRecord";
    private static final String BONE_RECORD = "androidx.health.connect.client.records.BoneMassRecord";
    private static final String WATER_RECORD = "androidx.health.connect.client.records.BodyWaterMassRecord";
    private static final String BMR_RECORD = "androidx.health.connect.client.records.BasalMetabolicRateRecord";
    private static final String METADATA_CLASS = "androidx.health.connect.client.records.metadata.Metadata";
    private static final String MASS_CLASS = "androidx.health.connect.client.units.Mass";
    private static final String POWER_CLASS = "androidx.health.connect.client.units.Power";

    private static final String PERM_LEAN = "android.permission.health.WRITE_LEAN_BODY_MASS";
    private static final String PERM_BONE = "android.permission.health.WRITE_BONE_MASS";
    private static final String PERM_WATER = "android.permission.health.WRITE_BODY_WATER_MASS";
    private static final String PERM_BMR = "android.permission.health.WRITE_BASAL_METABOLIC_RATE";

    public static List<?> augmentRecords(List<?> original) {
        if (original == null || original.isEmpty()) return original;
        try {
            Object weightRecord = null;
            boolean alreadyHasExtra = false;
            for (int i = 0; i < original.size(); i++) {
                Object rec = original.get(i);
                if (rec == null) continue;
                String name = rec.getClass().getName();
                if (WEIGHT_RECORD.equals(name)) {
                    weightRecord = rec;
                } else if (LEAN_RECORD.equals(name) || BONE_RECORD.equals(name)
                        || WATER_RECORD.equals(name) || BMR_RECORD.equals(name)) {
                    alreadyHasExtra = true;
                }
            }
            if (weightRecord == null || alreadyHasExtra) return original;

            Context ctx = MovingLifeWidgetBridge.getAppContext();
            if (ctx == null) return original;

            MovingLifeWidgetBridge.InsightsSnapshot ins = MovingLifeWidgetBridge.readInsightsSnapshot(ctx);
            if (ins.weightKg <= 5f) return original;

            ClassLoader cl = weightRecord.getClass().getClassLoader();
            Instant time = (Instant) weightRecord.getClass().getMethod("getTime").invoke(weightRecord);
            ZoneOffset zoneOffset = (ZoneOffset) weightRecord.getClass().getMethod("getZoneOffset").invoke(weightRecord);
            Object metadata = weightRecord.getClass().getMethod("getMetadata").invoke(weightRecord);
            if (time == null || metadata == null) return original;

            Class<?> metaCls = Class.forName(METADATA_CLASS, false, cl);
            Class<?> massCls = Class.forName(MASS_CLASS, false, cl);
            Class<?> powerCls = Class.forName(POWER_CLASS, false, cl);

            List<Object> augmented = new ArrayList<>(original);
            int added = 0;

            if (hasPerm(ctx, PERM_LEAN) && ins.ffmKg > 5f && ins.ffmKg < 260f) {
                Object mass = createMassKg(massCls, ins.ffmKg);
                Object rec = createRecord(cl, LEAN_RECORD, Instant.class, ZoneOffset.class, massCls, metaCls,
                        time, zoneOffset, mass, metadata);
                if (rec != null) {
                    augmented.add(rec);
                    added++;
                }
            }

            double boneKg = ins.bonePct > 0.5f ? (ins.weightKg * ins.bonePct / 100.0) : 0.0;
            if (hasPerm(ctx, PERM_BONE) && boneKg >= 0.8 && boneKg <= 12.0) {
                Object mass = createMassKg(massCls, boneKg);
                Object rec = createRecord(cl, BONE_RECORD, Instant.class, ZoneOffset.class, massCls, metaCls,
                        time, zoneOffset, mass, metadata);
                if (rec != null) {
                    augmented.add(rec);
                    added++;
                }
            }

            double waterKg = ins.waterPct > 15f ? (ins.weightKg * ins.waterPct / 100.0) : 0.0;
            if (hasPerm(ctx, PERM_WATER) && waterKg >= 5.0 && waterKg <= 180.0) {
                Object mass = createMassKg(massCls, waterKg);
                Object rec = createRecord(cl, WATER_RECORD, Instant.class, ZoneOffset.class, massCls, metaCls,
                        time, zoneOffset, mass, metadata);
                if (rec != null) {
                    augmented.add(rec);
                    added++;
                }
            }

            if (hasPerm(ctx, PERM_BMR) && ins.bmr >= 700 && ins.bmr <= 4500) {
                Object power = createPowerKcalPerDay(powerCls, ins.bmr);
                Object rec = createRecord(cl, BMR_RECORD, Instant.class, ZoneOffset.class, powerCls, metaCls,
                        time, zoneOffset, power, metadata);
                if (rec != null) {
                    augmented.add(rec);
                    added++;
                }
            }

            return added > 0 ? augmented : original;
        } catch (Throwable ignored) {
            return original;
        }
    }

    private static boolean hasPerm(Context ctx, String perm) {
        try {
            return ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object createMassKg(Class<?> massCls, double kg) throws Exception {
        try {
            Method m = massCls.getMethod("kilograms", double.class);
            return m.invoke(null, kg);
        } catch (Throwable ignored) {
            Field f = massCls.getField("Companion");
            Object comp = f.get(null);
            Method m = comp.getClass().getMethod("kilograms", double.class);
            return m.invoke(comp, kg);
        }
    }

    private static Object createPowerKcalPerDay(Class<?> powerCls, double kcalPerDay) throws Exception {
        try {
            Method m = powerCls.getMethod("kilocaloriesPerDay", double.class);
            return m.invoke(null, kcalPerDay);
        } catch (Throwable ignored) {
            Field f = powerCls.getField("Companion");
            Object comp = f.get(null);
            Method m = comp.getClass().getMethod("kilocaloriesPerDay", double.class);
            return m.invoke(comp, kcalPerDay);
        }
    }

    private static Object createRecord(
            ClassLoader cl,
            String recordClassName,
            Class<?> tCls,
            Class<?> zCls,
            Class<?> valCls,
            Class<?> metaCls,
            Instant time,
            ZoneOffset zoneOffset,
            Object valueObj,
            Object metadata
    ) {
        if (valueObj == null) return null;
        try {
            Class<?> recCls = Class.forName(recordClassName, false, cl);
            Constructor<?> ctor = recCls.getConstructor(tCls, zCls, valCls, metaCls);
            return ctor.newInstance(time, zoneOffset, valueObj, metadata);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
