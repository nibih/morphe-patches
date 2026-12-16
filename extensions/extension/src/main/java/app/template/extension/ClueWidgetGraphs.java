package app.template.extension;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * Renders crisp, anti-aliased Clue-native Cycle Ring and Phase Timeline Bar bitmaps for
 * RemoteViews home-screen widgets.
 */
@SuppressWarnings("unused")
public class ClueWidgetGraphs {

    private static final class GraphColors {
        final int track;
        final int period;
        final int fertile;
        final int ovulation;
        final int pms;
        final int textPrimary;
        final int textMuted;
        final int markerHalo;

        GraphColors(String theme) {
            if ("dark".equals(theme) || "transparent".equals(theme)) {
                track = 0x33FFFFFF;
                period = 0xFFE86C6C;
                fertile = 0xFF88D8F4;
                ovulation = 0xFFB8ECFF;
                pms = 0xFFC29BFF;
                textPrimary = 0xFFFCFCF8;
                textMuted = 0xB3FCFCF8;
                markerHalo = 0xFF1E1E24;
            } else if ("material_you".equals(theme)) {
                track = 0x33FFFFFF;
                period = 0xFFE86C6C;
                fertile = 0xFF88D8F4;
                ovulation = 0xFFB8ECFF;
                pms = 0xFFC29BFF;
                textPrimary = 0xFFF5F5F5;
                textMuted = 0xB3E0E0E0;
                markerHalo = 0xFF202024;
            } else {
                // Clue Native (sampled from Clue's CycleView & Tracking widgets)
                track = 0xFFE8E8E4;
                period = 0xFFE03034;
                fertile = 0xFF1C7898;
                ovulation = 0xFF29A8C8;
                pms = 0xFF9B6BCC;
                textPrimary = 0xFF343430;
                textMuted = 0xFF7C7878;
                markerHalo = 0xFFFCFCF8;
            }
        }
    }

    public static Bitmap renderCycleRing(
            ClueWidgetBridge.Snapshot snap,
            String theme,
            int sizePx,
            boolean showSubLabel
    ) {
        Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        GraphColors c = new GraphColors(theme);

        float stroke = Math.max(sizePx * 0.105f, 6f);
        float pad = stroke * 0.72f;
        RectF oval = new RectF(pad, pad, sizePx - pad, sizePx - pad);

        Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        // 1. Base track
        arcPaint.setColor(c.track);
        canvas.drawArc(oval, 0f, 360f, false, arcPaint);

        int len = Math.max(snap.cycleLength, 14);
        if (snap.synced) {
            // 2. Period arc (Day 1..periodLength)
            int pLen = Math.max(1, Math.min(snap.periodLength, len));
            drawDayArc(canvas, oval, arcPaint, c.period, 1, pLen, len);

            // 3. Fertile arc
            if (snap.fertileStartDay > 0 && snap.fertileEndDay >= snap.fertileStartDay) {
                drawDayArc(canvas, oval, arcPaint, c.fertile, snap.fertileStartDay, snap.fertileEndDay, len);
            }

            // 4. PMS arc
            if (snap.pmsStartDay > 0 && snap.pmsEndDay >= snap.pmsStartDay) {
                drawDayArc(canvas, oval, arcPaint, c.pms, snap.pmsStartDay, snap.pmsEndDay, len);
            }

            // 5. Ovulation highlight dot on the ring
            float cx = sizePx / 2f;
            float cy = sizePx / 2f;
            float r = (sizePx - 2f * pad) / 2f;

            Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            dotPaint.setStyle(Paint.Style.FILL);
            if (snap.ovulationDay > 0) {
                double ovAngle = dayAngleRad(snap.ovulationDay, len);
                float ox = cx + (float) (r * Math.cos(ovAngle));
                float oy = cy + (float) (r * Math.sin(ovAngle));
                dotPaint.setColor(c.ovulation);
                canvas.drawCircle(ox, oy, stroke * 0.42f, dotPaint);
            }

            // 6. Current day marker (contrasting halo + active indicator)
            int clampedDay = Math.max(1, Math.min(snap.cycleDay, len));
            double dayAngle = dayAngleRad(clampedDay, len);
            float dx = cx + (float) (r * Math.cos(dayAngle));
            float dy = cy + (float) (r * Math.sin(dayAngle));

            dotPaint.setColor(c.markerHalo);
            canvas.drawCircle(dx, dy, stroke * 0.64f, dotPaint);
            dotPaint.setColor(c.textPrimary);
            canvas.drawCircle(dx, dy, stroke * 0.38f, dotPaint);
        }

        // 7. Center day number (+ optional "of X" sub-label)
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(c.textPrimary);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        String mainText = snap.synced ? String.valueOf(snap.cycleDay) : "--";
        if (showSubLabel && snap.synced) {
            textPaint.setTextSize(sizePx * 0.27f);
            float mainY = sizePx * 0.50f;
            canvas.drawText(mainText, sizePx / 2f, mainY, textPaint);

            Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            subPaint.setTextAlign(Paint.Align.CENTER);
            subPaint.setColor(c.textMuted);
            subPaint.setTextSize(sizePx * 0.115f);
            canvas.drawText("of " + len, sizePx / 2f, mainY + sizePx * 0.145f, subPaint);
        } else {
            textPaint.setTextSize(sizePx * 0.31f);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baseline = (sizePx / 2f) - ((fm.ascent + fm.descent) / 2f);
            canvas.drawText(mainText, sizePx / 2f, baseline, textPaint);
        }

        return bmp;
    }

    public static Bitmap renderTimelineBar(
            ClueWidgetBridge.Snapshot snap,
            String theme,
            int widthPx,
            int heightPx
    ) {
        Bitmap bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        GraphColors c = new GraphColors(theme);

        float barH = heightPx * 0.48f;
        float top = (heightPx - barH) / 2f;
        float bottom = top + barH;
        float hPad = heightPx * 0.45f;
        float usableW = widthPx - (2f * hPad);
        float radius = barH / 2f;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);

        // 1. Base track
        p.setColor(c.track);
        canvas.drawRoundRect(new RectF(hPad, top, hPad + usableW, bottom), radius, radius, p);

        int len = Math.max(snap.cycleLength, 14);
        if (snap.synced) {
            // 2. Period segment
            int pLen = Math.max(1, Math.min(snap.periodLength, len));
            drawDayBarSegment(canvas, p, c.period, hPad, usableW, top, bottom, radius, 1, pLen, len);

            // 3. Fertile segment
            if (snap.fertileStartDay > 0 && snap.fertileEndDay >= snap.fertileStartDay) {
                drawDayBarSegment(canvas, p, c.fertile, hPad, usableW, top, bottom, radius,
                        snap.fertileStartDay, snap.fertileEndDay, len);
            }

            // 4. PMS segment
            if (snap.pmsStartDay > 0 && snap.pmsEndDay >= snap.pmsStartDay) {
                drawDayBarSegment(canvas, p, c.pms, hPad, usableW, top, bottom, radius,
                        snap.pmsStartDay, snap.pmsEndDay, len);
            }

            // 5. Today marker
            int clampedDay = Math.max(1, Math.min(snap.cycleDay, len));
            float mx = hPad + usableW * ((clampedDay - 0.5f) / len);
            float my = heightPx / 2f;
            p.setColor(c.markerHalo);
            canvas.drawCircle(mx, my, heightPx * 0.42f, p);
            p.setColor(c.textPrimary);
            canvas.drawCircle(mx, my, heightPx * 0.25f, p);
        }

        return bmp;
    }

    private static double dayAngleRad(int day, int totalDays) {
        double deg = -90.0 + ((day - 0.5) / totalDays) * 360.0;
        return Math.toRadians(deg);
    }

    private static void drawDayArc(
            Canvas canvas,
            RectF oval,
            Paint paint,
            int color,
            int startDay,
            int endDay,
            int totalDays
    ) {
        float startAngle = -90f + ((startDay - 1f) / totalDays) * 360f;
        float sweepAngle = Math.max(((endDay - startDay + 1f) / totalDays) * 360f, 6f);
        paint.setColor(color);
        canvas.drawArc(oval, startAngle, sweepAngle, false, paint);
    }

    private static void drawDayBarSegment(
            Canvas canvas,
            Paint paint,
            int color,
            float hPad,
            float usableW,
            float top,
            float bottom,
            float radius,
            int startDay,
            int endDay,
            int totalDays
    ) {
        float left = hPad + usableW * ((startDay - 1f) / totalDays);
        float right = hPad + usableW * ((float) endDay / totalDays);
        if (right - left < radius * 2f) {
            right = Math.min(hPad + usableW, left + radius * 2f);
        }
        paint.setColor(color);
        canvas.drawRoundRect(new RectF(left, top, right, bottom), radius, radius, paint);
    }
}
