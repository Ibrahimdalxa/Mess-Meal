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
- Version: 1.5.1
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

## What's new in v1.5.1 (unslop UI, same features as v1.5.0)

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
- Release tag for this version: `v1.5.1` (aligns with in-app version,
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

### Debug + flagship refinement pass (2026-12-28, "debug again of the ui and animation" + "ui is looking beginner level")
- Bugs fixed: rapid-tap notch retarget snap (cancel() fired the old
  onAnimationEnd snap — listeners now removed before cancel + generation
  guard); animator cancelled on detach; edge-menu notch overflow (fixed
  48dp half-width overflowed the bar by 12dp at 320dp wide — now
  min(46dp, cell/2-3dp) and bar clipped to its rounded rect so the notch
  merges into the corner); overshoot clamped at edge menus; icon pop now
  distance-based (no jump on retarget); nav labels in sp + shrink-to-fit;
  pressed highlight + select-on-release + TalkBack performClick works;
  status/nav insets from real WindowInsets (no double-count on pre-15,
  correct edge-to-edge on Android 15+); scroll resets on screen switch;
  re-tapping the active menu no longer rebuilds/reloads; loading dialog
  delayed 400ms (fast loads don't flicker, nav glide stays visible) with
  lifecycle guards; date controls fit 320dp (were 6dp over); month picker
  fits 320dp; touch targets raised to 44-48dp; ripple pressed feedback;
  GlassDrawable rounded outline (elevation shadows follow corners),
  colorFilter honoured, shaders cached (no per-draw allocation);
  mesh shaders cached; elevation shadows unclipped; inputs single-line +
  IME next; bazar dialog keyboard resize; table fading edge.
- Flagship refinement to reference demo levels: mesh dialled to subtle
  pastel (violet ~20%, pink ~16%, cyan ~14% over #E8EAF2), diagonal sheen
  stripes removed (faint top light only), delicate rim, radii scale
  12/20/full, letter-spaced section labels, darker muted text for
  contrast, branded purple/teal deepened (less candy, better white-text
  contrast), nav bar menu-tier frost so scrolling content never fights
  icons, checkbox/chips/inputs delicate chip tier.
- Same v1.5.0 / versionCode 3, logic and Supabase untouched.
  Previews regenerated (labelled mocks).

### Tiro Bangla whole-app font (2026-12-28, Mr. S: "You can use tiro Bangla font for whole app")
- Tiro Bangla regular + italic delivered as base64 text assets
  (`app/src/main/assets/fonts/tiro_bangla.b64`,
  `tiro_bangla_italic.b64`), decoded to `cacheDir` on first use by
  `MainActivity.loadTiro` and cached; any failure falls back to the
  system font, never a crash. Why not `res/font/*.ttf`: the GitHub
  push route is UTF-8 text only, so binary font files cannot be
  delivered that way and the build would fail on missing `R.font`
  resources. Base64 assets need no workflow change and no extra
  steps. Loaded once and applied to every text surface the app
  draws: text/button/field helpers, header, cards, tables (Bangla
  report), summary, auth, bazar dialog, bottom-nav labels (custom
  Paint), dialogs (styled after show) and toasts (best effort —
  Android 11+ may keep the system font for text toasts). System
  surfaces code cannot reach (date picker) keep the system font,
  since there is no `@font` resource for a theme `fontFamily`.
- Font: Tiro Bangla by Tiro Typeworks, via Google Fonts, licensed
  under the SIL Open Font License 1.1
  (https://scripts.sil.org/OFL). Bundling/redistribution permitted
  under the OFL; the font is not sold by itself.
- Coverage verified from the TTF cmap: Latin, digits, Bengali block
  and the taka sign ৳ (U+09F3) are in the font. ✓, ◀ ▶ and emoji are
  not — those glyphs fall back to the system font automatically.
- Tiro Bangla has no bold weight: bold is synthetic
  (`Typeface.create(base, Typeface.BOLD)`); italic uses the real
  italic file. Font padding kept on body/table text so Bangla
  matra/conjuncts do not clip. Font data is ~570 KB as TTF
  (regular 288,232 B + italic 293,988 B); base64 text assets are
  ~769 KB before APK compression (base64 inflates by ~33%, but the
  APK zip compresses the text well, so the installed-size cost is
  close to the TTF total). Round-trip verified: decoding the .b64
  assets reproduces the original TTFs byte-for-byte (SHA-256 match).
- Same v1.5.0 / versionCode 3, logic/animation/glass unchanged.
  Previews regenerated with Tiro Bangla (labelled mocks).
- Build failure fixed (2026-12-28): Actions run 52151688665 on the
  Tiro commit failed at `gradle assembleDebug` with
  `MainActivity.kt:2621:1: error: syntax error: Unclosed comment.`
  Cause: Kotlin block comments nest, and the class KDoc contained the
  path `assets/fonts/*.b64` — the `/*` inside opened a nested comment,
  so the closing `*/` only closed the inner one and the rest of the
  file was swallowed. Fix: reworded that line to "base64 assets under
  assets/fonts" (no `/*` sequence). Reproduced and verified locally
  with JDK 17 + Android 35 + Kotlin 2.0.21 (aapt2 link, kotlinc,
  d8, zipalign, apksigner): APK builds, signs and contains both
  font assets. Lesson: never write `/*` inside a Kotlin block comment.

### Unslop pass (2026-12-28, Mr. S: "Apply unslop in ui. App")
- Method: unslop by Damir Sokolovsky (@heydamir),
  https://github.com/heydamir/unslop, CC BY 4.0. Direction: exact,
  warm, ledger-like; world = shared mess notebook / market list;
  moments = Bangla monthly report table + due figure; signature =
  travelling-notch nav with green arc + black square check boxes.
- Spacing: consistent card padding/rhythm, section-label rhythm.
- Color: violet/pink/cyan mesh and glass-everywhere removed. Warm
  paper page (#F7F4EE), solid surfaces (#FDFBF7) with hairline
  borders, restrained shadow. One accent: Mr. S's purple. Teal is
  functional only (checked meal), red/green only for due state.
  Header is quiet (ink title, small purple rule), no gradient/mint.
- Icons: all emoji removed. Original line vector icons for
  morning (sun), lunch (bowl), dinner (moon); status dot + text for
  due; locked state is text/dash, not a lock emoji.
- Copy: sentence-case section labels, decorative subtitles cut,
  plain lock/update messages, no exclamation marks.
- Type: Tiro Bangla kept whole-app; hierarchy by size/color,
  synthetic bold only for titles, primary action and key figures.
- Layout/details: radius by size (controls 10, cards 16, chips 6),
  neutral stat figures, ledger table styling (header band, faint
  row banding, totals bold), version/update is a quiet footer row
  on Summary only (Check for update still functional).
- Motion: notch glide kept, 320ms ease-out settle, no overshoot.
- Verified locally with JDK 17 + Android 35 + Kotlin 2.0.21 manual
  pipeline (aapt2 compile/link, kotlinc, d8, zipalign, apksigner):
  signed app-debug.apk 1.2 MB, meal icons + Tiro assets inside.
  Same v1.5.0 / versionCode 3, logic/Supabase unchanged.
  Previews regenerated in Tiro Bangla (labelled mocks).
