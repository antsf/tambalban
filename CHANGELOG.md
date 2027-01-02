# Changelog

All notable changes to TambalBan documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/).

---

## [Unreleased]

---

## [2.0.0] — 2027-01-03

### Added
- Peta works like Google Maps: a sheet with three stops that cannot be dismissed, the picked workshop's summary inside it, filter chips, a round search field that opens a full search page (recent and nearby), and a my-location button that is always there
- *Lupa kata sandi?* on Masuk opens the reset page in the browser
- *Kelola akun*: a screen of its own for signing out, editing the account and deleting it
- Profil links to the privacy policy and to the page for deleting the account
- App version at the end of the Profil screen
- *Usulkan perubahan* on a workshop's page: update its data, move a wrong pin, or report it closed or
  duplicate. *Usulan saya* on Profil shows what became of each. Needs the matching `/api/v2` routes of
  tambalban-web to be live.
- Apache-2.0 license and contribution guide
- AdMob native ads in WorkshopListActivity: injected every 5 workshop items, memory-safe destroy in onDestroy

### Changed
- The tab and list screen are called *Tambal ban*; the heading and result count are gone, and adding a
  workshop is a *Tambah* button that stays clear of ads
- Profil: identity card first, then suggestions, then the *Pengaturan* and *Dukung aplikasi* groups
- *Edit profil* is now *Edit akun*, asks before discarding unsaved changes, and stays open after a new photo
- Masuk and Daftar akun without the tyre icon; form fields are at least 56dp tall
- The banner ad sits at the top of Peta and Daftar, in a row of its own that keeps its height while the ad loads
- The ad inside the list is one compact row (about 72dp) instead of a card with a full-width button
- Tambah bengkel in two steps: put the pin on the map, then the details. It asks whether a workshop within 100 m is the
  same one, takes services and WhatsApp, and only the name is required
- Masuk, Daftar akun, Profil and Edit profil follow the new look; Profil shows the latest suggestions and their status
- Daftar: nearest first, filters for phone number and opening hours, photo only when there is one, link to add a workshop
- Detail: shows only real data and names what is missing, map of the place, reviews can be written, reporting is one tap away
- Bottom navigation Peta, Daftar, Profil. Home shows the count and straight-line distance of nearby workshops, with Rute
  and Detail on the selected one; close map markers are grouped; the map is dark in the dark theme
- New look, shared with the website: ink, white and signal yellow, Passion One headings, 12 dp corners, tyre logo as
  app icon, splash and map marker. The dark theme follows
- `compileSdk` and `targetSdk` raised to 36 (Android 16), required by Google Play for updates
- **Backend moved from Supabase to the tambalban-web bearer API** (`/api/v2`, Cloudflare D1).
  Sessions are opaque bearer tokens with no refresh flow, and the server decides the user id.
  Workshop and avatar photos upload as multipart.
- The API URL (`TAMBALBAN_API_URL`) and AdMob settings are read from `local.properties` or the
  environment; release builds fail if any is missing
- Buttons, cards and type use the existing design tokens; unused duplicate layouts and styles removed
- CI also runs for `version-2`
- `supabase_schema.sql`: profiles are readable by their owner only, and new submissions must be unverified
- `ad_native.xml`: restyled to match workshop card using MaterialCardView, theme colors, and "Iklan" label
- `activity_workshop_list.xml`: RecyclerView constrained above adContainer to fix banner overlap
- `WorkshopListAdapter`: refactored to multi-view-type adapter supporting workshop and native ad slots
- `WorkshopListActivity`: wires native ad loading per slot on workshop list update, destroys ads on destroy
- All user-visible strings externalized to string resources (i18n) — no hardcoded UI text
- Docs (README, SPEC) aligned with the real shared `tambal_ban` schema

### Security
- The app no longer asks for the phone call permission; Telepon opens the dialer
- Release builds refuse unencrypted `http://` connections; debug builds still allow them for a local server
- Removed the `admin_delete_review` RLS policy — any authenticated user could delete any
  review. Review deletion is now admin-only via the service role.

### Fixed
- The bottom navigation no longer rides up above the keyboard
- Crash reports carry the account id from sign-in, and no longer after signing out
- The *Tema gelap* switch showed *off* after changing the theme
- A new profile photo no longer closes Edit akun and loses the name or phone being typed
- Opening Daftar no longer leaves the Peta banner without pause and clean-up: each screen owns its banner
- A new workshop that failed to send was reported as added, and the form was lost
- A new workshop without a chosen location was placed in the middle of Jakarta
- Photos over 5 MB or in HEIC are converted before upload instead of being refused
- Signing in and up show the server's reason; the name given at sign-up is saved
- Saving the profile no longer deletes the photo, and changing the photo no longer deletes the name and phone number
- Edit profil no longer saves "-" as the name, and rotating the phone no longer mixes up form fields
- The keyboard no longer covers form fields
- Detail no longer claims every workshop is open now or open 24 hours, and no longer dials a placeholder number
- Telepon opens the dialer on Android 11 and newer
- Daftar no longer repeats all workshops when scrolled to the end, and asks for ads only when their place is on screen
- Signing out returns to the map; signing in again no longer closes the app
- Home: a retry clears the error, and an empty search result is no longer replaced by nearby workshops
- The map shows the OpenStreetMap attribution
- System navigation buttons now follow the theme chosen in the app from the first screen
- Removed five font files that were saved web pages, not fonts
- ProGuard/R8 config keeps kotlinx-serialization classes — release builds no longer crash
  on JSON deserialization

---

## [0.22.0] — 2026-05-11

### Added
- Splash screen, signing keystore, and overall UI polish
- Unit and Espresso tests across all features

## [0.21.0] — 2026-05-10

### Changed
- "Bengkel" renamed to "Tambal Ban" across all UI labels and strings

## [0.20.0] — 2026-05-10

### Added
- Firebase Analytics: screen_view tracking on all activities (auto via BaseActivity)
- Firebase Analytics: events for login, register, logout, search, share, theme toggle
- Firebase Analytics: events for call workshop, navigate to workshop, review submit, workshop submit
- Firebase Crashlytics: crash reporting with user ID (set on login, cleared on logout)
- Firebase Crashlytics: non-fatal error logging in all repositories (network errors)
- In-app update: flexible update prompt via Play Core when new version available (3-day cooldown)
- Dark mode toggle in Profile settings with persistent preference (follows system by default)
- Theme toggle label and icon change dynamically with active theme

### Changed
- Theme default from light-only to follow system (`AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM`)
- Dark mode resources: `values-night/colors.xml` and `values-night/themes.xml`
- `item_workshop_nearby.xml` redesigned with MaterialCardView, constraint layout, theme-aware colors
- Bottom sheet header: hardcoded `@color/white` replaced with `@color/surface_container_lowest`
- Workshop detail: hardcoded white bg and button tints replaced with theme-aware color resources
- `TambalTextField` style: hardcoded hex values replaced with color resources with night variants
- `BaseActivity`: applies saved night mode preference before `super.onCreate`
- `AuthPrefs`: theme storage changed from Boolean to Int (supports follow-system)

## [0.19.0] — 2026-05-10

### Added
- AdMob banner ads on MainActivity (home screen) and WorkshopListActivity
- App launcher icons for all densities
- `.opencode/commands/` with /brief, /build, /commit, /test commands

### Changed
- Primary color from orchid `#D672E1` to blue violet `#8A2BE2` with adjusted palette

## [0.18.0] — 2026-05-04

### Added
- Add a workshop directly from the Profile screen (spec 018)
- Image picker on the workshop submission form

## [0.17.0] — 2026-05-04

### Changed
- Data layer migrated to the real shared `tambal_ban` table (new schema with `source`,
  `verified`, `verified_at`, `user_id`, service-flag booleans, OSM provenance) — the app now
  shares one table with TambalBan Web

---

## [0.16.0] — 2026-05-01

### Changed
- Workshop detail UI: premium design refresh, Indonesian localization

## [0.15.0] — 2026-04-30

### Added
- Workshop list: infinite scroll, search, edge-to-edge support
- Nearby search refactored to a bounding-box query instead of an RPC

## [0.14.0] — 2026-04-27

### Changed
- Project structure modularized by feature packages (`auth/`, `workshop/`, `map/`, `core/`)

## [0.13.0] — 2026-04-27

### Added
- User registration (email/password) with MVVM and Supabase Auth

## [0.12.0] — 2026-04-20

### Added
- User profile screen with edit and share features
- Supabase user profile integration with storage (avatar) and camera support

## [0.11.0] — 2026-04-19

### Added
- Home screen hybrid search with skeleton loading (Shimmer) and refined bottom sheet

## [0.10.0] — 2026-04-13

### Added
- Modernized login UI with reusable Tambal components (TambalButton, TambalTextField)

## [0.9.0] — 2026-04-11

### Added
- "The Responsive Guardian" Material 3 design system (orchid palette, Plus Jakarta Sans)
