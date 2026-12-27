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
- Version: 1.0.0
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

## Notes

- Internet is required; all data lives in Supabase, shared by the 9 members.
- The same name + PIN works in the web version and this Android app.
- PINs are hashed (SHA-256) and checked inside Supabase; the app never
  sees other members' PINs.
- Debug APK is for the mess members' own phones. A signed release build
  can be added later for wider sharing.
