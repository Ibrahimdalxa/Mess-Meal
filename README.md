# Mess Meal — Android

Meal management app for a 9-person hostel mess. Native Android (Kotlin,
single Activity, programmatic Views, no third-party dependencies).
Uses the same Supabase backend and accounts as the web version:
register/log in with name + PIN, daily Morning/Lunch/Dinner checkmarks
(Morning = 0.5 meal, Lunch/Dinner = 1), bazar list submission with total
cost, dashboard daily totals, monthly full sheet + Bangla report, and
personal summary (meal rate, My Due, Due to Me). Extra cost is fixed at
৳3,680/month, split equally (৳408.89 per member).

- Package: `com.mrs.messmeal`
- Version: 1.5.0
- Min Android: 8.0 (API 26)

## Build with GitHub Actions (Mr. S's flow)

1. Create a new empty GitHub repository (e.g. `Mess-Meal`), public, no README.
2. In the Muse GitHub app settings, tick the new repo (keep other repos
   ticked too) and Save.
3. Muse pushes this project code to the repo.
4. In the repo, create `.github/workflows/build.yml` and paste the contents
   of `mess-meal-android-build.yml` (given separately — Muse cannot push
   workflow files).
5. Go to the repo's **Actions** tab → **Build Mess Meal APK** →
   **Run workflow**.
6. When it finishes, download the **Mess-Meal-debug** artifact, unzip it,
   and install `app-debug.apk` on the phone (allow "install unknown apps"
   for your browser/file manager if asked).

## What's new in v1.5.0

- Professional UI redesign (Mr. S tested v1.1.0 and asked for it):
  proper status-bar insets (header no longer overlaps the clock),
  compact type scale, card system on a soft off-white background,
  profile/settings/date/meal cards, dashboard stat cards + bazar hero,
  styled tables with header shading and zebra rows, summary stat cards
  with a red/green due hero, slim floating bottom nav with labels and
  the green U-arc kept. Bottom nav upgraded to circular icon pills,
  each menu with its own original vector icon (My Sheet = checklist
  sheet, Dashboard = 2×2 grid, Full Sheet = table, Summary = receipt
  with coin): inactive soft-lavender circle with steel-blue icon,
  active purple-gradient circle with white icon, animated emphasis,
  green U-arc underneath. Identity kept: purple/teal/mint/steel-blue and
  the black square check boxes (now filled teal when checked).
- All logic unchanged: Supabase accounts, locks, update check, math.
- Release tag for this version: `v1.5.0` (aligns with in-app version,
  so Check for update settles on "latest version").

## What's new in v1.1.0

- Professional date control: tap the DD/MM/YYYY boxes for a calendar
  picker, or step one day with the ◀ ▶ arrows (My Sheet + Dashboard).
- Meal lock: Morning/Lunch/Dinner can be checked or unchecked for
  **today and future days only** (Bangladesh time). Past days are locked
  in the app and in Supabase (`LOCKED_PAST_DAY`).
- Bazar lock: submission and delete are open for the **running month and
  future months only**. Past months are locked in the app and in
  Supabase (`LOCKED_PAST_MONTH`).
- **Check for update** button (My Sheet + Summary, shows current
  version): checks the latest GitHub Release of `Ibrahimdalxa/Mess-Meal`
  and offers the new APK download when a newer version exists.

## Update / release flow

1. Muse pushes the new code to `main` (workflow file paste is the
   owner's step, as before).
2. Owner runs the one-time SQL update for this version in the Supabase
   SQL Editor (v1.1.0: `supabase-update-v1.1.sql` — date locks).
3. Owner creates a release tag matching the app version, e.g. `v1.5.0`
   (GitHub → Releases → Draft a new release → tag `v1.5.0` → Publish),
   **or** just pushes the tag. The workflow then builds the APK and
   attaches `Mess-Meal-v1.5.0.apk` to that release automatically.
4. Members tap **Check for update** inside the app and download/install
   the new APK over the old one. (Debug signing key is generated per
   CI build, so if install-over fails with a signature error, uninstall
   the old app first — account and data are safe in Supabase, just log
   in again.)

## Notes

- Internet is required; all data lives in Supabase, shared by the 9 members.
- The same name + PIN works in the web version and this Android app.
- PINs are hashed (SHA-256) and checked inside Supabase; the app never
  sees other members' PINs.
- Debug APK is for the mess members' own phones. A signed release build
  can be added later for wider sharing.

### Glass UI layer (2026-12-28, Mr. S asked for Apple-style glass effect)
- Soft purple/teal/mint glow gradient background; frosted translucent cards
  with bright edge highlights and sheen; purple glass header; frosted notch
  navigation bar with glossy active circle; glass buttons, inputs and bazar
  sheet. Simulated frosted translucency (no backdrop blur) for minSdk 26
  safety and readability. Same v1.5.0 / versionCode 3, logic unchanged.

### Liquid Glass rebuild (2026-12-28, Mr. S: "not top notch — learn from stormaref/LiquidGlassSkill")
- Technique adapted from [stormaref/LiquidGlassSkill](https://github.com/stormaref/LiquidGlassSkill)
  (MIT; refraction-field lineage dashersw/liquid-glass-js, MIT) — adapted to
  native Android Kotlin, no code copied. Learned technique also saved as the
  `liquid_glass_android` custom skill.
- Backdrop first: uneven off-centre violet/pink/cyan/teal ambient mesh over
  light lavender-gray, strong enough to read through panels.
- Glass is colorless: tint white→gray at ~13% alpha (skill's ~6% raised to
  10–18% only because Android programmatic Views have no live backdrop blur;
  still far below the previous milky 65–78%). Colour arrives from the mesh.
  Branded CTA/header/hero/active-nav-circle keep purple/teal tint at
  55%→42% alpha with the rim intact.
- Rim = three inset highlights (top white 55%, hairline white 12%, bottom
  white 6%) + dark hairline border rgba(30,33,45,0.12) + soft shadow,
  drawn by a custom `GlassDrawable` with diagonal specular sheen.
- No nested glass: children of a panel paint no background/border/radius —
  meal rows, table rows, bazar item rows and segmented tabs separate by
  spacing/type; inputs and chips use the low-alpha chip tier; the bazar
  dialog uses the modal frost tier (~44% white wash) for readability.
- Honest limit: refraction is **simulated** at the rim (lens band with
  violet→cyan fringe, corner-boost brightening, inner shadow opposite the
  light), not live backdrop displacement — that is not safely available to
  programmatic Views on minSdk 26, and no RenderEffect hacks are used.
- Same v1.5.0 / versionCode 3, logic and travelling-notch nav unchanged.
