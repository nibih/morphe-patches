package app.template.extension;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen 3-tab Dark / AMOLED Fitness Lab experience embedded inside MovingLife's HomeActivity,
 * with 1-tap access to native BLE weigh-in, device management, plans, reports, and Classic view.
 */
@SuppressWarnings("unused")
public class MovingLifeFitnessLab {

    private static final String TAG_RETURN_PILL = "ml_lab_return_pill";
    private static final int TAG_CONTROLLER_KEY = 0x5F4D4C02;
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    public static void attachToHome(final Activity activity) {
        if (activity == null) return;
        try {
            MovingLifeWidgetBridge.init(activity);
            final View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof FrameLayout)) return;
            final FrameLayout host = (FrameLayout) content;
            host.post(new Runnable() {
                @Override
                public void run() {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (host.findViewWithTag(MovingLifeThemeEngine.TAG_FITNESS_LAB) != null) return;
                    LabController ctrl = new LabController(activity, host);
                    host.setTag(TAG_CONTROLLER_KEY, ctrl);
                    ctrl.mount("true".equals(MovingLifeThemeEngine.readStartInLab()));
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static void refreshIfAttached(Activity activity) {
        if (activity == null) return;
        try {
            View content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            Object obj = content.getTag(TAG_CONTROLLER_KEY);
            if (obj instanceof LabController) {
                ((LabController) obj).refresh();
            }
        } catch (Throwable ignored) {
        }
    }

    private static final class LabController {
        private final Activity act;
        private final FrameLayout host;
        private final MovingLifeThemeEngine.LabPalette p;

        private LinearLayout labRoot;
        private TextView returnPill;
        private ScrollView bodyScroll;
        private LinearLayout bodyContainer;
        private TextView[] tabViews = new TextView[3];
        private int activeTab = 0;

        LabController(Activity act, FrameLayout host) {
            this.act = act;
            this.host = host;
            this.p = MovingLifeThemeEngine.palette();
        }

        void mount(boolean showLabInitially) {
            labRoot = new LinearLayout(act);
            labRoot.setTag(MovingLifeThemeEngine.TAG_FITNESS_LAB);
            labRoot.setOrientation(LinearLayout.VERTICAL);
            labRoot.setBackgroundColor(p.bg);
            labRoot.setClickable(true);
            labRoot.setFocusable(true);
            labRoot.setElevation(dp(8));

            // Top bar with safe status bar top padding
            int statusPad = getStatusBarHeight();
            LinearLayout topBar = new LinearLayout(act);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL);
            topBar.setPadding(dp(16), statusPad + dp(10), dp(14), dp(10));

            TextView brand = new TextView(act);
            brand.setText("FITNESS LAB");
            brand.setTextColor(p.textPrimary);
            brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            brand.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            brand.setLetterSpacing(0.08f);
            topBar.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            topBar.addView(makeActionPill("Weigh In", p.accent, 0xFF041214, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.weight.WeightMeasureActivity");
                }
            }));

            TextView devBtn = makeActionPill("Scale", p.surfaceElevated, p.textPrimary, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.device.DeviceListActivity");
                }
            });
            LinearLayout.LayoutParams devLp = (LinearLayout.LayoutParams) devBtn.getLayoutParams();
            devLp.leftMargin = dp(6);
            topBar.addView(devBtn, devLp);

            TextView classicBtn = makeActionPill("Classic", p.surfaceElevated, p.textSecondary, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setLabVisible(false);
                }
            });
            LinearLayout.LayoutParams clLp = (LinearLayout.LayoutParams) classicBtn.getLayoutParams();
            clLp.leftMargin = dp(6);
            topBar.addView(classicBtn, clLp);

            labRoot.addView(topBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // Scrollable tab content
            bodyScroll = new ScrollView(act);
            bodyScroll.setFillViewport(true);
            bodyContainer = new LinearLayout(act);
            bodyContainer.setOrientation(LinearLayout.VERTICAL);
            bodyContainer.setPadding(dp(16), dp(4), dp(16), dp(18));
            bodyScroll.addView(bodyContainer, new ScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            labRoot.addView(bodyScroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            // Bottom 3-tab navigation bar
            LinearLayout bottomBar = new LinearLayout(act);
            bottomBar.setOrientation(LinearLayout.HORIZONTAL);
            bottomBar.setBackgroundColor(p.surface);
            bottomBar.setPadding(dp(10), dp(10), dp(10), dp(14));
            String[] tabLabels = {"OVERVIEW", "BODY LAB", "COACH"};
            for (int i = 0; i < 3; i++) {
                final int idx = i;
                TextView tv = new TextView(act);
                tv.setText(tabLabels[i]);
                tv.setGravity(Gravity.CENTER);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                tv.setPadding(dp(8), dp(10), dp(8), dp(10));
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        activeTab = idx;
                        refresh();
                        bodyScroll.smoothScrollTo(0, 0);
                    }
                });
                tabViews[i] = tv;
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tLp.leftMargin = dp(4);
                tLp.rightMargin = dp(4);
                bottomBar.addView(tv, tLp);
            }
            labRoot.addView(bottomBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            host.addView(labRoot, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            // Floating return pill when user is browsing Classic MovingLife
            returnPill = new TextView(act);
            returnPill.setTag(TAG_RETURN_PILL);
            returnPill.setText("Fitness Lab");
            returnPill.setTextColor(0xFF041214);
            returnPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            returnPill.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            returnPill.setPadding(dp(14), dp(9), dp(14), dp(9));
            returnPill.setElevation(dp(8));
            returnPill.setBackground(MovingLifeThemeEngine.roundedCard(p.accent, 0, dp(20), 0));
            returnPill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setLabVisible(true);
                    refresh();
                }
            });
            FrameLayout.LayoutParams rLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.END);
            rLp.rightMargin = dp(16);
            rLp.bottomMargin = dp(76);
            host.addView(returnPill, rLp);

            setLabVisible(showLabInitially);
            refresh();
        }

        void setLabVisible(boolean show) {
            labRoot.setVisibility(show ? View.VISIBLE : View.GONE);
            returnPill.setVisibility(show ? View.GONE : View.VISIBLE);
        }

        void refresh() {
            MovingLifeWidgetBridge.bootstrapFromLocalDb(act);
            for (int i = 0; i < 3; i++) {
                boolean sel = (i == activeTab);
                tabViews[i].setTextColor(sel ? p.accent : p.textMuted);
                tabViews[i].setBackground(sel
                        ? MovingLifeThemeEngine.roundedCard(p.accentSoft, p.accent, dp(14), dp(1))
                        : null);
            }

            bodyContainer.removeAllViews();
            MovingLifeWidgetBridge.InsightsSnapshot ins = MovingLifeWidgetBridge.readInsightsSnapshot(act);
            MovingLifeWidgetBridge.SegmentSnapshot seg = MovingLifeWidgetBridge.readSegmentSnapshot(act);
            MovingLifeWidgetBridge.Snapshot wSnap = MovingLifeWidgetBridge.computeSnapshot(act);

            if (activeTab == 0) {
                renderOverviewTab(ins, wSnap);
            } else if (activeTab == 1) {
                renderBodyLabTab(ins, seg);
            } else {
                renderCoachTab(ins);
            }
        }

        private void renderOverviewTab(MovingLifeWidgetBridge.InsightsSnapshot s, MovingLifeWidgetBridge.Snapshot wSnap) {
            // Hero Dual-Ring Card
            LinearLayout heroCard = makeCard();
            heroCard.setGravity(Gravity.CENTER_HORIZONTAL);
            MovingLifeLabCanvas.HeroScoreRingView ring = new MovingLifeLabCanvas.HeroScoreRingView(act, p);
            ring.setData(s, wSnap.deltaText);
            heroCard.addView(ring, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(215)));

            if (s.weightKg > 5f) {
                String arch = classifyArchetype(s.fatPct, s.normFfmi, s.sex);
                TextView badge = new TextView(act);
                badge.setText(String.format(Locale.US, "%s  \u00B7  Top %d%% Peers  \u00B7  MFR %.2fx",
                        arch, s.bodyFatPercentile, s.muscleToFatRatio));
                badge.setTextColor(p.accent);
                badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                badge.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                badge.setPadding(dp(12), dp(6), dp(12), dp(6));
                badge.setBackground(MovingLifeThemeEngine.roundedCard(p.accentSoft, 0, dp(14), 0));
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bLp.topMargin = dp(4);
                heroCard.addView(badge, bLp);
            }
            bodyContainer.addView(heroCard);

            // 2x2 Key Metrics Grid
            boolean has = s.weightKg > 5f;
            int tdee = s.amr > 0 ? s.amr : Math.round(s.bmr * 1.375f);
            addMetricRow(
                    "BODY FAT", has ? String.format(Locale.US, "%.1f%%", s.fatPct) : "--",
                    has ? ("Leaner than " + (100 - s.bodyFatPercentile) + "%") : "Weigh in to sync", p.coral,
                    "LEAN MASS", has ? String.format(Locale.US, "%.1f kg", s.ffmKg) : "--",
                    has ? String.format(Locale.US, "Norm FFMI %.1f", s.normFfmi) : "FFM + FFMI", p.emerald
            );
            addMetricRow(
                    "DAILY BURN", has ? (tdee + " kcal") : "--",
                    has ? ("BMR " + s.bmr + " kcal") : "Katch-McArdle", p.accent,
                    "CARDIAC INDEX", has ? String.format(Locale.US, "%.2f", s.cardiacIndex) : "--",
                    has ? String.format(Locale.US, "L/m\u00B2 \u00B7 BSA %.2f", s.bsa) : "Mosteller BSA", p.violet
            );

            // 7-day EMA Area Trend Chart
            LinearLayout chartCard = makeCard();
            chartCard.addView(makeCardTitle("WEIGHT & 7-DAY EMA TREND"));
            MovingLifeLabCanvas.TrendAreaChartView chart = new MovingLifeLabCanvas.TrendAreaChartView(act, p);
            chart.setData(s.history, s.planWeightTarget);
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(165));
            chLp.topMargin = dp(6);
            chartCard.addView(chart, chLp);
            bodyContainer.addView(chartCard);

            // Quick shortcuts row
            LinearLayout qRow = new LinearLayout(act);
            qRow.setOrientation(LinearLayout.HORIZONTAL);
            qRow.addView(makeFullButton("History", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.weight.WeightDataListActivity");
                }
            }), makeHalfLp(true));
            qRow.addView(makeFullButton("Full Report", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.weight.report.WeightReportActivity");
                }
            }), makeHalfLp(false));
            bodyContainer.addView(qRow);
        }

        private void renderBodyLabTab(MovingLifeWidgetBridge.InsightsSnapshot s, MovingLifeWidgetBridge.SegmentSnapshot seg) {
            // 8-Electrode Segmental Heatmap Card
            LinearLayout segCard = makeCard();
            segCard.addView(makeCardTitle("8-ELECTRODE SEGMENTAL HEATMAP"));
            MovingLifeLabCanvas.SegmentalHeatmapView heat = new MovingLifeLabCanvas.SegmentalHeatmapView(act, p);
            heat.setData(seg, s);
            LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(210));
            hLp.topMargin = dp(6);
            segCard.addView(heat, hLp);

            TextView sym = new TextView(act);
            sym.setText((s.armSymPct > 0f && s.legSymPct > 0f)
                    ? String.format(Locale.US, "Symmetry  \u00B7  Arms %.1f%%  \u00B7  Legs %.1f%%  \u00B7  SMI %.2f kg/m\u00B2",
                    s.armSymPct, s.legSymPct, s.smi)
                    : String.format(Locale.US, "SMI %.2f kg/m\u00B2  \u00B7  Weigh in with 8-electrode handle for L/R symmetry", s.smi));
            sym.setTextColor(p.textSecondary);
            sym.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            sym.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(6);
            segCard.addView(sym, sLp);
            bodyContainer.addView(segCard);

            // 6 Body Ages Comparison Chart
            LinearLayout ageCard = makeCard();
            ageCard.addView(makeCardTitle("6 BODY AGES VS. CHRONOLOGICAL AGE"));
            if (s.chronoAge > 0) {
                MovingLifeLabCanvas.AgesComparisonView ageView = new MovingLifeLabCanvas.AgesComparisonView(act, p);
                ageView.setData(s);
                LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(168));
                aLp.topMargin = dp(6);
                ageCard.addView(ageView, aLp);
            } else {
                ageCard.addView(makeBodyText("Open History or weigh in once to populate all 6 Body Ages."));
            }
            bodyContainer.addView(ageCard);

            // 4-Compartment Conservation Stacked Bar
            LinearLayout compCard = makeCard();
            compCard.addView(makeCardTitle("4-COMPARTMENT BODY CONSERVATION"));
            MovingLifeLabCanvas.FourCompartmentBarView compBar = new MovingLifeLabCanvas.FourCompartmentBarView(act, p);
            compBar.setData(s.waterPct, s.proteinPct, s.fatPct, s.bonePct);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
            cLp.topMargin = dp(8);
            compCard.addView(compBar, cLp);
            bodyContainer.addView(compCard);

            // Water Retention + HR Zone Card
            LinearLayout bioCard = makeCard();
            bioCard.addView(makeCardTitle("HYDRATION, BLOAT & CARDIO ZONES"));
            String bloat = s.ecwTbwRatio <= 0.375f ? "Very lean / dry"
                    : (s.ecwTbwRatio <= 0.392f ? "Optimal balance" : "Holding extra water");
            bioCard.addView(makeBodyText(String.format(Locale.US,
                    "Water Retention (ECW/TBW): %.3f (%s)\nTanaka Zone 2 Fat-Burn HR: %d\u2013%d bpm\nDaily Hydration Target: %.1f L/day",
                    s.ecwTbwRatio, bloat, s.hrLow, s.hrHigh, s.waterTargetL)));
            bodyContainer.addView(bioCard);
        }

        private void renderCoachTab(MovingLifeWidgetBridge.InsightsSnapshot s) {
            boolean has = s.weightKg > 5f;
            int tdee = s.amr > 0 ? s.amr : Math.round(s.bmr * 1.375f);
            int proteinG = Math.max(60, Math.round(s.ffmKg * 2.0f));

            LinearLayout planCard = makeCard();
            planCard.addView(makeCardTitle("SMART PLAN COACH"));
            if (!has) {
                planCard.addView(makeBodyText("Weigh in or open History once to activate personalized calorie, protein, and EMA ETA coaching."));
            } else if (s.planWeightTarget > 10f && s.planEndSec > 0L) {
                long nowSec = System.currentTimeMillis() / 1000L;
                double daysLeft = Math.max(1.0, (s.planEndSec - nowSec) / 86400.0);
                double kgDelta = s.planWeightTarget - s.weightKg;
                double kgPerWeek = (kgDelta / daysLeft) * 7.0;
                String mode = Math.abs(kgDelta) < 0.8 ? "Body Recomposition" : (kgDelta < 0 ? "Fat Loss Cut" : "Lean Gain");
                String pace = Math.abs(kgPerWeek) <= 0.75 ? "Sustainable" : "Aggressive";
                int dailyDelta = (int) Math.round((kgDelta * 7700.0) / daysLeft);
                int targetKcal = Math.max(Math.max(1200, s.bmr), Math.min(4800, tdee + dailyDelta));

                TextView headline = new TextView(act);
                headline.setText(String.format(Locale.US, "%s \u00B7 Target %.1f kg (%+.2f kg/wk)", mode, s.planWeightTarget, kgPerWeek));
                headline.setTextColor(p.accent);
                headline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                headline.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                LinearLayout.LayoutParams hlLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hlLp.topMargin = dp(6);
                planCard.addView(headline, hlLp);

                planCard.addView(makeBodyText(String.format(Locale.US,
                        "Pace: %s (%.0f days left)\nDaily Target: %d kcal (TDEE %d)  \u00B7  Protein: %d g/day\n%s",
                        pace, daysLeft, targetKcal, tdee, proteinG,
                        computeEta(s.history, s.weightKg, s.planWeightTarget, s.planEndSec))));
            } else {
                int cutKcal = Math.max(Math.max(1200, s.bmr), tdee - 440);
                int bulkKcal = tdee + 275;
                TextView headline = new TextView(act);
                headline.setText(String.format(Locale.US, "Maintenance %d kcal  \u00B7  Protein %d g/day", tdee, proteinG));
                headline.setTextColor(p.accent);
                headline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                headline.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                LinearLayout.LayoutParams hlLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hlLp.topMargin = dp(6);
                planCard.addView(headline, hlLp);

                planCard.addView(makeBodyText(String.format(Locale.US,
                        "Steady Cut (-0.4 kg/wk): %d kcal/day\nLean Gain (+0.25 kg/wk): %d kcal/day\nTap 'Edit / Create Plan' below to set an active deadline.",
                        cutKcal, bulkKcal)));
            }
            bodyContainer.addView(planCard);

            // Fun Benchmarks & Comparisons Card
            if (has) {
                LinearLayout funCard = makeCard();
                funCard.addView(makeCardTitle("COMPARISONS & MILESTONES"));
                float ffmiCeil = s.sex == 1 ? 25.0f : 21.0f;
                int ceilPct = Math.max(10, Math.min(100, Math.round((s.normFfmi / ffmiCeil) * 100f)));
                float walkHrs = tdee / 280f;
                funCard.addView(makeBodyText(String.format(Locale.US,
                        "Natural Muscle Potential: %d%% of genetic FFMI ceiling (Top %d%%)\nMuscle-to-Fat Ratio: %.2fx (%s)\nDaily Burn Equivalent: %.1f hrs of brisk walking",
                        ceilPct, s.ffmiPercentile, s.muscleToFatRatio,
                        classifyArchetype(s.fatPct, s.normFfmi, s.sex), walkHrs)));
                bodyContainer.addView(funCard);
            }

            // Action Buttons
            LinearLayout r1 = new LinearLayout(act);
            r1.setOrientation(LinearLayout.HORIZONTAL);
            r1.addView(makeFullButton("Edit / Create Plan", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.user.plan.PlanActivity");
                }
            }), makeHalfLp(true));
            r1.addView(makeFullButton("App Settings", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.user.SettingActivity");
                }
            }), makeHalfLp(false));
            bodyContainer.addView(r1);
        }

        private void addMetricRow(
                String l1, String v1, String s1, int c1,
                String l2, String v2, String s2, int c2
        ) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(makeStatTile(l1, v1, s1, c1), makeHalfLp(true));
            row.addView(makeStatTile(l2, v2, s2, c2), makeHalfLp(false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            bodyContainer.addView(row, lp);
        }

        private LinearLayout makeStatTile(String label, String value, String sub, int accentCol) {
            LinearLayout tile = new LinearLayout(act);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(14), dp(12), dp(14), dp(12));
            tile.setBackground(MovingLifeThemeEngine.roundedCard(p.surface, p.border, dp(18), dp(1)));

            TextView tvL = new TextView(act);
            tvL.setText(label);
            tvL.setTextColor(p.textMuted);
            tvL.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            tvL.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tile.addView(tvL);

            TextView tvV = new TextView(act);
            tvV.setText(value);
            tvV.setTextColor(accentCol);
            tvV.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            tvV.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vLp.topMargin = dp(4);
            tile.addView(tvV, vLp);

            TextView tvS = new TextView(act);
            tvS.setText(sub);
            tvS.setTextColor(p.textSecondary);
            tvS.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tvS.setMaxLines(1);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(2);
            tile.addView(tvS, sLp);
            return tile;
        }

        private LinearLayout makeCard() {
            LinearLayout card = new LinearLayout(act);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(14), dp(14), dp(14));
            card.setBackground(MovingLifeThemeEngine.roundedCard(p.surface, p.border, dp(20), dp(1)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);
            return card;
        }

        private TextView makeCardTitle(String text) {
            TextView tv = new TextView(act);
            tv.setText(text);
            tv.setTextColor(p.textMuted);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tv.setLetterSpacing(0.06f);
            return tv;
        }

        private TextView makeBodyText(String text) {
            TextView tv = new TextView(act);
            tv.setText(text);
            tv.setTextColor(p.textSecondary);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tv.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(6);
            tv.setLayoutParams(lp);
            return tv;
        }

        private TextView makeActionPill(String label, int bgCol, int textCol, View.OnClickListener click) {
            TextView tv = new TextView(act);
            tv.setText(label);
            tv.setTextColor(textCol);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tv.setPadding(dp(11), dp(7), dp(11), dp(7));
            tv.setBackground(MovingLifeThemeEngine.roundedCard(bgCol, 0, dp(16), 0));
            tv.setOnClickListener(click);
            tv.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return tv;
        }

        private TextView makeFullButton(String label, View.OnClickListener click) {
            TextView tv = new TextView(act);
            tv.setText(label);
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(p.textPrimary);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tv.setPadding(dp(12), dp(12), dp(12), dp(12));
            tv.setBackground(MovingLifeThemeEngine.roundedCard(p.surfaceElevated, p.border, dp(16), dp(1)));
            tv.setOnClickListener(click);
            return tv;
        }

        private LinearLayout.LayoutParams makeHalfLp(boolean left) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (left) lp.rightMargin = dp(5);
            else lp.leftMargin = dp(5);
            return lp;
        }

        private void launchActivity(String className) {
            try {
                Intent i = new Intent();
                i.setClassName(act.getPackageName(), className);
                act.startActivity(i);
            } catch (Throwable ignored) {
            }
        }

        private int getStatusBarHeight() {
            int resId = act.getResources().getIdentifier("status_bar_height", "dimen", "android");
            return resId > 0 ? act.getResources().getDimensionPixelSize(resId) : dp(28);
        }

        private int dp(int v) {
            return Math.round(v * act.getResources().getDisplayMetrics().density);
        }
    }

    private static String classifyArchetype(float fatPct, float normFfmi, int sex) {
        float leanCut = sex == 1 ? 15.0f : 23.0f;
        float modCut = sex == 1 ? 21.0f : 29.0f;
        float highMuscle = sex == 1 ? 20.0f : 16.8f;
        if (fatPct <= leanCut && normFfmi >= highMuscle) return "Lean Athletic";
        if (fatPct <= leanCut) return "Endurance / Shredded";
        if (normFfmi >= highMuscle && fatPct <= modCut) return "Muscular Build";
        if (fatPct <= modCut) return "Balanced Fit";
        return "Recomp Zone";
    }

    private static String computeEta(List<Float> hist, float currentW, float targetW, long endSec) {
        if (hist == null || hist.size() < 3) {
            return "Deadline: " + Instant.ofEpochSecond(endSec).atZone(ZoneId.systemDefault()).toLocalDate().format(SHORT_DATE);
        }
        double alpha = 2.0 / 8.0;
        double emaStart = hist.get(0);
        double emaEnd = emaStart;
        for (int i = 1; i < hist.size(); i++) {
            emaEnd = alpha * hist.get(i) + (1.0 - alpha) * emaEnd;
        }
        double slope = (emaEnd - emaStart) / Math.max(1, hist.size() - 1);
        double rem = targetW - currentW;
        if (Math.abs(rem) < 0.2) return "At target weight!";
        if ((rem < 0 && slope < -0.02) || (rem > 0 && slope > 0.02)) {
            long days = Math.min(3650L, Math.max(1L, Math.round(rem / slope)));
            LocalDate eta = LocalDate.now().plusDays(days);
            LocalDate deadline = Instant.ofEpochSecond(endSec).atZone(ZoneId.systemDefault()).toLocalDate();
            long diff = deadline.toEpochDay() - eta.toEpochDay();
            String vs = diff >= 0 ? (diff + "d ahead") : ((-diff) + "d behind");
            return "EMA ETA: " + eta.format(SHORT_DATE) + " (" + vs + ")";
        }
        return "EMA Trend: Flat vs. goal \u2014 follow daily kcal above";
    }
}
