# Patches

> Generated from `patches-list.json` — **v1.11.0** (`main`) · **13 patches** across **2 apps** · back to [README](README.md)

---

## Clue Period & Cycle Tracker (com.clue.android)

**Supported versions:** `282.0` `281.0` `275.0`

| Patch | Details |
|---|---|
| **Better widgets** | Adds Clue-styled home-screen widgets (Clue Compact, Clue Dashboard, and Clue Discreet) with live previews and an on-device theme &amp; opacity configurator.<br><sub>Options: Default widget theme</sub> |
| **Custom app name** | Changes Clue's launcher and app name (e.g. to a discreet label like Journal or Notes).<br><sub>Options: App name</sub> |
| **Disable trackers and analytics** | Disables Adjust, Braze telemetry, Datadog RUM, Firebase Analytics collection, and strips the AD_ID permission. |
| **GmsCore support** | Routes Google Play Services (Google Sign-In, push notifications) through Morphe or ReVanced MicroG/GmsCore. Health Connect is left untouched.<br><sub>Options: MicroG / GmsCore package, Original certificate SHA-1 (optional)</sub> |
| **Hide promotional popups and sales** | Blocks Braze in-app promotional modals and clears sale/promo banners. |
| **Unlock Plus** | Forces Clue Plus subscription active, unlocking all premium features. |

---

## MovingLife (com.moving.movinglife)

**Supported versions:** `5.13.1`

| Patch | Details |
|---|---|
| **Accurate body composition** | Upgrades MovingLife 8-electrode &amp; 4-electrode calculations with clinical BMR/TDEE (Katch-McArdle / Mifflin-St Jeor / Cunningham), locale &amp; activity fixes, exact BMI, and optional calibration offset.<br><sub>Options: BMR &amp; TDEE formula, Activity level override, BIA population profile, +2 more</sub> |
| **Better charts** | Adds a 7-day EMA trend line overlay, smooth bezier curves, smart Y-axis auto-scaling, and pinch-to-zoom/drag on MovingLife charts.<br><sub>Options: 7-day EMA trend overlay, Smooth bezier curves, Pinch-to-zoom &amp; smart Y-axis</sub> |
| **Better plans &amp; body insights** | Adds Smart Plan Coach (dynamic calories, protein, EMA ETA), Metabolic/Bone/Muscle Ages, and Cardiac Index/BSA/FFMI insights to MovingLife Plans &amp; Reports. |
| **Disable telemetry &amp; trackers** | Disables Umeng analytics, Tencent Bugly crash reporting, and Facebook auto-initialization in MovingLife. |
| **Expanded Health Connect permissions** | Declares Health Connect write permissions for Lean Body Mass, Bone Mass, Body Water, and BMR in MovingLife. |
| **Fitness Lab UI revamp** | Revamps MovingLife with a global Dark/AMOLED theme and a 3-tab Fitness Lab dashboard (Hero rings, EMA area chart, 8-electrode segmental heatmap, 6 Body Ages, and Smart Plan Coach).<br><sub>Options: Dark surface style, Accent color, Launch directly into Fitness Lab</sub> |
| **Weight &amp; trend widget** | Adds a full-width MovingLife home-screen widget showing latest weight, body fat, muscle, BMR, and a 7-day EMA trend sparkline. |

---
