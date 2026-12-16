package app.template.extension;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen 4-tab MovingLife 2.0 Dark / AMOLED Fitness Lab experience embedded inside HomeActivity:
 * - OVERVIEW (Hero dual-ring, unclaimed weigh-in banner, 7-day composition change, 30d interactive trend)
 * - TRENDS (7D/30D/90D/ALL timeframes, 6 metrics, touch-scrubbable chart, weigh-in log + detail sheet, CSV/JSON export)
 * - BODY LAB (8-electrode heatmap, US Navy + WHtR Tape Fusion with in-app tape logger, 6 Body Ages, 4-compartment bar)
 * - COACH (Smart Goal & Macro Split Coach, in-app 2.0 Goal Editor, Milestones, Health Connect permissions launcher)
 * Plus Live MovingLife 2.0 Settings Modal & Multi-User Profile Switcher.
 */
@SuppressWarnings("unused")
public class MovingLifeFitnessLab {

    private static final String TAG_RETURN_PILL = "ml_lab_return_pill";
    private static final int TAG_CONTROLLER_KEY = 0x5F4D4C02;
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);
    private static final DateTimeFormatter ROW_DATE = DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.US);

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
        private MovingLifeThemeEngine.LabPalette p;

        private LinearLayout labRoot;
        private LinearLayout topBar;
        private LinearLayout bottomBar;
        private TextView brandView;
        private TextView profilePill;
        private TextView weighBtn;
        private TextView scaleBtn;
        private TextView settingsBtn;
        private TextView classicBtn;
        private TextView returnPill;
        private ScrollView bodyScroll;
        private LinearLayout bodyContainer;
        private final TextView[] tabViews = new TextView[4];

        private int activeTab = 0;
        private int trendDays = 30;      // 7, 30, 90, 0 (ALL)
        private int trendMetric = 0;     // 0=Weight, 1=Fat%, 2=Lean, 3=BMI, 4=BMR, 5=Water%

        LabController(Activity act, FrameLayout host) {
            this.act = act;
            this.host = host;
            this.p = MovingLifeThemeEngine.palette(act);
        }

        void mount(boolean showLabInitially) {
            labRoot = new LinearLayout(act);
            labRoot.setTag(MovingLifeThemeEngine.TAG_FITNESS_LAB);
            labRoot.setOrientation(LinearLayout.VERTICAL);
            labRoot.setBackgroundColor(p.bg);
            labRoot.setClickable(true);
            labRoot.setFocusable(true);
            labRoot.setElevation(dp(8));

            int statusPad = getStatusBarHeight();
            topBar = new LinearLayout(act);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL);
            topBar.setPadding(dp(14), statusPad + dp(8), dp(12), dp(8));

            LinearLayout titleCol = new LinearLayout(act);
            titleCol.setOrientation(LinearLayout.VERTICAL);

            brandView = new TextView(act);
            brandView.setText("MOVINGLIFE 2.0");
            brandView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            brandView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            brandView.setLetterSpacing(0.06f);
            titleCol.addView(brandView);

            profilePill = new TextView(act);
            profilePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            profilePill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            profilePill.setPadding(0, dp(2), dp(8), 0);
            profilePill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showProfileSwitcherDialog();
                }
            });
            titleCol.addView(profilePill);
            topBar.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            weighBtn = makeActionPill("Weigh", p.accent, 0xFF041214, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.weight.WeightMeasureActivity");
                }
            });
            topBar.addView(weighBtn);

            scaleBtn = makeActionPill("Scale", p.surfaceElevated, p.textPrimary, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.device.DeviceListActivity");
                }
            });
            addMarginLeft(scaleBtn, dp(5));
            topBar.addView(scaleBtn);

            settingsBtn = makeActionPill("\u2699", p.surfaceElevated, p.textPrimary, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showLabSettingsDialog();
                }
            });
            addMarginLeft(settingsBtn, dp(5));
            topBar.addView(settingsBtn);

            classicBtn = makeActionPill("Classic", p.surfaceElevated, p.textSecondary, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setLabVisible(false);
                }
            });
            addMarginLeft(classicBtn, dp(5));
            topBar.addView(classicBtn);

            labRoot.addView(topBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            bodyScroll = new ScrollView(act);
            bodyScroll.setFillViewport(true);
            bodyContainer = new LinearLayout(act);
            bodyContainer.setOrientation(LinearLayout.VERTICAL);
            bodyContainer.setPadding(dp(14), dp(4), dp(14), dp(18));
            bodyScroll.addView(bodyContainer, new ScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            labRoot.addView(bodyScroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            bottomBar = new LinearLayout(act);
            bottomBar.setOrientation(LinearLayout.HORIZONTAL);
            bottomBar.setPadding(dp(8), dp(8), dp(8), dp(12));
            String[] tabLabels = {"OVERVIEW", "TRENDS", "BODY LAB", "COACH"};
            for (int i = 0; i < 4; i++) {
                final int idx = i;
                TextView tv = new TextView(act);
                tv.setText(tabLabels[i]);
                tv.setGravity(Gravity.CENTER);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                tv.setPadding(dp(4), dp(10), dp(4), dp(10));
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
                tLp.leftMargin = dp(3);
                tLp.rightMargin = dp(3);
                bottomBar.addView(tv, tLp);
            }
            labRoot.addView(bottomBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            host.addView(labRoot, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            returnPill = new TextView(act);
            returnPill.setTag(TAG_RETURN_PILL);
            returnPill.setText("MovingLife 2.0");
            returnPill.setTextColor(0xFF041214);
            returnPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            returnPill.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            returnPill.setPadding(dp(14), dp(9), dp(14), dp(9));
            returnPill.setElevation(dp(8));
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
            rethemeAndRefresh();
        }

        void setLabVisible(boolean show) {
            labRoot.setVisibility(show ? View.VISIBLE : View.GONE);
            returnPill.setVisibility(show ? View.GONE : View.VISIBLE);
        }

        void rethemeAndRefresh() {
            this.p = MovingLifeThemeEngine.palette(act);
            labRoot.setBackgroundColor(p.bg);
            bottomBar.setBackgroundColor(p.surface);
            brandView.setTextColor(p.textPrimary);
            profilePill.setTextColor(p.accent);
            weighBtn.setBackground(MovingLifeThemeEngine.roundedCard(p.accent, 0, dp(16), 0));
            scaleBtn.setBackground(MovingLifeThemeEngine.roundedCard(p.surfaceElevated, 0, dp(16), 0));
            scaleBtn.setTextColor(p.textPrimary);
            settingsBtn.setBackground(MovingLifeThemeEngine.roundedCard(p.surfaceElevated, 0, dp(16), 0));
            settingsBtn.setTextColor(p.textPrimary);
            classicBtn.setBackground(MovingLifeThemeEngine.roundedCard(p.surfaceElevated, 0, dp(16), 0));
            classicBtn.setTextColor(p.textSecondary);
            returnPill.setBackground(MovingLifeThemeEngine.roundedCard(p.accent, 0, dp(20), 0));
            Window w = act.getWindow();
            if (w != null) {
                try {
                    w.setStatusBarColor(p.bg);
                    w.setNavigationBarColor(p.bg);
                } catch (Throwable ignored) {
                }
            }
            refresh();
        }

        void refresh() {
            MovingLifeWidgetBridge.bootstrapFromLocalDb(act);
            this.p = MovingLifeThemeEngine.palette(act);

            MovingLifeWidgetBridge.UserProfile prof = MovingLifeWidgetBridge.getActiveProfile();
            List<MovingLifeWidgetBridge.UserProfile> allProfs = MovingLifeWidgetBridge.getProfiles();
            if (prof != null) {
                String suffix = allProfs.size() > 1 ? " \u25BE" : "";
                profilePill.setText(prof.name + suffix);
                profilePill.setVisibility(View.VISIBLE);
            } else {
                profilePill.setVisibility(View.GONE);
            }

            for (int i = 0; i < 4; i++) {
                boolean sel = (i == activeTab);
                tabViews[i].setTextColor(sel ? p.accent : p.textMuted);
                tabViews[i].setBackground(sel
                        ? MovingLifeThemeEngine.roundedCard(p.accentSoft, p.accent, dp(12), dp(1))
                        : null);
            }

            bodyContainer.removeAllViews();
            MovingLifeWidgetBridge.InsightsSnapshot ins = MovingLifeWidgetBridge.readInsightsSnapshot(act);
            MovingLifeWidgetBridge.SegmentSnapshot seg = MovingLifeWidgetBridge.readSegmentSnapshot(act);
            MovingLifeWidgetBridge.Snapshot wSnap = MovingLifeWidgetBridge.computeSnapshot(act);
            boolean imp = MovingLifePrefs.isImperial(act);

            if (activeTab == 0) {
                renderOverviewTab(ins, wSnap, imp);
            } else if (activeTab == 1) {
                renderTrendsTab(ins, imp);
            } else if (activeTab == 2) {
                renderBodyLabTab(ins, seg, imp);
            } else {
                renderCoachTab(ins, imp);
            }
        }

        // ==================== TAB 0: OVERVIEW ====================

        private void renderOverviewTab(MovingLifeWidgetBridge.InsightsSnapshot s,
                                       MovingLifeWidgetBridge.Snapshot wSnap, boolean imp) {
            int unclaimed = MovingLifeWidgetBridge.getUnclaimedCount();
            if (unclaimed > 0) {
                LinearLayout banner = makeCard();
                banner.setBackground(MovingLifeThemeEngine.roundedCard(0x28FFB547, p.amber, dp(16), dp(1)));
                TextView bt = new TextView(act);
                bt.setText(String.format(Locale.US, "\u26A0  %d unclaimed weigh-in%s waiting \u2014 Tap to assign",
                        unclaimed, unclaimed == 1 ? "" : "s"));
                bt.setTextColor(p.amber);
                bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                bt.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                banner.addView(bt);
                banner.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        launchActivity("com.moving.movinglife.ui.weight.WeightUnclaimActivity");
                    }
                });
                bodyContainer.addView(banner);
            }

            // Hero Dual-Ring Card
            LinearLayout heroCard = makeCard();
            heroCard.setGravity(Gravity.CENTER_HORIZONTAL);
            MovingLifeLabCanvas.HeroScoreRingView ring = new MovingLifeLabCanvas.HeroScoreRingView(act, p);
            ring.setData(s, wSnap.deltaText, imp);
            heroCard.addView(ring, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(210)));

            if (s.weightKg > 5f) {
                String arch = classifyArchetype(s.fatPct, s.normFfmi, s.sex);
                int hr = MovingLifeWidgetBridge.getLatestHeartRate();
                String hrStr = hr > 30 ? String.format(Locale.US, "  \u00B7  %d bpm", hr) : "";
                TextView badge = new TextView(act);
                badge.setText(String.format(Locale.US, "%s  \u00B7  Top %d%% Peers  \u00B7  MFR %.2fx%s",
                        arch, s.bodyFatPercentile, s.muscleToFatRatio, hrStr));
                badge.setTextColor(p.accent);
                badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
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
                    "LEAN MASS", has ? MovingLifePrefs.formatWeight(s.ffmKg, imp) : "--",
                    has ? String.format(Locale.US, "Norm FFMI %.1f", s.normFfmi) : "FFM + FFMI", p.emerald
            );
            addMetricRow(
                    "DAILY BURN", has ? (tdee + " kcal") : "--",
                    has ? ("BMR " + s.bmr + " kcal") : "Clinical BMR", p.accent,
                    "CARDIAC INDEX", has ? String.format(Locale.US, "%.2f", s.cardiacIndex) : "--",
                    has ? String.format(Locale.US, "L/m\u00B2 \u00B7 BSA %.2f", s.bsa) : "Mosteller BSA", p.violet
            );

            // 7-Day Composition Change Card
            List<MovingLifeWidgetBridge.WeighInEntry> rich = MovingLifeWidgetBridge.getRichHistory();
            if (rich.size() >= 2) {
                renderSevenDayDeltaCard(rich, imp);
            }

            // Interactive 30-day Weight & EMA Trend Chart
            LinearLayout chartCard = makeCard();
            chartCard.addView(makeCardTitle("30-DAY WEIGHT & 7-DAY EMA TREND"));
            List<MovingLifeWidgetBridge.WeighInEntry> slice30 = filterByDays(rich, 30);
            MovingLifeLabCanvas.TrendAreaChartView chart = new MovingLifeLabCanvas.TrendAreaChartView(act, p);
            if (slice30.size() >= 2) {
                List<Long> tsList = new ArrayList<>();
                List<Float> valList = new ArrayList<>();
                for (MovingLifeWidgetBridge.WeighInEntry e : slice30) {
                    tsList.add(e.tsSec);
                    valList.add(MovingLifePrefs.displayWeight(e.weightKg, imp));
                }
                float goalDisp = s.planWeightTarget > 10f ? MovingLifePrefs.displayWeight(s.planWeightTarget, imp) : 0f;
                chart.setRichData(tsList, valList, MovingLifePrefs.weightUnit(imp), goalDisp, true);
            } else {
                chart.setData(s.history, s.planWeightTarget);
            }
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(175));
            chLp.topMargin = dp(6);
            chartCard.addView(chart, chLp);
            bodyContainer.addView(chartCard);

            // Quick shortcuts row
            LinearLayout qRow = new LinearLayout(act);
            qRow.setOrientation(LinearLayout.HORIZONTAL);
            qRow.addView(makeFullButton("Trends & Export", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeTab = 1;
                    refresh();
                    bodyScroll.smoothScrollTo(0, 0);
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

        private void renderSevenDayDeltaCard(List<MovingLifeWidgetBridge.WeighInEntry> rich, boolean imp) {
            MovingLifeWidgetBridge.WeighInEntry latest = rich.get(rich.size() - 1);
            long cutoff = latest.tsSec - (7L * 86400L);
            MovingLifeWidgetBridge.WeighInEntry base = rich.get(Math.max(0, rich.size() - 2));
            for (int i = 0; i < rich.size() - 1; i++) {
                if (rich.get(i).tsSec >= cutoff) {
                    base = rich.get(i);
                    break;
                }
            }
            float dW = latest.weightKg - base.weightKg;
            float latestFatKg = latest.fatPct > 1f ? (latest.weightKg * latest.fatPct / 100f) : 0f;
            float baseFatKg = base.fatPct > 1f ? (base.weightKg * base.fatPct / 100f) : 0f;
            float dFat = (latestFatKg > 0f && baseFatKg > 0f) ? (latestFatKg - baseFatKg) : 0f;
            float dLean = (latest.leanKg > 5f && base.leanKg > 5f) ? (latest.leanKg - base.leanKg) : 0f;

            String verdict;
            if (dFat < -0.15f && dLean >= -0.1f) verdict = "Quality fat loss (muscle preserved)";
            else if (dLean > 0.15f && dFat <= 0.15f) verdict = "Clean lean tissue gain";
            else if (Math.abs(dW) < 0.25f) verdict = "Weight holding steady";
            else verdict = "Track 7d EMA to filter water shifts";

            LinearLayout card = makeCard();
            card.addView(makeCardTitle("7-DAY COMPOSITION CHANGE"));
            LinearLayout cols = new LinearLayout(act);
            cols.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.topMargin = dp(8);
            cols.addView(makeMiniDelta("WEIGHT", MovingLifePrefs.formatWeightDelta(dW, imp),
                    dW <= 0f ? p.emerald : p.amber));
            cols.addView(makeMiniDelta("FAT MASS", MovingLifePrefs.formatWeightDelta(dFat, imp),
                    dFat <= 0f ? p.emerald : p.coral));
            cols.addView(makeMiniDelta("LEAN MASS", MovingLifePrefs.formatWeightDelta(dLean, imp),
                    dLean >= 0f ? p.emerald : p.amber));
            card.addView(cols, cLp);

            TextView vTv = makeBodyText(verdict);
            vTv.setTextColor(p.textMuted);
            vTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            card.addView(vTv);
            bodyContainer.addView(card);
        }

        private LinearLayout makeMiniDelta(String label, String val, int col) {
            LinearLayout box = new LinearLayout(act);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView l = new TextView(act);
            l.setText(label);
            l.setTextColor(p.textMuted);
            l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            l.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            box.addView(l);
            TextView v = new TextView(act);
            v.setText(val);
            v.setTextColor(col);
            v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            v.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            box.addView(v);
            return box;
        }

        // ==================== TAB 1: TRENDS ====================

        private void renderTrendsTab(MovingLifeWidgetBridge.InsightsSnapshot s, final boolean imp) {
            // Timeframe selector pills
            final int[] daysChoices = {7, 30, 90, 0};
            final String[] daysLabels = {"7D", "30D", "90D", "ALL"};
            LinearLayout tfRow = new LinearLayout(act);
            tfRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams tfLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tfLp.bottomMargin = dp(8);
            for (int i = 0; i < daysChoices.length; i++) {
                final int d = daysChoices[i];
                boolean sel = (trendDays == d);
                TextView pill = makeChoicePill(daysLabels[i], sel, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        trendDays = d;
                        refresh();
                    }
                });
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i > 0) plp.leftMargin = dp(5);
                tfRow.addView(pill, plp);
            }
            bodyContainer.addView(tfRow, tfLp);

            // Metric selector pills (horizontally scrollable)
            final String[] mLabels = {"Weight", "Fat %", "Lean", "BMI", "BMR", "Water %"};
            HorizontalScrollView mScroll = new HorizontalScrollView(act);
            mScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout mRow = new LinearLayout(act);
            mRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < mLabels.length; i++) {
                final int idx = i;
                TextView pill = makeChoicePill(mLabels[i], trendMetric == idx, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        trendMetric = idx;
                        refresh();
                    }
                });
                pill.setPadding(dp(14), dp(8), dp(14), dp(8));
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) mlp.leftMargin = dp(6);
                mRow.addView(pill, mlp);
            }
            mScroll.addView(mRow);
            LinearLayout.LayoutParams msLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            msLp.bottomMargin = dp(10);
            bodyContainer.addView(mScroll, msLp);

            List<MovingLifeWidgetBridge.WeighInEntry> filtered = filterByDays(MovingLifeWidgetBridge.getRichHistory(), trendDays);
            List<Long> tsList = new ArrayList<>();
            List<Float> vals = new ArrayList<>();
            String unit = metricUnit(trendMetric, imp);
            boolean lowerBetter = (trendMetric == 0 || trendMetric == 1 || trendMetric == 3);
            float goalVal = 0f;
            if (trendMetric == 0 && s.planWeightTarget > 10f) {
                goalVal = MovingLifePrefs.displayWeight(s.planWeightTarget, imp);
            } else if (trendMetric == 1 && s.planFatTarget > 3f) {
                goalVal = s.planFatTarget;
            }

            for (MovingLifeWidgetBridge.WeighInEntry e : filtered) {
                float v = extractMetric(e, trendMetric, imp);
                if (v > 0f) {
                    tsList.add(e.tsSec);
                    vals.add(v);
                }
            }

            // Main Interactive Chart Card
            LinearLayout chartCard = makeCard();
            chartCard.addView(makeCardTitle(mLabels[trendMetric].toUpperCase(Locale.US) + "  \u00B7  INTERACTIVE EMA CHART"));
            MovingLifeLabCanvas.TrendAreaChartView chart = new MovingLifeLabCanvas.TrendAreaChartView(act, p);
            chart.setRichData(tsList, vals, unit, goalVal, lowerBetter);
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(205));
            chLp.topMargin = dp(6);
            chartCard.addView(chart, chLp);
            bodyContainer.addView(chartCard);

            // Period Analytics Summary Card
            if (vals.size() >= 2) {
                float first = vals.get(0);
                float last = vals.get(vals.size() - 1);
                float minV = first, maxV = first;
                double ema = first;
                double alpha = 2.0 / 8.0;
                for (int i = 0; i < vals.size(); i++) {
                    float v = vals.get(i);
                    if (v < minV) minV = v;
                    if (v > maxV) maxV = v;
                    if (i > 0) ema = alpha * v + (1.0 - alpha) * ema;
                }
                float net = last - first;
                double spanDays = Math.max(1.0, (tsList.get(tsList.size() - 1) - tsList.get(0)) / 86400.0);
                double perWeek = (net / spanDays) * 7.0;
                String uSp = unit.isEmpty() || "%".equals(unit) ? unit : (" " + unit);

                LinearLayout sumCard = makeCard();
                sumCard.addView(makeCardTitle("PERIOD ANALYTICS (" + vals.size() + " ENTRIES)"));
                String fmt = "kcal".equals(unit) ? "%.0f" : "%.1f";
                String fmtS = "kcal".equals(unit) ? "%+.0f" : "%+.1f";
                sumCard.addView(makeBodyText(String.format(Locale.US,
                        "Start \u2192 Now: " + fmt + "%s \u2192 " + fmt + "%s  (Net " + fmtS + "%s)\n"
                                + "Weekly Pace: " + fmtS + "%s/wk   \u00B7   7d EMA: " + fmt + "%s\n"
                                + "Range: Min " + fmt + "%s  \u00B7  Max " + fmt + "%s",
                        first, uSp, last, uSp, net, uSp, perWeek, uSp, ema, uSp, minV, uSp, maxV, uSp)));
                bodyContainer.addView(sumCard);
            }

            // Export CSV / JSON Row
            LinearLayout expRow = new LinearLayout(act);
            expRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams erLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            erLp.bottomMargin = dp(10);
            expRow.addView(makeFullButton("Export CSV", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MovingLifeExporter.shareExport(act, false);
                }
            }), makeHalfLp(true));
            expRow.addView(makeFullButton("Export JSON", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MovingLifeExporter.shareExport(act, true);
                }
            }), makeHalfLp(false));
            bodyContainer.addView(expRow, erLp);

            // Modern Weigh-In Log (latest 25 entries, newest first)
            LinearLayout logCard = makeCard();
            logCard.addView(makeCardTitle("RECENT WEIGH-IN LOG (TAP FOR DETAILS)"));
            if (filtered.isEmpty()) {
                logCard.addView(makeBodyText("No weigh-ins in this period yet."));
            } else {
                int start = Math.max(0, filtered.size() - 25);
                for (int i = filtered.size() - 1; i >= start; i--) {
                    final MovingLifeWidgetBridge.WeighInEntry e = filtered.get(i);
                    final MovingLifeWidgetBridge.WeighInEntry prev = i > 0 ? filtered.get(i - 1) : null;
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(4), dp(9), dp(4), dp(9));
                    if (i < filtered.size() - 1) {
                        View div = new View(act);
                        div.setBackgroundColor(0x18FFFFFF);
                        logCard.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
                    }

                    TextView dateTv = new TextView(act);
                    String ds = e.tsSec > 0L
                            ? Instant.ofEpochSecond(e.tsSec).atZone(ZoneId.systemDefault()).format(ROW_DATE)
                            : "Weigh-in";
                    dateTv.setText(ds);
                    dateTv.setTextColor(p.textSecondary);
                    dateTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                    row.addView(dateTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));

                    TextView wTv = new TextView(act);
                    wTv.setText(MovingLifePrefs.formatWeight(e.weightKg, imp));
                    wTv.setTextColor(p.textPrimary);
                    wTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    wTv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                    wTv.setGravity(Gravity.END);
                    row.addView(wTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f));

                    TextView fTv = new TextView(act);
                    String fStr = e.fatPct > 0f ? String.format(Locale.US, "%.1f%%", e.fatPct) : "--";
                    fTv.setText(fStr);
                    fTv.setTextColor(p.coral);
                    fTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    fTv.setGravity(Gravity.END);
                    row.addView(fTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.65f));

                    TextView lTv = new TextView(act);
                    lTv.setText(e.leanKg > 5f ? MovingLifePrefs.formatWeight(e.leanKg, imp) : "--");
                    lTv.setTextColor(p.emerald);
                    lTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                    lTv.setGravity(Gravity.END);
                    row.addView(lTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));

                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showWeighInDetailDialog(e, prev, imp);
                        }
                    });
                    logCard.addView(row);
                }
            }
            bodyContainer.addView(logCard);
        }

        // ==================== TAB 2: BODY LAB ====================

        private void renderBodyLabTab(MovingLifeWidgetBridge.InsightsSnapshot s,
                                      MovingLifeWidgetBridge.SegmentSnapshot seg, boolean imp) {
            // 8-Electrode Segmental Heatmap Card
            LinearLayout segCard = makeCard();
            segCard.addView(makeCardTitle("8-ELECTRODE SEGMENTAL HEATMAP"));
            MovingLifeLabCanvas.SegmentalHeatmapView heat = new MovingLifeLabCanvas.SegmentalHeatmapView(act, p);
            heat.setData(seg, s, imp);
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

            // Tape & US Navy Body-Fat Fusion Card
            renderTapeFusionCard(s, imp);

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
                ageCard.addView(makeBodyText("Weigh in once to populate all 6 Body Ages."));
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
            int hr = MovingLifeWidgetBridge.getLatestHeartRate();
            String hrLine = hr > 30 ? String.format(Locale.US, "\nScale Heart Rate: %d bpm", hr) : "";
            bioCard.addView(makeBodyText(String.format(Locale.US,
                    "Water Retention (ECW/TBW): %.3f (%s)\nTanaka Zone 2 Fat-Burn HR: %d\u2013%d bpm\nDaily Hydration Target: %.1f L/day%s",
                    s.ecwTbwRatio, bloat, s.hrLow, s.hrHigh, s.waterTargetL, hrLine)));
            bodyContainer.addView(bioCard);
        }

        private void renderTapeFusionCard(MovingLifeWidgetBridge.InsightsSnapshot s, final boolean imp) {
            LinearLayout tapeCard = makeCard();
            tapeCard.addView(makeCardTitle("TAPE & US NAVY BODY-FAT FUSION"));
            MovingLifeWidgetBridge.TapeSnapshot tape = MovingLifeWidgetBridge.getTapeSnapshot(act);
            float heightCm = MovingLifeWidgetBridge.getLatestHeightCm();
            if (tape != null && tape.hasAny) {
                float navyBf = MovingLifeAccuracyBridge.computeUsNavyBodyFat(s.sex, heightCm, tape.neck, tape.waist, tape.hip);
                float whtr = MovingLifeAccuracyBridge.computeWhtr(tape.waist, heightCm);
                String whtrCat = MovingLifeAccuracyBridge.whtrCategory(whtr);
                StringBuilder sb = new StringBuilder();
                if (navyBf > 0f) {
                    float avgBf = s.fatPct > 1f ? ((navyBf + s.fatPct) / 2f) : navyBf;
                    float diff = s.fatPct > 1f ? (s.fatPct - navyBf) : 0f;
                    sb.append(String.format(Locale.US,
                            "US Navy BF%%: %.1f%%  \u00B7  BIA Scale: %.1f%%  (%+.1f%%)\nFused Estimate: %.1f%% BF",
                            navyBf, s.fatPct, diff, avgBf));
                } else {
                    sb.append(s.sex == 1
                            ? "Add Neck + Waist cm to unlock US Navy BF% cross-check."
                            : "Add Neck + Waist + Hip cm to unlock US Navy BF% cross-check.");
                }
                if (whtr > 0f) {
                    sb.append(String.format(Locale.US, "\nWaist-to-Height (WHtR): %.2f (%s)", whtr, whtrCat));
                }
                if (tape.waist > 20f && tape.hip > 30f) {
                    sb.append(String.format(Locale.US, "  \u00B7  WHR %.2f", tape.waist / tape.hip));
                }
                sb.append(String.format(Locale.US,
                        "\nNeck %.1f  \u00B7  Waist %.1f  \u00B7  Hip %.1f  \u00B7  Chest %.1f cm",
                        tape.neck, tape.waist, tape.hip, tape.chest));
                tapeCard.addView(makeBodyText(sb.toString()));
            } else {
                tapeCard.addView(makeBodyText(
                        "Cross-check your BIA scale against the US Navy circumference method and Waist-to-Height Ratio (WHtR)."));
            }

            TextView logBtn = makeFullButton("Log Tape Measurements", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTapeLoggerDialog();
                }
            });
            LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            btnLp.topMargin = dp(10);
            tapeCard.addView(logBtn, btnLp);
            bodyContainer.addView(tapeCard);
        }

        // ==================== TAB 3: COACH ====================

        private void renderCoachTab(final MovingLifeWidgetBridge.InsightsSnapshot s, final boolean imp) {
            boolean has = s.weightKg > 5f;
            int tdee = s.amr > 0 ? s.amr : Math.round(s.bmr * 1.375f);

            LinearLayout planCard = makeCard();
            planCard.addView(makeCardTitle("SMART GOAL & MACRO COACH"));

            int targetKcal = Math.max(1200, tdee);
            String macroMode = "maint";
            if (!has) {
                planCard.addView(makeBodyText("Weigh in once to activate personalized calorie, macro, and EMA ETA coaching."));
            } else if (s.planWeightTarget > 10f && s.planEndSec > 0L) {
                long nowSec = System.currentTimeMillis() / 1000L;
                double daysLeft = Math.max(1.0, (s.planEndSec - nowSec) / 86400.0);
                double kgDelta = s.planWeightTarget - s.weightKg;
                double kgPerWeek = (kgDelta / daysLeft) * 7.0;
                String mode;
                if (Math.abs(kgDelta) < 0.8) {
                    mode = "Body Recomposition";
                    macroMode = "maint";
                } else if (kgDelta < 0) {
                    mode = "Fat Loss Cut";
                    macroMode = "cut";
                } else {
                    mode = "Lean Gain";
                    macroMode = "bulk";
                }
                boolean sustainable = Math.abs(kgPerWeek) <= 0.75;
                String pace = sustainable ? "Sustainable" : "Aggressive";
                int dailyDelta = (int) Math.round((kgDelta * 7700.0) / daysLeft);
                targetKcal = Math.max(Math.max(1200, s.bmr), Math.min(5000, tdee + dailyDelta));

                TextView headline = new TextView(act);
                headline.setText(String.format(Locale.US, "%s  \u00B7  Target %s (%s/wk)",
                        mode, MovingLifePrefs.formatWeight(s.planWeightTarget, imp),
                        MovingLifePrefs.formatWeightDelta((float) kgPerWeek, imp)));
                headline.setTextColor(sustainable ? p.accent : p.amber);
                headline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                headline.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                LinearLayout.LayoutParams hlLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hlLp.topMargin = dp(6);
                planCard.addView(headline, hlLp);

                String fatGoalLine = s.planFatTarget > 3f
                        ? String.format(Locale.US, "  \u00B7  Fat Goal %.1f%%", s.planFatTarget) : "";
                planCard.addView(makeBodyText(String.format(Locale.US,
                        "Pace: %s (%.0f days left)%s\nDaily Target: %d kcal (TDEE %d kcal)\n%s",
                        pace, daysLeft, fatGoalLine, targetKcal, tdee,
                        computeEta(s.history, s.weightKg, s.planWeightTarget, s.planEndSec))));
            } else {
                int cutKcal = Math.max(Math.max(1200, s.bmr), tdee - 440);
                int bulkKcal = tdee + 275;
                TextView headline = new TextView(act);
                headline.setText(String.format(Locale.US, "Maintenance  \u00B7  %d kcal/day", tdee));
                headline.setTextColor(p.accent);
                headline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                headline.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                LinearLayout.LayoutParams hlLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hlLp.topMargin = dp(6);
                planCard.addView(headline, hlLp);

                planCard.addView(makeBodyText(String.format(Locale.US,
                        "Steady Cut (-0.4 kg/wk): %d kcal/day\nLean Gain (+0.25 kg/wk): %d kcal/day",
                        cutKcal, bulkKcal)));
            }

            if (has) {
                int[] macros = MovingLifeAccuracyBridge.computeDailyMacros(targetKcal, s.ffmKg, macroMode);
                MovingLifeLabCanvas.MacroSplitBarView macroBar = new MovingLifeLabCanvas.MacroSplitBarView(act, p);
                macroBar.setData(macros[0], macros[1], macros[2]);
                LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
                mbLp.topMargin = dp(10);
                planCard.addView(macroBar, mbLp);
            }

            TextView editGoalBtn = makeFullButton("Set / Edit 2.0 Goal", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showGoalEditorDialog(s, imp);
                }
            });
            LinearLayout.LayoutParams egLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            egLp.topMargin = dp(10);
            planCard.addView(editGoalBtn, egLp);
            bodyContainer.addView(planCard);

            // Comparisons & Milestones Card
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

            // Connected Tools 2x2 Grid
            LinearLayout r1 = new LinearLayout(act);
            r1.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            r1Lp.bottomMargin = dp(8);
            r1.addView(makeFullButton("Health Connect", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openHealthConnectPermissions();
                }
            }), makeHalfLp(true));
            r1.addView(makeFullButton("Native Plan", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.user.plan.PlanActivity");
                }
            }), makeHalfLp(false));
            bodyContainer.addView(r1, r1Lp);

            LinearLayout r2 = new LinearLayout(act);
            r2.setOrientation(LinearLayout.HORIZONTAL);
            r2.addView(makeFullButton("Native Report", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.weight.report.WeightReportActivity");
                }
            }), makeHalfLp(true));
            r2.addView(makeFullButton("Native Settings", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActivity("com.moving.movinglife.ui.user.SettingActivity");
                }
            }), makeHalfLp(false));
            bodyContainer.addView(r2);
        }

        // ==================== INTERACTIVE MODALS ====================

        private void showProfileSwitcherDialog() {
            final List<MovingLifeWidgetBridge.UserProfile> list = MovingLifeWidgetBridge.getProfiles();
            if (list.size() <= 1) {
                Toast.makeText(act, "Only one user profile found in MovingLife", Toast.LENGTH_SHORT).show();
                return;
            }
            LinearLayout box = makeModalContainer("SWITCH PROFILE");
            MovingLifeWidgetBridge.UserProfile cur = MovingLifeWidgetBridge.getActiveProfile();
            final AlertDialog dlg = createStyledDialog(box);
            for (int i = 0; i < list.size(); i++) {
                final MovingLifeWidgetBridge.UserProfile u = list.get(i);
                boolean sel = cur != null && cur.userId.equals(u.userId);
                String label = u.name + "  (" + (u.sex == 1 ? "M" : "F") + ", " + u.age + "y, " + Math.round(u.heightCm) + " cm)";
                TextView row = makeChoicePill(label, sel, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        MovingLifePrefs.setSelectedUserId(act, u.userId);
                        MovingLifeWidgetBridge.bootstrapFromLocalDb(act, true);
                        MovingLifeWidgetBridge.refreshAllWidgets(act);
                        dlg.dismiss();
                        refresh();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(8);
                box.addView(row, lp);
            }
            dlg.show();
        }

        private void showLabSettingsDialog() {
            final String[] themeKeys = {"amoled", "midnight", "slate"};
            final String[] themeLabels = {"AMOLED", "Midnight", "Slate"};
            final String[] accentKeys = {"cyan", "emerald", "coral", "violet", "gold"};
            final String[] accentLabels = {"Cyan", "Emerald", "Coral", "Violet", "Gold"};
            final String[] bmrKeys = {"katch_mcardle", "mifflin", "cunningham", "vendor"};
            final String[] bmrLabels = {"Katch", "Mifflin", "Cunn.", "Vendor"};
            final String[] actKeys = {"auto", "sedentary", "light", "moderate", "athlete"};
            final String[] actLabels = {"Auto", "Sed.", "Light", "Mod.", "Athl."};

            final String[] selTheme = {MovingLifePrefs.getThemeStyle(act)};
            final String[] selAccent = {MovingLifePrefs.getAccent(act)};
            final boolean[] selImp = {MovingLifePrefs.isImperial(act)};
            final String[] selBmr = {MovingLifePrefs.getBmrFormula(act)};
            final String[] selAct = {MovingLifePrefs.getActivityLevel(act)};
            final float[] selOffset = {MovingLifePrefs.getFatOffsetPct(act)};

            ScrollView sv = new ScrollView(act);
            final LinearLayout box = makeModalContainer("MOVINGLIFE 2.0 SETTINGS");
            sv.addView(box);
            final AlertDialog dlg = createStyledDialog(sv);

            box.addView(makeModalLabel("SURFACE THEME"));
            addPillSelectorRow(box, themeKeys, themeLabels, selTheme);

            box.addView(makeModalLabel("ACCENT COLOR"));
            addPillSelectorRow(box, accentKeys, accentLabels, selAccent);

            box.addView(makeModalLabel("WEIGHT UNITS"));
            final String[] uKeys = {"metric", "imperial"};
            final String[] uLabels = {"Metric (kg)", "Imperial (lb)"};
            final String[] selUnit = {selImp[0] ? "imperial" : "metric"};
            addPillSelectorRow(box, uKeys, uLabels, selUnit);

            box.addView(makeModalLabel("BMR EQUATION"));
            addPillSelectorRow(box, bmrKeys, bmrLabels, selBmr);

            box.addView(makeModalLabel("ACTIVITY LEVEL OVERRIDE"));
            addPillSelectorRow(box, actKeys, actLabels, selAct);

            final TextView offLbl = makeModalLabel(String.format(Locale.US,
                    "DEXA BODY FAT CALIBRATION OFFSET: %+.1f%%", selOffset[0]));
            box.addView(offLbl);
            SeekBar sb = new SeekBar(act);
            sb.setMax(20); // -5.0% .. +5.0% in 0.5% steps
            sb.setProgress(Math.max(0, Math.min(20, Math.round((selOffset[0] + 5.0f) * 2.0f))));
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    selOffset[0] = (progress / 2.0f) - 5.0f;
                    offLbl.setText(String.format(Locale.US,
                            "DEXA BODY FAT CALIBRATION OFFSET: %+.1f%%", selOffset[0]));
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            box.addView(sb);

            TextView saveBtn = makeFullButton("Apply Instantly", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MovingLifePrefs.setThemeStyle(act, selTheme[0]);
                    MovingLifePrefs.setAccent(act, selAccent[0]);
                    MovingLifePrefs.setImperial(act, "imperial".equals(selUnit[0]));
                    MovingLifePrefs.setBmrFormula(act, selBmr[0]);
                    MovingLifePrefs.setActivityLevel(act, selAct[0]);
                    MovingLifePrefs.setFatOffsetPct(act, selOffset[0]);
                    MovingLifeWidgetBridge.bootstrapFromLocalDb(act, true);
                    MovingLifeWidgetBridge.refreshAllWidgets(act);
                    dlg.dismiss();
                    rethemeAndRefresh();
                }
            });
            saveBtn.setBackground(MovingLifeThemeEngine.roundedCard(p.accent, 0, dp(14), 0));
            saveBtn.setTextColor(0xFF041214);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(14);
            box.addView(saveBtn, sLp);

            dlg.show();
        }

        private void addPillSelectorRow(LinearLayout parent, final String[] keys, String[] labels, final String[] target) {
            final LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            final TextView[] views = new TextView[keys.length];
            for (int i = 0; i < keys.length; i++) {
                final int idx = i;
                TextView tv = makeChoicePill(labels[i], keys[i].equals(target[0]), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        target[0] = keys[idx];
                        for (int j = 0; j < views.length; j++) {
                            boolean sel = (j == idx);
                            views[j].setTextColor(sel ? 0xFF041214 : p.textSecondary);
                            views[j].setBackground(MovingLifeThemeEngine.roundedCard(
                                    sel ? p.accent : p.surfaceElevated, sel ? 0 : p.border, dp(12), sel ? 0 : dp(1)));
                        }
                    }
                });
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                views[i] = tv;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i > 0) lp.leftMargin = dp(4);
                row.addView(tv, lp);
            }
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.topMargin = dp(4);
            parent.addView(row, rLp);
        }

        private void showTapeLoggerDialog() {
            MovingLifeWidgetBridge.TapeSnapshot cur = MovingLifeWidgetBridge.getTapeSnapshot(act);
            ScrollView sv = new ScrollView(act);
            LinearLayout box = makeModalContainer("LOG TAPE MEASUREMENTS (CM)");
            sv.addView(box);
            final AlertDialog dlg = createStyledDialog(sv);

            final EditText etNeck = addNumberField(box, "Neck (cm)", cur != null ? cur.neck : 0f);
            final EditText etWaist = addNumberField(box, "Waist at navel (cm)", cur != null ? cur.waist : 0f);
            final EditText etHip = addNumberField(box, "Hip (cm, required for female Navy BF%)", cur != null ? cur.hip : 0f);
            final EditText etChest = addNumberField(box, "Chest (cm, optional)", cur != null ? cur.chest : 0f);
            final EditText etArm = addNumberField(box, "Bicep / Arm (cm, optional)", cur != null ? cur.leftArm : 0f);
            final EditText etThigh = addNumberField(box, "Thigh (cm, optional)", cur != null ? cur.leftThigh : 0f);

            TextView saveBtn = makeFullButton("Save Measurements", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MovingLifePrefs.saveManualTape(act,
                            parseEd(etNeck), parseEd(etWaist), parseEd(etHip),
                            parseEd(etChest), parseEd(etArm), parseEd(etThigh));
                    dlg.dismiss();
                    refresh();
                }
            });
            saveBtn.setBackground(MovingLifeThemeEngine.roundedCard(p.accent, 0, dp(14), 0));
            saveBtn.setTextColor(0xFF041214);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(12);
            box.addView(saveBtn, sLp);
            dlg.show();
        }

        private void showGoalEditorDialog(final MovingLifeWidgetBridge.InsightsSnapshot s, final boolean imp) {
            ScrollView sv = new ScrollView(act);
            LinearLayout box = makeModalContainer("SET MOVINGLIFE 2.0 GOAL");
            sv.addView(box);
            final AlertDialog dlg = createStyledDialog(sv);

            String u = MovingLifePrefs.weightUnit(imp);
            float curTargetDisp = s.planWeightTarget > 10f
                    ? MovingLifePrefs.displayWeight(s.planWeightTarget, imp)
                    : (s.weightKg > 5f ? MovingLifePrefs.displayWeight(s.weightKg, imp) : 0f);
            final EditText etWeight = addNumberField(box, "Target Weight (" + u + ")", curTargetDisp);
            final EditText etFat = addNumberField(box, "Target Body Fat % (optional)", s.planFatTarget);
            long remWks = 12L;
            if (s.planEndSec > System.currentTimeMillis() / 1000L) {
                remWks = Math.max(2L, Math.min(52L, (s.planEndSec - System.currentTimeMillis() / 1000L) / (7L * 86400L)));
            }
            final EditText etWeeks = addNumberField(box, "Duration (weeks, 2\u201352)", (float) remWks);

            LinearLayout btnRow = new LinearLayout(act);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            brLp.topMargin = dp(12);

            TextView clearBtn = makeFullButton("Reset", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MovingLifePrefs.clearCustomGoal(act);
                    MovingLifeWidgetBridge.refreshAllWidgets(act);
                    dlg.dismiss();
                    refresh();
                }
            });
            btnRow.addView(clearBtn, makeHalfLp(true));

            TextView saveBtn = makeFullButton("Save Goal", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    float rawW = parseEd(etWeight);
                    float targetKg = imp ? (rawW / 2.2046226f) : rawW;
                    if (targetKg < 25f || targetKg > 280f) {
                        Toast.makeText(act, "Enter a realistic target weight", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    float fatT = parseEd(etFat);
                    int wks = Math.max(2, Math.min(52, Math.round(parseEd(etWeeks))));
                    long endSec = (System.currentTimeMillis() / 1000L) + (wks * 7L * 86400L);
                    float startKg = s.weightKg > 5f ? s.weightKg : targetKg;
                    MovingLifePrefs.saveCustomGoal(act, startKg, targetKg, fatT, endSec);
                    MovingLifeWidgetBridge.refreshAllWidgets(act);
                    dlg.dismiss();
                    refresh();
                }
            });
            saveBtn.setBackground(MovingLifeThemeEngine.roundedCard(p.accent, 0, dp(14), 0));
            saveBtn.setTextColor(0xFF041214);
            btnRow.addView(saveBtn, makeHalfLp(false));
            box.addView(btnRow, brLp);
            dlg.show();
        }

        private void showWeighInDetailDialog(MovingLifeWidgetBridge.WeighInEntry e,
                                             MovingLifeWidgetBridge.WeighInEntry prev, boolean imp) {
            LinearLayout box = makeModalContainer("WEIGH-IN DETAILS");
            final AlertDialog dlg = createStyledDialog(box);
            String ds = e.tsSec > 0L
                    ? Instant.ofEpochSecond(e.tsSec).atZone(ZoneId.systemDefault()).format(ROW_DATE)
                    : "Measurement";
            float fatKg = e.fatPct > 1f ? (e.weightKg * e.fatPct / 100f) : 0f;
            String deltaStr = prev != null ? (" (" + MovingLifePrefs.formatWeightDelta(e.weightKg - prev.weightKg, imp) + ")") : "";

            StringBuilder sb = new StringBuilder();
            sb.append("Date: ").append(ds).append('\n');
            sb.append("Weight: ").append(MovingLifePrefs.formatWeight(e.weightKg, imp)).append(deltaStr).append('\n');
            if (e.fatPct > 0f) {
                sb.append(String.format(Locale.US, "Body Fat: %.1f%% (%s)\n", e.fatPct, MovingLifePrefs.formatWeight(fatKg, imp)));
            }
            if (e.leanKg > 5f) {
                sb.append("Lean Mass: ").append(MovingLifePrefs.formatWeight(e.leanKg, imp)).append('\n');
            }
            if (e.musclePct > 0f) sb.append(String.format(Locale.US, "Muscle Rate: %.1f%%\n", e.musclePct));
            if (e.waterPct > 0f) sb.append(String.format(Locale.US, "Body Water: %.1f%%\n", e.waterPct));
            if (e.boneKg > 0.5f) sb.append("Bone Mass: ").append(MovingLifePrefs.formatWeight(e.boneKg, imp)).append('\n');
            if (e.bmi > 0f) sb.append(String.format(Locale.US, "BMI: %.1f\n", e.bmi));
            if (e.bmr > 0) sb.append("BMR: ").append(e.bmr).append(" kcal\n");
            if (e.heartRate > 30) sb.append("Heart Rate: ").append(e.heartRate).append(" bpm\n");

            box.addView(makeBodyText(sb.toString().trim()));
            TextView ok = makeFullButton("Close", new View.OnClickListener() {
                @Override public void onClick(View v) { dlg.dismiss(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(12);
            box.addView(ok, lp);
            dlg.show();
        }

        private void openHealthConnectPermissions() {
            String[] actions = {
                    "android.health.connect.action.MANAGE_HEALTH_PERMISSIONS",
                    "androidx.health.ACTION_MANAGE_HEALTH_PERMISSIONS",
                    "androidx.health.ACTION_HEALTH_CONNECT_SETTINGS"
            };
            for (String action : actions) {
                try {
                    Intent i = new Intent(action);
                    i.putExtra(Intent.EXTRA_PACKAGE_NAME, act.getPackageName());
                    act.startActivity(i);
                    return;
                } catch (Throwable ignored) {
                }
            }
            Toast.makeText(act, "Open Android Settings \u2192 Health Connect \u2192 MovingLife to enable Lean/Bone/Water/BMR permissions", Toast.LENGTH_LONG).show();
        }

        // ==================== UI HELPERS ====================

        private LinearLayout makeModalContainer(String title) {
            LinearLayout box = new LinearLayout(act);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(18), dp(18), dp(18), dp(18));
            box.setBackground(MovingLifeThemeEngine.roundedCard(p.surface, p.border, dp(22), dp(1)));
            TextView t = makeCardTitle(title);
            t.setTextColor(p.accent);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            box.addView(t);
            return box;
        }

        private AlertDialog createStyledDialog(View content) {
            AlertDialog dlg = new AlertDialog.Builder(act).setView(content).create();
            Window w = dlg.getWindow();
            if (w != null) w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            return dlg;
        }

        private TextView makeModalLabel(String text) {
            TextView tv = makeCardTitle(text);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(12);
            tv.setLayoutParams(lp);
            return tv;
        }

        private EditText addNumberField(LinearLayout parent, String label, float initialVal) {
            parent.addView(makeModalLabel(label));
            EditText et = new EditText(act);
            et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            et.setTextColor(p.textPrimary);
            et.setHintTextColor(p.textMuted);
            et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            et.setPadding(dp(12), dp(10), dp(12), dp(10));
            et.setBackground(MovingLifeThemeEngine.roundedCard(p.surfaceElevated, p.border, dp(12), dp(1)));
            if (initialVal > 0.1f) {
                et.setText(String.format(Locale.US, "%.1f", initialVal));
            } else {
                et.setHint("0.0");
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(4);
            parent.addView(et, lp);
            return et;
        }

        private float parseEd(EditText et) {
            try {
                String s = et.getText() != null ? et.getText().toString().trim() : "";
                return s.isEmpty() ? 0f : Float.parseFloat(s);
            } catch (Throwable ignored) {
                return 0f;
            }
        }

        private TextView makeChoicePill(String label, boolean selected, View.OnClickListener click) {
            TextView tv = new TextView(act);
            tv.setText(label);
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(selected ? 0xFF041214 : p.textSecondary);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tv.setPadding(dp(8), dp(8), dp(8), dp(8));
            tv.setBackground(MovingLifeThemeEngine.roundedCard(
                    selected ? p.accent : p.surfaceElevated, selected ? 0 : p.border, dp(12), selected ? 0 : dp(1)));
            tv.setOnClickListener(click);
            return tv;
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
            tvV.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.5f);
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
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tv.setPadding(dp(10), dp(7), dp(10), dp(7));
            tv.setBackground(MovingLifeThemeEngine.roundedCard(bgCol, 0, dp(16), 0));
            tv.setOnClickListener(click);
            tv.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return tv;
        }

        private void addMarginLeft(View v, int px) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
            lp.leftMargin = px;
            v.setLayoutParams(lp);
        }

        private TextView makeFullButton(String label, View.OnClickListener click) {
            TextView tv = new TextView(act);
            tv.setText(label);
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(p.textPrimary);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            tv.setPadding(dp(10), dp(11), dp(10), dp(11));
            tv.setBackground(MovingLifeThemeEngine.roundedCard(p.surfaceElevated, p.border, dp(14), dp(1)));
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

    private static List<MovingLifeWidgetBridge.WeighInEntry> filterByDays(
            List<MovingLifeWidgetBridge.WeighInEntry> all, int days) {
        if (all == null || all.isEmpty() || days <= 0) {
            return all != null ? all : new ArrayList<MovingLifeWidgetBridge.WeighInEntry>();
        }
        long latestTs = all.get(all.size() - 1).tsSec;
        long cutoff = latestTs - (days * 86400L);
        List<MovingLifeWidgetBridge.WeighInEntry> out = new ArrayList<>();
        for (MovingLifeWidgetBridge.WeighInEntry e : all) {
            if (e.tsSec >= cutoff) out.add(e);
        }
        return out.size() >= 2 ? out : all;
    }

    private static float extractMetric(MovingLifeWidgetBridge.WeighInEntry e, int metric, boolean imp) {
        switch (metric) {
            case 1: return e.fatPct;
            case 2: return e.leanKg > 5f ? MovingLifePrefs.displayWeight(e.leanKg, imp) : 0f;
            case 3: return e.bmi;
            case 4: return e.bmr;
            case 5: return e.waterPct;
            default: return MovingLifePrefs.displayWeight(e.weightKg, imp);
        }
    }

    private static String metricUnit(int metric, boolean imp) {
        switch (metric) {
            case 1:
            case 5: return "%";
            case 3: return "";
            case 4: return "kcal";
            default: return MovingLifePrefs.weightUnit(imp);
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
