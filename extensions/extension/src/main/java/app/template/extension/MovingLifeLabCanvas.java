package app.template.extension;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Custom hardware-accelerated Canvas views for MovingLife 2.0 Dark / AMOLED Fitness Lab:
 * - HeroScoreRingView (concentric Body Score + Lean/Fat ring, kg/lb aware)
 * - TrendAreaChartView (touch-scrubbable multi-metric 7-day EMA area chart + crosshair HUD)
 * - SegmentalHeatmapView (8-electrode body silhouette heatmap + L/R symmetry, kg/lb aware)
 * - AgesComparisonView (6 Body Ages vs. chronological age reference line)
 * - FourCompartmentBarView (Water + Protein + Fat + Bone conservation bar)
 * - MacroSplitBarView (Protein + Carbs + Fat daily coaching bar)
 */
@SuppressWarnings("unused")
public class MovingLifeLabCanvas {

    private static final DateTimeFormatter SCRUB_DATE = DateTimeFormatter.ofPattern("MMM d", Locale.US);

    private static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    public static final class HeroScoreRingView extends View {
        private final MovingLifeThemeEngine.LabPalette p;
        private MovingLifeWidgetBridge.InsightsSnapshot snap;
        private String deltaText = "";
        private boolean imperial = false;

        public HeroScoreRingView(Context ctx, MovingLifeThemeEngine.LabPalette palette) {
            super(ctx);
            this.p = palette;
        }

        public void setData(MovingLifeWidgetBridge.InsightsSnapshot s, String delta) {
            setData(s, delta, MovingLifePrefs.isImperial(getContext()));
        }

        public void setData(MovingLifeWidgetBridge.InsightsSnapshot s, String delta, boolean imperial) {
            this.snap = s;
            this.deltaText = delta != null ? delta : "";
            this.imperial = imperial;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float size = Math.min(w, h);
            float cx = w / 2f;
            float cy = h / 2f;
            float outerStroke = size * 0.068f;
            float innerStroke = size * 0.036f;
            float outerR = (size / 2f) - outerStroke * 1.15f;
            float innerR = outerR - outerStroke * 0.92f;

            RectF outerOval = new RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR);
            RectF innerOval = new RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR);

            Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
            track.setStyle(Paint.Style.STROKE);
            track.setStrokeCap(Paint.Cap.ROUND);
            track.setColor(0x1EFFFFFF);
            track.setStrokeWidth(outerStroke);
            canvas.drawArc(outerOval, 135f, 270f, false, track);

            track.setStrokeWidth(innerStroke);
            track.setColor(0x14FFFFFF);
            canvas.drawArc(innerOval, 135f, 270f, false, track);

            int score = snap != null && snap.bodyScore > 0 ? snap.bodyScore : 0;
            float fatPct = snap != null ? snap.fatPct : 0f;
            float leanFrac = fatPct > 1f ? Math.max(0.15f, Math.min(0.95f, (100f - fatPct) / 100f)) : 0f;

            if (score > 0) {
                float sweep = 270f * (Math.min(100, score) / 100f);
                Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
                glow.setStyle(Paint.Style.STROKE);
                glow.setStrokeCap(Paint.Cap.ROUND);
                glow.setStrokeWidth(outerStroke * 1.65f);
                glow.setColor(withAlpha(p.accent, 42));
                canvas.drawArc(outerOval, 135f, sweep, false, glow);

                Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
                arc.setStyle(Paint.Style.STROKE);
                arc.setStrokeCap(Paint.Cap.ROUND);
                arc.setStrokeWidth(outerStroke);
                arc.setColor(p.accent);
                canvas.drawArc(outerOval, 135f, sweep, false, arc);
            }

            if (leanFrac > 0f) {
                Paint innerArc = new Paint(Paint.ANTI_ALIAS_FLAG);
                innerArc.setStyle(Paint.Style.STROKE);
                innerArc.setStrokeCap(Paint.Cap.ROUND);
                innerArc.setStrokeWidth(innerStroke);
                innerArc.setColor(p.emerald);
                canvas.drawArc(innerOval, 135f, 270f * leanFrac, false, innerArc);
            }

            Paint lbl = new Paint(Paint.ANTI_ALIAS_FLAG);
            lbl.setTextAlign(Paint.Align.CENTER);
            lbl.setColor(p.textMuted);
            lbl.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            lbl.setTextSize(size * 0.052f);
            String topLabel = score > 0 ? ("BODY SCORE  " + score + " / 100") : "MOVINGLIFE 2.0";
            canvas.drawText(topLabel, cx, cy - size * 0.145f, lbl);

            Paint hero = new Paint(Paint.ANTI_ALIAS_FLAG);
            hero.setTextAlign(Paint.Align.CENTER);
            hero.setColor(p.textPrimary);
            hero.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            hero.setTextSize(size * 0.175f);
            String weightStr = (snap != null && snap.weightKg > 5f)
                    ? String.format(Locale.US, "%.1f", MovingLifePrefs.displayWeight(snap.weightKg, imperial))
                    : "--.-";
            Paint.FontMetrics fm = hero.getFontMetrics();
            float heroBase = cy - ((fm.ascent + fm.descent) / 2f) + size * 0.01f;
            canvas.drawText(weightStr, cx, heroBase, hero);

            Paint unit = new Paint(Paint.ANTI_ALIAS_FLAG);
            unit.setTextAlign(Paint.Align.CENTER);
            unit.setColor(p.accent);
            unit.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            unit.setTextSize(size * 0.062f);
            String unitStr = MovingLifePrefs.weightUnit(imperial);
            String sub = (snap != null && snap.weightKg > 5f)
                    ? (unitStr + (!deltaText.isEmpty() ? ("  \u00B7  " + deltaText) : ""))
                    : "Tap Weigh In to start";
            canvas.drawText(sub, cx, cy + size * 0.165f, unit);

            if (snap != null && snap.weightKg > 5f && snap.bodyAge > 0) {
                Paint ageP = new Paint(Paint.ANTI_ALIAS_FLAG);
                ageP.setTextAlign(Paint.Align.CENTER);
                ageP.setColor(p.textSecondary);
                ageP.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                ageP.setTextSize(size * 0.056f);
                int diff = snap.bodyAge - snap.chronoAge;
                String diffStr = diff < 0 ? (" (" + (-diff) + "y younger)") : (diff > 0 ? (" (+" + diff + "y)") : "");
                canvas.drawText("Body Age " + snap.bodyAge + diffStr, cx, cy + size * 0.34f, ageP);
            }
        }
    }

    public static final class TrendAreaChartView extends View {
        private final MovingLifeThemeEngine.LabPalette p;
        private List<Long> timestampsSec;
        private List<Float> values;
        private String unitSuffix = "kg";
        private float goalValue = 0f;
        private boolean lowerIsBetter = true;

        private int scrubIndex = -1;
        private boolean dragging = false;
        private float downX = 0f;
        private float downY = 0f;

        public TrendAreaChartView(Context ctx, MovingLifeThemeEngine.LabPalette palette) {
            super(ctx);
            this.p = palette;
        }

        public void setData(List<Float> vals, float goalW) {
            boolean imp = MovingLifePrefs.isImperial(getContext());
            java.util.ArrayList<Float> converted = new java.util.ArrayList<>();
            if (vals != null) {
                for (float v : vals) converted.add(MovingLifePrefs.displayWeight(v, imp));
            }
            float g = goalW > 10f ? MovingLifePrefs.displayWeight(goalW, imp) : 0f;
            setRichData(null, converted, MovingLifePrefs.weightUnit(imp), g, true);
        }

        public void setRichData(List<Long> timestampsSec, List<Float> vals, String unitSuffix,
                                float goalValue, boolean lowerIsBetter) {
            this.timestampsSec = timestampsSec;
            this.values = vals;
            this.unitSuffix = unitSuffix != null ? unitSuffix : "";
            this.goalValue = goalValue;
            this.lowerIsBetter = lowerIsBetter;
            this.scrubIndex = -1;
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (values == null || values.size() < 2) return super.onTouchEvent(event);
            float padL = dp(getContext(), 40);
            float padR = dp(getContext(), 12);
            float uw = Math.max(20f, getWidth() - padL - padR);
            int action = event.getActionMasked();
            float x = event.getX();
            float y = event.getY();

            if (action == MotionEvent.ACTION_DOWN) {
                downX = x;
                downY = y;
                dragging = false;
                scrubIndex = indexForX(x, padL, uw);
                invalidate();
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (Math.abs(x - downX) > dp(getContext(), 5) && Math.abs(x - downX) >= Math.abs(y - downY)) {
                    dragging = true;
                    ViewParent parent = getParent();
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                }
                scrubIndex = indexForX(x, padL, uw);
                invalidate();
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                if (dragging || action == MotionEvent.ACTION_CANCEL) {
                    scrubIndex = -1;
                    invalidate();
                } else {
                    int tapped = indexForX(x, padL, uw);
                    scrubIndex = (tapped == scrubIndex) ? tapped : tapped;
                    invalidate();
                }
                dragging = false;
                return true;
            }
            return super.onTouchEvent(event);
        }

        private int indexForX(float x, float padL, float uw) {
            float frac = Math.max(0f, Math.min(1f, (x - padL) / uw));
            int idx = Math.round(frac * (values.size() - 1));
            return Math.max(0, Math.min(values.size() - 1, idx));
        }

        private String fmt(float v) {
            if ("kcal".equals(unitSuffix)) {
                return String.format(Locale.US, "%.0f", v);
            }
            return String.format(Locale.US, "%.1f", v);
        }

        private String fmtSigned(float v) {
            if ("kcal".equals(unitSuffix)) {
                return String.format(Locale.US, "%+.0f", v);
            }
            return String.format(Locale.US, "%+.1f", v);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float padL = dp(getContext(), 40);
            float padR = dp(getContext(), 12);
            float padT = dp(getContext(), scrubIndex >= 0 ? 28 : 14);
            float padB = dp(getContext(), 22);
            float uw = Math.max(20f, w - padL - padR);
            float uh = Math.max(20f, h - padT - padB);

            Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
            grid.setColor(0x16FFFFFF);
            grid.setStrokeWidth(dp(getContext(), 1));
            for (int i = 0; i <= 3; i++) {
                float y = padT + (uh * i / 3f);
                canvas.drawLine(padL, y, padL + uw, y, grid);
            }

            if (values == null || values.size() < 2) {
                Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
                empty.setColor(p.textMuted);
                empty.setTextAlign(Paint.Align.CENTER);
                empty.setTextSize(dp(getContext(), 12));
                canvas.drawText("Weigh in at least twice to chart your interactive 7-day EMA trend", w / 2f, h / 2f, empty);
                return;
            }

            int n = values.size();
            float min = Float.MAX_VALUE;
            float max = -Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                float v = values.get(i);
                if (v < min) min = v;
                if (v > max) max = v;
            }
            if (goalValue > 0f && Math.abs(goalValue - min) < Math.max(12f, (max - min) * 1.5f)) {
                min = Math.min(min, goalValue);
                max = Math.max(max, goalValue);
            }
            float padVal = Math.max((max - min) * 0.18f, "kcal".equals(unitSuffix) ? 25f : 0.4f);
            float lo = min - padVal;
            float hi = max + padVal;
            float span = Math.max(hi - lo, 0.5f);

            Paint axisP = new Paint(Paint.ANTI_ALIAS_FLAG);
            axisP.setColor(p.textMuted);
            axisP.setTextSize(dp(getContext(), 9.2f));
            axisP.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(fmt(hi), padL - dp(getContext(), 6), padT + dp(getContext(), 4), axisP);
            canvas.drawText(fmt((hi + lo) / 2f), padL - dp(getContext(), 6), padT + uh / 2f + dp(getContext(), 3), axisP);
            canvas.drawText(fmt(lo), padL - dp(getContext(), 6), padT + uh + dp(getContext(), 3), axisP);

            if (goalValue >= lo && goalValue <= hi) {
                float gy = padT + uh * (1f - (goalValue - lo) / span);
                Paint gPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                gPaint.setStyle(Paint.Style.STROKE);
                gPaint.setColor(p.emerald);
                gPaint.setStrokeWidth(dp(getContext(), 1.2f));
                gPaint.setPathEffect(new DashPathEffect(new float[]{dp(getContext(), 5), dp(getContext(), 4)}, 0));
                canvas.drawLine(padL, gy, padL + uw, gy, gPaint);
            }

            float[] xs = new float[n];
            float[] yRaws = new float[n];
            float[] yEmas = new float[n];
            float[] emaVals = new float[n];

            Path emaPath = new Path();
            Path fillPath = new Path();
            Paint rawDot = new Paint(Paint.ANTI_ALIAS_FLAG);
            rawDot.setStyle(Paint.Style.FILL);
            rawDot.setColor(0x55FFFFFF);

            double alpha = 2.0 / 8.0;
            double ema = values.get(0);
            float prevX = 0f, prevY = 0f;

            for (int i = 0; i < n; i++) {
                float v = values.get(i);
                ema = i == 0 ? v : (alpha * v + (1.0 - alpha) * ema);
                emaVals[i] = (float) ema;
                float x = padL + uw * ((float) i / (n - 1));
                float yRaw = padT + uh * (1f - (v - lo) / span);
                float yEma = padT + uh * (1f - ((float) ema - lo) / span);
                xs[i] = x;
                yRaws[i] = yRaw;
                yEmas[i] = yEma;

                if (n <= 45 || i % Math.max(1, n / 40) == 0 || i == n - 1) {
                    canvas.drawCircle(x, yRaw, dp(getContext(), 2.0f), rawDot);
                }
                if (i == 0) {
                    emaPath.moveTo(x, yEma);
                    fillPath.moveTo(x, padT + uh);
                    fillPath.lineTo(x, yEma);
                } else {
                    float midX = (prevX + x) / 2f;
                    emaPath.cubicTo(midX, prevY, midX, yEma, x, yEma);
                    fillPath.cubicTo(midX, prevY, midX, yEma, x, yEma);
                }
                prevX = x;
                prevY = yEma;
            }
            fillPath.lineTo(xs[n - 1], padT + uh);
            fillPath.close();

            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setStyle(Paint.Style.FILL);
            fill.setShader(new LinearGradient(0, padT, 0, padT + uh,
                    withAlpha(p.accent, 84), withAlpha(p.accent, 0), Shader.TileMode.CLAMP));
            canvas.drawPath(fillPath, fill);

            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setColor(p.accent);
            stroke.setStrokeWidth(dp(getContext(), 2.4f));
            stroke.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawPath(emaPath, stroke);

            Paint endGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
            endGlow.setColor(withAlpha(p.accent, 75));
            canvas.drawCircle(xs[n - 1], yEmas[n - 1], dp(getContext(), 6.0f), endGlow);
            Paint endDot = new Paint(Paint.ANTI_ALIAS_FLAG);
            endDot.setColor(p.textPrimary);
            canvas.drawCircle(xs[n - 1], yEmas[n - 1], dp(getContext(), 3.0f), endDot);

            // Interactive scrub crosshair & floating HUD pill
            if (scrubIndex >= 0 && scrubIndex < n) {
                float sx = xs[scrubIndex];
                float sy = yEmas[scrubIndex];
                float rawVal = values.get(scrubIndex);
                float emaVal = emaVals[scrubIndex];
                float vsStart = rawVal - values.get(0);

                Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
                cross.setColor(withAlpha(p.accent, 180));
                cross.setStrokeWidth(dp(getContext(), 1.3f));
                canvas.drawLine(sx, padT, sx, padT + uh, cross);

                Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                ring.setColor(withAlpha(p.accent, 90));
                canvas.drawCircle(sx, sy, dp(getContext(), 7.5f), ring);
                ring.setColor(p.textPrimary);
                canvas.drawCircle(sx, sy, dp(getContext(), 3.8f), ring);

                String datePart = "#" + (scrubIndex + 1);
                if (timestampsSec != null && scrubIndex < timestampsSec.size() && timestampsSec.get(scrubIndex) > 0L) {
                    try {
                        datePart = Instant.ofEpochSecond(timestampsSec.get(scrubIndex))
                                .atZone(ZoneId.systemDefault()).toLocalDate().format(SCRUB_DATE);
                    } catch (Throwable ignored) {
                    }
                }
                String uSp = unitSuffix.isEmpty() || "%".equals(unitSuffix) ? unitSuffix : (" " + unitSuffix);
                String hud = datePart + "  \u00B7  " + fmt(rawVal) + uSp
                        + "  \u00B7  EMA " + fmt(emaVal)
                        + "  (" + fmtSigned(vsStart) + ")";

                Paint hudTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
                hudTxt.setColor(p.textPrimary);
                hudTxt.setTextSize(dp(getContext(), 10.2f));
                hudTxt.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                hudTxt.setTextAlign(Paint.Align.CENTER);

                float tw = hudTxt.measureText(hud) + dp(getContext(), 18);
                float pillH = dp(getContext(), 20);
                float pillCx = Math.max(padL + tw / 2f, Math.min(w - padR - tw / 2f, sx));
                RectF pillR = new RectF(pillCx - tw / 2f, dp(getContext(), 2), pillCx + tw / 2f, dp(getContext(), 2) + pillH);
                Paint pillBg = new Paint(Paint.ANTI_ALIAS_FLAG);
                pillBg.setColor(p.surfaceElevated);
                canvas.drawRoundRect(pillR, pillH / 2f, pillH / 2f, pillBg);
                Paint pillBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
                pillBorder.setStyle(Paint.Style.STROKE);
                pillBorder.setStrokeWidth(dp(getContext(), 1f));
                pillBorder.setColor(p.accent);
                canvas.drawRoundRect(pillR, pillH / 2f, pillH / 2f, pillBorder);

                Paint.FontMetrics fm = hudTxt.getFontMetrics();
                float textBase = pillR.centerY() - (fm.ascent + fm.descent) / 2f;
                canvas.drawText(hud, pillCx, textBase, hudTxt);
            }

            // Footer legend
            Paint foot = new Paint(Paint.ANTI_ALIAS_FLAG);
            foot.setColor(p.textMuted);
            foot.setTextSize(dp(getContext(), 9.3f));
            foot.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(n + " pts \u00B7 Drag to scrub \u00B7 7d EMA", padL, h - dp(getContext(), 5), foot);

            float net = values.get(n - 1) - values.get(0);
            boolean positiveOutcome = lowerIsBetter ? (net <= 0.05f) : (net >= -0.05f);
            foot.setTextAlign(Paint.Align.RIGHT);
            foot.setColor(positiveOutcome ? p.emerald : p.amber);
            String uSp = unitSuffix.isEmpty() || "%".equals(unitSuffix) ? unitSuffix : (" " + unitSuffix);
            canvas.drawText("Net " + fmtSigned(net) + uSp, padL + uw, h - dp(getContext(), 5), foot);
        }
    }

    public static final class SegmentalHeatmapView extends View {
        private final MovingLifeThemeEngine.LabPalette p;
        private MovingLifeWidgetBridge.SegmentSnapshot seg;
        private MovingLifeWidgetBridge.InsightsSnapshot ins;
        private boolean imperial = false;

        public SegmentalHeatmapView(Context ctx, MovingLifeThemeEngine.LabPalette palette) {
            super(ctx);
            this.p = palette;
        }

        public void setData(MovingLifeWidgetBridge.SegmentSnapshot s, MovingLifeWidgetBridge.InsightsSnapshot i) {
            setData(s, i, MovingLifePrefs.isImperial(getContext()));
        }

        public void setData(MovingLifeWidgetBridge.SegmentSnapshot s, MovingLifeWidgetBridge.InsightsSnapshot i, boolean imperial) {
            this.seg = s;
            this.ins = i;
            this.imperial = imperial;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float cx = w / 2f;
            float unit = Math.min(h / 10.5f, w / 12f);
            float top = dp(getContext(), 10);

            boolean hasSeg = seg != null && seg.available;
            int trunkCol = hasSeg ? segmentColor(seg.trunkM, seg.trunkF, p) : p.accent;
            int lArmCol = hasSeg ? segmentColor(seg.lArmM, seg.lArmF, p) : p.accent;
            int rArmCol = hasSeg ? segmentColor(seg.rArmM, seg.rArmF, p) : p.accent;
            int lLegCol = hasSeg ? segmentColor(seg.lLegM, seg.lLegF, p) : p.emerald;
            int rLegCol = hasSeg ? segmentColor(seg.rLegM, seg.rLegF, p) : p.emerald;

            Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
            body.setStyle(Paint.Style.FILL);

            body.setColor(0xFF2B3448);
            float headR = unit * 0.72f;
            float headCy = top + headR;
            canvas.drawCircle(cx, headCy, headR, body);

            float trunkTop = headCy + headR + unit * 0.25f;
            float trunkW = unit * 2.15f;
            float trunkH = unit * 3.15f;
            body.setColor(trunkCol);
            canvas.drawRoundRect(new RectF(cx - trunkW / 2f, trunkTop, cx + trunkW / 2f, trunkTop + trunkH),
                    unit * 0.45f, unit * 0.45f, body);

            float armW = unit * 0.68f;
            float armH = unit * 2.95f;
            float armGap = unit * 0.24f;
            body.setColor(lArmCol);
            canvas.drawRoundRect(new RectF(cx - trunkW / 2f - armGap - armW, trunkTop + unit * 0.1f,
                    cx - trunkW / 2f - armGap, trunkTop + unit * 0.1f + armH), armW / 2f, armW / 2f, body);
            body.setColor(rArmCol);
            canvas.drawRoundRect(new RectF(cx + trunkW / 2f + armGap, trunkTop + unit * 0.1f,
                    cx + trunkW / 2f + armGap + armW, trunkTop + unit * 0.1f + armH), armW / 2f, armW / 2f, body);

            float legTop = trunkTop + trunkH + unit * 0.24f;
            float legW = unit * 0.85f;
            float legH = unit * 3.55f;
            float legGap = unit * 0.20f;
            body.setColor(lLegCol);
            canvas.drawRoundRect(new RectF(cx - legGap / 2f - legW, legTop, cx - legGap / 2f, legTop + legH),
                    legW / 2f, legW / 2f, body);
            body.setColor(rLegCol);
            canvas.drawRoundRect(new RectF(cx + legGap / 2f, legTop, cx + legGap / 2f + legW, legTop + legH),
                    legW / 2f, legW / 2f, body);

            Paint lbl = new Paint(Paint.ANTI_ALIAS_FLAG);
            lbl.setTextSize(dp(getContext(), 9.5f));
            lbl.setColor(p.textMuted);
            lbl.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));

            Paint val = new Paint(Paint.ANTI_ALIAS_FLAG);
            val.setTextSize(dp(getContext(), 12f));
            val.setColor(p.textPrimary);
            val.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));

            float pad = dp(getContext(), 6);
            if (hasSeg) {
                drawCallout(canvas, lbl, val, pad, trunkTop + unit * 0.9f, Paint.Align.LEFT,
                        "LEFT ARM", MovingLifePrefs.formatWeight(seg.lArmM, imperial));
                drawCallout(canvas, lbl, val, w - pad, trunkTop + unit * 0.9f, Paint.Align.RIGHT,
                        "RIGHT ARM", MovingLifePrefs.formatWeight(seg.rArmM, imperial));
                drawCallout(canvas, lbl, val, pad, legTop + unit * 1.4f, Paint.Align.LEFT,
                        "LEFT LEG", MovingLifePrefs.formatWeight(seg.lLegM, imperial));
                drawCallout(canvas, lbl, val, w - pad, legTop + unit * 1.4f, Paint.Align.RIGHT,
                        "RIGHT LEG", MovingLifePrefs.formatWeight(seg.rLegM, imperial));
                drawCallout(canvas, lbl, val, w - pad, trunkTop + unit * 2.5f, Paint.Align.RIGHT,
                        "TRUNK", MovingLifePrefs.formatWeight(seg.trunkM, imperial));
            } else {
                float ffm = ins != null ? ins.ffmKg : 0f;
                drawCallout(canvas, lbl, val, pad, trunkTop + unit * 1.2f, Paint.Align.LEFT,
                        "LEAN MASS", ffm > 1f ? MovingLifePrefs.formatWeight(ffm, imperial) : "--");
                drawCallout(canvas, lbl, val, w - pad, trunkTop + unit * 1.2f, Paint.Align.RIGHT,
                        "SMI", ins != null && ins.smi > 0f ? String.format(Locale.US, "%.2f", ins.smi) : "--");
                drawCallout(canvas, lbl, val, pad, legTop + unit * 1.4f, Paint.Align.LEFT,
                        "NORM FFMI", ins != null && ins.normFfmi > 0f ? String.format(Locale.US, "%.1f", ins.normFfmi) : "--");
                drawCallout(canvas, lbl, val, w - pad, legTop + unit * 1.4f, Paint.Align.RIGHT,
                        "8-ELE SCAN", "Handle scan");
            }
        }

        private void drawCallout(Canvas c, Paint lbl, Paint val, float x, float y, Paint.Align align, String title, String value) {
            lbl.setTextAlign(align);
            val.setTextAlign(align);
            c.drawText(title, x, y, lbl);
            c.drawText(value, x, y + dp(getContext(), 14), val);
        }

        private static int segmentColor(float muscleKg, float fatKg, MovingLifeThemeEngine.LabPalette p) {
            if (muscleKg <= 0.1f) return 0xFF2B3448;
            float ratio = fatKg > 0.05f ? (muscleKg / fatKg) : 4f;
            if (ratio >= 3.2f) return p.emerald;
            if (ratio >= 1.8f) return p.accent;
            return p.amber;
        }
    }

    public static final class AgesComparisonView extends View {
        private final MovingLifeThemeEngine.LabPalette p;
        private MovingLifeWidgetBridge.InsightsSnapshot snap;

        public AgesComparisonView(Context ctx, MovingLifeThemeEngine.LabPalette palette) {
            super(ctx);
            this.p = palette;
        }

        public void setData(MovingLifeWidgetBridge.InsightsSnapshot s) {
            this.snap = s;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (snap == null || snap.chronoAge <= 0) return;
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            String[] names = {"Overall", "Metabolic", "Muscle", "Bone", "Hydration", "Cardio"};
            int overall = snap.bodyAge > 0 ? snap.bodyAge : snap.metabolicAge;
            int[] ages = {overall, snap.metabolicAge, snap.muscleAge, snap.boneAge, snap.hydrationAge, snap.cardioAge};

            int minAge = Math.max(12, snap.chronoAge - 14);
            int maxAge = Math.min(90, snap.chronoAge + 14);
            for (int a : ages) {
                if (a > 0) {
                    minAge = Math.min(minAge, a - 2);
                    maxAge = Math.max(maxAge, a + 2);
                }
            }
            float span = Math.max(10f, maxAge - minAge);

            float labelW = dp(getContext(), 72);
            float valW = dp(getContext(), 40);
            float barAreaW = Math.max(40f, w - labelW - valW - dp(getContext(), 8));
            float rowH = (h - dp(getContext(), 18)) / (float) names.length;

            float realX = labelW + barAreaW * ((snap.chronoAge - minAge) / span);
            Paint refLine = new Paint(Paint.ANTI_ALIAS_FLAG);
            refLine.setStyle(Paint.Style.STROKE);
            refLine.setColor(0x55FFFFFF);
            refLine.setStrokeWidth(dp(getContext(), 1.2f));
            refLine.setPathEffect(new DashPathEffect(new float[]{dp(getContext(), 4), dp(getContext(), 3)}, 0));
            canvas.drawLine(realX, dp(getContext(), 4), realX, h - dp(getContext(), 16), refLine);

            Paint lblP = new Paint(Paint.ANTI_ALIAS_FLAG);
            lblP.setTextSize(dp(getContext(), 11));
            lblP.setColor(p.textSecondary);
            lblP.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

            Paint valP = new Paint(Paint.ANTI_ALIAS_FLAG);
            valP.setTextSize(dp(getContext(), 11.5f));
            valP.setTextAlign(Paint.Align.RIGHT);
            valP.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));

            Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG);
            trackP.setColor(0x16FFFFFF);
            Paint barP = new Paint(Paint.ANTI_ALIAS_FLAG);

            float barH = Math.min(dp(getContext(), 9), rowH * 0.42f);
            for (int i = 0; i < names.length; i++) {
                float cy = dp(getContext(), 4) + rowH * (i + 0.5f);
                Paint.FontMetrics fm = lblP.getFontMetrics();
                float base = cy - ((fm.ascent + fm.descent) / 2f);
                canvas.drawText(names[i], 0, base, lblP);

                float top = cy - barH / 2f;
                canvas.drawRoundRect(new RectF(labelW, top, labelW + barAreaW, top + barH), barH / 2f, barH / 2f, trackP);

                int a = ages[i] > 0 ? ages[i] : snap.chronoAge;
                float frac = Math.max(0.08f, Math.min(1f, (a - minAge) / span));
                int col = a <= snap.chronoAge ? p.emerald : (a <= snap.chronoAge + 3 ? p.amber : p.coral);
                barP.setColor(col);
                canvas.drawRoundRect(new RectF(labelW, top, labelW + barAreaW * frac, top + barH), barH / 2f, barH / 2f, barP);

                valP.setColor(col);
                canvas.drawText(a + "y", w, base, valP);
            }

            Paint refLbl = new Paint(Paint.ANTI_ALIAS_FLAG);
            refLbl.setColor(p.textMuted);
            refLbl.setTextSize(dp(getContext(), 9.5f));
            refLbl.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("Real age " + snap.chronoAge + "y", Math.max(labelW + dp(getContext(), 28),
                    Math.min(w - valW - dp(getContext(), 28), realX)), h - dp(getContext(), 3), refLbl);
        }
    }

    public static final class FourCompartmentBarView extends View {
        private final MovingLifeThemeEngine.LabPalette p;
        private float waterPct, proteinPct, fatPct, bonePct;

        public FourCompartmentBarView(Context ctx, MovingLifeThemeEngine.LabPalette palette) {
            super(ctx);
            this.p = palette;
        }

        public void setData(float water, float protein, float fat, float bone) {
            this.waterPct = Math.max(0f, water);
            this.proteinPct = Math.max(0f, protein);
            this.fatPct = Math.max(0f, fat);
            this.bonePct = Math.max(0f, bone);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float sum = waterPct + proteinPct + fatPct + bonePct;
            if (sum <= 1f) return;

            float barH = dp(getContext(), 12);
            float top = dp(getContext(), 4);
            float gap = dp(getContext(), 3);
            float usableW = Math.max(40f, w - 3f * gap);

            float[] pcts = {waterPct, proteinPct, fatPct, bonePct};
            int[] cols = {p.accent, p.violet, p.coral, 0xFFB8C2D4};
            String[] labels = {"Water", "Protein", "Fat", "Bone"};

            Paint segP = new Paint(Paint.ANTI_ALIAS_FLAG);
            float x = 0f;
            for (int i = 0; i < 4; i++) {
                float segW = Math.max(barH * 0.6f, usableW * (pcts[i] / sum));
                segP.setColor(cols[i]);
                canvas.drawRoundRect(new RectF(x, top, Math.min(w, x + segW), top + barH), barH / 2f, barH / 2f, segP);
                x += segW + gap;
            }

            Paint legP = new Paint(Paint.ANTI_ALIAS_FLAG);
            legP.setTextSize(dp(getContext(), 10.5f));
            legP.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            float colW = w / 4f;
            float legY = top + barH + dp(getContext(), 18);
            for (int i = 0; i < 4; i++) {
                float lx = colW * i;
                segP.setColor(cols[i]);
                canvas.drawCircle(lx + dp(getContext(), 4), legY - dp(getContext(), 3.5f), dp(getContext(), 3.5f), segP);
                legP.setColor(p.textSecondary);
                canvas.drawText(String.format(Locale.US, "%s %.0f%%", labels[i], pcts[i]),
                        lx + dp(getContext(), 11), legY, legP);
            }
        }
    }

    public static final class MacroSplitBarView extends View {
        private final MovingLifeThemeEngine.LabPalette p;
        private int proteinG, carbsG, fatG;

        public MacroSplitBarView(Context ctx, MovingLifeThemeEngine.LabPalette palette) {
            super(ctx);
            this.p = palette;
        }

        public void setData(int proteinG, int carbsG, int fatG) {
            this.proteinG = Math.max(0, proteinG);
            this.carbsG = Math.max(0, carbsG);
            this.fatG = Math.max(0, fatG);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float pKcal = proteinG * 4f;
            float cKcal = carbsG * 4f;
            float fKcal = fatG * 9f;
            float sum = pKcal + cKcal + fKcal;
            if (sum <= 1f) return;

            float barH = dp(getContext(), 11);
            float top = dp(getContext(), 4);
            float gap = dp(getContext(), 3);
            float usableW = Math.max(40f, w - 2f * gap);

            float[] shares = {pKcal / sum, cKcal / sum, fKcal / sum};
            int[] cols = {p.emerald, p.accent, p.amber};
            String[] labels = {
                    String.format(Locale.US, "Protein %dg (%.0f%%)", proteinG, shares[0] * 100f),
                    String.format(Locale.US, "Carbs %dg (%.0f%%)", carbsG, shares[1] * 100f),
                    String.format(Locale.US, "Fat %dg (%.0f%%)", fatG, shares[2] * 100f)
            };

            Paint segP = new Paint(Paint.ANTI_ALIAS_FLAG);
            float x = 0f;
            for (int i = 0; i < 3; i++) {
                float segW = Math.max(barH, usableW * shares[i]);
                segP.setColor(cols[i]);
                canvas.drawRoundRect(new RectF(x, top, Math.min(w, x + segW), top + barH), barH / 2f, barH / 2f, segP);
                x += segW + gap;
            }

            Paint legP = new Paint(Paint.ANTI_ALIAS_FLAG);
            legP.setTextSize(dp(getContext(), 10.2f));
            legP.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            float colW = w / 3f;
            float legY = top + barH + dp(getContext(), 17);
            for (int i = 0; i < 3; i++) {
                float lx = colW * i;
                segP.setColor(cols[i]);
                canvas.drawCircle(lx + dp(getContext(), 4), legY - dp(getContext(), 3.5f), dp(getContext(), 3.2f), segP);
                legP.setColor(p.textSecondary);
                canvas.drawText(labels[i], lx + dp(getContext(), 11), legY, legP);
            }
        }
    }
}
