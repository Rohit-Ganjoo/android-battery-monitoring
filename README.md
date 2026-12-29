# Battery Monitor

A privacy-first native Android battery monitoring app built with **Kotlin**, **Jetpack Compose**, and **Room**.  
Designed in a minimal **Nothing OS–inspired AMOLED black** aesthetic (`Doto` + `Space Mono` typography) with local-only data storage.

---

## Screenshots

| Overview | Graph | Apps | Insights |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/overview.jpg" alt="Overview tab" width="210" /> | <img src="docs/screenshots/graph.jpg" alt="Graph tab" width="210" /> | <img src="docs/screenshots/apps.jpg" alt="Apps tab" width="210" /> | <img src="docs/screenshots/insights.jpg" alt="Insights tab" width="210" /> |

<p align="center">
  <img src="docs/screenshots/nav_icons.png" alt="Navigation icons" width="60" /><br/>
  <sub>Custom 4-stage navigation icons: Overview · Graph · Apps · Insights</sub>
</p>

> *Note: Mockups shown above include sample values for visual illustration; the app always displays real readings recorded on your device.*

---

## Features

### 1. Overview
- **Color-coded Hero Battery Card** with animated liquid wave fill:
  - `≥ 60%` Forest Green (`#2D9B2B`)
  - `40–59%` Gold (`#FFD700`)
  - `20–39%` Orange (`#FFA500`)
  - `6–19%` Red (`#E12C2C`)
  - `≤ 5%` Engineering Orange (`#D40000`)
- **Discharge Summary** (estimated time remaining from recent usage, screen-on / screen-off time & `%/h` drain).
- **Live / Last Charging Summary** (duration, start → end %, speed `%/h`, avg/peak power in Watts, estimated mAh added, max temperature, ETA to full while charging).
- **Top 3 Apps Since Last Charge** (tap to jump to Apps tab).
- **Live Metrics** (Current, Power, Voltage bar gauge, Temperature sparkline) with automatic current unit/sign calibration.
- **Battery Health** (estimated health capped at 100% from ≥ 40% charge sessions, remaining mAh, design capacity, **app-tracked Cycle count**, and **Full charging count > 90%**).
- **Tappable Recording Pill** (start/stop foreground monitoring with confirmation).

### 2. Graph
- Stacked synchronized panels for **Battery %**, **Current (mA)**, **Voltage (V)**, **Power (W)**, and **Temperature (°C)** with warning band above `40 °C`.
- Color-coded by state: **Wired charging** (blue), **Wireless charging** (green), **Discharging** (orange), plus continuous **screen-on shading**.
- Day selector (last 7 days), Range selector (`30m`, `1h`, `6h`, `24h`), `Now` jump, and Charging/Discharging filter chips.
- **Pinch-to-zoom**, **horizontal pan**, **long-press scrub**, **dedicated marker slider**, and **prev/next step arrows**.
- **Point Details** card showing exact timestamp, all electrical/thermal readings, session stats, screen state, charger type, and resolved foreground app name.
- Honest gaps where nothing was recorded — never invents data.

### 3. Apps
- **Smart Offline Categories** (4-tier order):
  1. Manual choice (never overwritten)
  2. Bundled global + **Indian apps** catalog (UPI, banking, shopping, streaming, travel, education, social, tools)
  3. Android `ApplicationInfo.category` & legacy game flag
  4. `Uncategorised` (with **batch assignment** tool to categorize multiple apps at once)
- Categories include **Finance and Payments**, **Shopping**, **Camera and Photos**, **Travel and Maps**, **Education**, **Tools**, plus custom user categories (add/rename/delete).
- **Expandable System Breakdown** into 8 sub-groups (*Launcher, System UI, Phone and calls, Keyboard, Google services, Phone maker apps, Settings, Other system*) → individual apps.
- **User-facing preinstalled apps** (Chrome, YouTube, Camera, Gallery, Maps, etc.) shown in their own categories.
- **Donut chart** (with `< 3%` grouped as Others), sorted **bar chart**, separate **Screen-off drain** card, sortable Level 1 / Level 2 table, and **App Detail Dialog** (screen time, est. mAh, mAh/h, usage spans, category reason, Force stop shortcut).
- **Possible background activity** list using `NetworkStatsManager` (clearly labeled as a clue, not proof of battery drain).

### 4. Insights
- **Today's Story** with single-pass border glow animation.
- **Offline Battery Forecast** trained on-device using recency-weighted drain by hour, weekday/weekend, and screen state (`"Still learning"` until 7 days of data exist), with range and past accuracy tracking.
- **Same Time Yesterday** comparison (`%`, screen time, temperature).
- **Habit Score (0–100)** based on drops `< 15%`, time at `100%` plugged in, and hot charging `≥ 40 °C` (tap for exact math breakdown).
- **Why Did It Drain?** comparison bars vs. 7-day average.
- **Interactive Heat Map** (12 two-hour blocks across today — tap any block for details) and `"Often warmer during"` summary.
- **My Routine** (usual plug-in time, start → end %, average duration).
- **Optional Outside Weather** (off by default): uses approximate location only with **Open-Meteo** while the app is open; no GPS coordinates stored; includes turn-off & delete saved weather controls.

### 5. Settings, Reports & Utilities
- **Local Battery Alerts:** Charge target reminder (`75–95%`), high temperature warning (`38–45 °C`, 15-min cooldown), low battery warning (`10–25%`), and quick link to system Battery settings.
- **Full Backup & Restore:** Saves a checkpointed ZIP of the entire Room database + all settings to `Downloads/` so data survives app uninstall (plus Share & Restore).
- **Printable PDF Reports:** Generate A4 vector PDF reports (*Hour, Day, Week, Month*) offline using `android.graphics.pdf.PdfDocument`, saved to `Downloads/`.
- **Recording Health Check:** Last 24-hour continuity report, gap diagnostics, permissions checklist, and OEM battery optimization guidance.
- **Sampling Intervals:** Independent `1s / 10s / 30s / 60s` selectors for screen-on and screen-off (applied immediately without restarting recording).
- **Display Refresh Rate:** `Auto (Max)`, `30 / 60 / 120 / 144 Hz` selector.
- **Advanced Graph Colors:** Customize every line, marker, accent, and shade from curated swatches.
- **Home Screen Widget:** Pure AMOLED black static battery fill widget.
- **Swipe Navigation:** Smooth `HorizontalPager` across all 4 tabs with proper `BackHandler` gesture navigation.

---

## Privacy & Architecture
- **Local-only storage:** All battery readings, summaries, categories, and preferences stay inside the on-device **Room** database (`battery_monitor.db`).
- **Retention:** Keeps raw per-second samples for **7 days**, then compacts older data into permanent **hourly summaries**, **daily summaries**, and **1-minute averages** in a single transaction before deleting raw rows.
- **Network access:** Used **strictly** for optional, user-initiated Open-Meteo weather (off by default).
- **Low overhead:** `specialUse` foreground service with zero wakelocks, batched Room flushes, throttled notifications, and animations that pause when hidden or when reduced motion is enabled.

---

## Tech Stack
- **Language:** Kotlin `2.1.0`
- **UI:** Jetpack Compose (`BOM 2025.02.00`), Material 3 (`1.3.1`), `HorizontalPager`
- **Database:** Room `2.7.2` with KSP `2.1.0-1.0.29` (non-destructive migrations `1 → 5`)
- **Build:** AGP `9.5.3`, Gradle `9.6.0`, Java 17
- **SDK:** `minSdk 31`, `compileSdk / targetSdk 36`

---

## Build Instructions

```powershell
# Build release APK
./gradlew :app:assembleRelease
```

The release APK is generated at:
`app/build/outputs/apk/release/app-release.apk`
