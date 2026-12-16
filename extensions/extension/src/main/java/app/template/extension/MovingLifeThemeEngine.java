package app.template.extension;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.EditText;
import android.widget.TextView;

/**
 * Global Dark / AMOLED Fitness Lab palette & non-destructive view-tree restyler for MovingLife.
 * Keeps all BLE/Wi-Fi drivers and native layouts functional while unifying every screen into a
 * cohesive Whoop / Oura / Garmin dark aesthetic.
 */
@SuppressWarnings("unused")
public class MovingLifeThemeEngine {

    public static final String TAG_FITNESS_LAB = "ml_fitness_lab_root";
    private static final int TAG_STYLED_KEY = 0x5F4D4C01;

    public static String readThemeStyle() {
        return "amoled"; // Patched at build time by MovingLifeUiRevampPatch.
    }

    public static String readAccent() {
        return "cyan"; // Patched at build time by MovingLifeUiRevampPatch.
    }

    public static String readStartInLab() {
        return "true"; // Patched at build time by MovingLifeUiRevampPatch.
    }

    public static final class LabPalette {
        public final int bg;
        public final int surface;
        public final int surfaceElevated;
        public final int border;
        public final int textPrimary;
        public final int textSecondary;
        public final int textMuted;
        public final int accent;
        public final int accentSoft;
        public final int emerald;
        public final int amber;
        public final int coral;
        public final int violet;

        LabPalette(String style, String accentKey) {
            if ("slate".equals(style)) {
                bg = 0xFF111622;
                surface = 0xFF1A2233;
                surfaceElevated = 0xFF232E45;
                border = 0xFF313F5C;
            } else if ("midnight".equals(style)) {
                bg = 0xFF0C0F16;
                surface = 0xFF151A26;
                surfaceElevated = 0xFF1E2536;
                border = 0xFF2A3347;
            } else {
                // Pure AMOLED Fitness Lab
                bg = 0xFF050608;
                surface = 0xFF10131C;
                surfaceElevated = 0xFF171C28;
                border = 0xFF232A3B;
            }
            textPrimary = 0xFFF3F6FC;
            textSecondary = 0xFFA4B0C5;
            textMuted = 0xFF6B778D;
            emerald = 0xFF22E58A;
            amber = 0xFFFFB547;
            coral = 0xFFFF5C77;
            violet = 0xFFA67BFF;

            if ("emerald".equals(accentKey)) {
                accent = 0xFF22E58A;
                accentSoft = 0x2622E58A;
            } else if ("coral".equals(accentKey)) {
                accent = 0xFFFF5C77;
                accentSoft = 0x26FF5C77;
            } else if ("violet".equals(accentKey)) {
                accent = 0xFFA67BFF;
                accentSoft = 0x26A67BFF;
            } else if ("gold".equals(accentKey)) {
                accent = 0xFFFFB547;
                accentSoft = 0x26FFB547;
            } else {
                accent = 0xFF00E5CC;
                accentSoft = 0x2600E5CC;
            }
        }
    }

    public static LabPalette palette() {
        return palette(null);
    }

    public static LabPalette palette(android.content.Context ctx) {
        return new LabPalette(MovingLifePrefs.getThemeStyle(ctx), MovingLifePrefs.getAccent(ctx));
    }

    public static void applyGlobalDarkTheme(final Activity activity) {
        if (activity == null) return;
        try {
            MovingLifePrefs.init(activity);
            final LabPalette p = palette(activity);
            Window w = activity.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(p.bg));
                try {
                    w.setStatusBarColor(p.bg);
                    w.setNavigationBarColor(p.bg);
                } catch (Throwable ignored) {
                }
                View decor = w.getDecorView();
                if (decor != null) {
                    int flags = decor.getSystemUiVisibility();
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= 26) {
                        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                    decor.setSystemUiVisibility(flags);
                }
            }

            final View content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            content.post(new Runnable() {
                @Override
                public void run() {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        styleViewTree(content, p, 0);
                    }
                }
            });

            final long[] lastPassMs = new long[]{0L};
            content.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    long now = System.currentTimeMillis();
                    if (now - lastPassMs[0] < 350L) return;
                    lastPassMs[0] = now;
                    styleViewTree(content, p, 0);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void styleViewTree(View v, LabPalette p, int depth) {
        if (v == null || depth > 28) return;
        if (TAG_FITNESS_LAB.equals(v.getTag())) return;

        try {
            Drawable bg = v.getBackground();
            if (bg instanceof ColorDrawable) {
                int c = ((ColorDrawable) bg).getColor();
                if (Color.alpha(c) > 200 && isLightNeutral(c)) {
                    v.setBackgroundColor(depth <= 2 ? p.bg : p.surface);
                }
            } else if (bg instanceof GradientDrawable && v.getTag(TAG_STYLED_KEY) == null) {
                // Leave custom colored badges/buttons untouched; only tag visited.
                v.setTag(TAG_STYLED_KEY, Boolean.TRUE);
            }

            if (v instanceof TextView) {
                TextView tv = (TextView) v;
                int tc = tv.getCurrentTextColor();
                if (Color.alpha(tc) > 150 && isDarkNeutral(tc)) {
                    tv.setTextColor(tv.getTextSize() >= 40f ? p.textPrimary : p.textSecondary);
                }
                if (v instanceof EditText) {
                    tv.setHintTextColor(p.textMuted);
                }
            }

            if (v instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) v;
                int count = vg.getChildCount();
                for (int i = 0; i < count; i++) {
                    styleViewTree(vg.getChildAt(i), p, depth + 1);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isLightNeutral(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        float lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f;
        return lum > 0.78f && (max - min) < 28;
    }

    private static boolean isDarkNeutral(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        float lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f;
        return lum < 0.38f && (max - min) < 30;
    }

    public static GradientDrawable roundedCard(int fillColor, int borderColor, float radiusPx, int borderPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(radiusPx);
        gd.setColor(fillColor);
        if (borderPx > 0 && Color.alpha(borderColor) > 0) {
            gd.setStroke(borderPx, borderColor);
        }
        return gd;
    }

    /**
     * Skips MovingLife's repetitive onboarding guide screen when the user already has
     * local weigh-ins stored in SQLite.
     */
    public static boolean maybeSkipOnboarding(Activity activity) {
        if (activity == null) return false;
        try {
            if (!MovingLifeWidgetBridge.hasExistingLocalWeights(activity)) return false;
            android.content.Intent i = new android.content.Intent();
            i.setClassName(activity.getPackageName(), "com.moving.movinglife.ui.home.HomeActivity");
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(i);
            activity.finish();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
