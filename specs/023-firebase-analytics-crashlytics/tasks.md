# Tasks: Firebase Analytics & Crashlytics

> **Status 2027-01-02:** selesai.

## Phase 1: Dependency & Setup
- [x] T001 [P1] Add Firebase BoM + analytics + crashlytics dependencies to app/build.gradle.kts (core/network/...)
- [x] T002 [P1] Place google-services.json in app/ directory (manual step — provide to developer)
- [x] T003 [P1] Add firebase-crashlytics gradle plugin to root and app build.gradle.kts

## Phase 2: Core Analytics Utility
- [x] T004 [P1] Create AnalyticsHelper utility that wraps FirebaseAnalytics with screen_view and event logging methods (core/utils/AnalyticsHelper.kt)
- [x] T005 [P1] Create CrashlyticsHelper utility that wraps FirebaseCrashlytics with user ID management and non-fatal logging (core/utils/CrashlyticsHelper.kt)

## Phase 3: App Initialization
- [x] T006 [P1] Initialize FirebaseApp, AnalyticsHelper, CrashlyticsHelper in TambalBanApp.onCreate() (TambalBanApp.kt)
- [x] T007 [P1] Wire login/logout to set/clear Crashlytics user ID (authRepository/authPrefs integration)

## Phase 4: Screen Tracking
- [x] T008 [P1] Add screen_view event to BaseActivity.onCreate() so all activities auto-log (core/ui/BaseActivity.kt)
- [x] T009 [P2] Add screen_view event to SplashActivity, WorkshopDetailActivity, WorkshopListActivity, AddWorkshopActivity, LoginActivity, RegisterActivity, ProfileActivity, EditProfileActivity

## Phase 5: Event Tracking
- [x] T010 [P2] Log login, register, logout events where they occur
- [x] T011 [P2] Log workshop_submit event in AddWorkshopViewModel/Activity
- [x] T012 [P2] Log review_submit event in WorkshopDetailActivity
- [x] T013 [P2] Log call_workshop and navigate_to_workshop events
- [x] T014 [P2] Log search event in MainActivity/WorkshopListActivity
- [x] T015 [P2] Log dark_mode_toggle and share_app events

## Phase 6: Crashlytics Non-Fatal Logging
- [x] T016 [P2] Log network errors as non-fatal exceptions in WorkshopRepository
- [x] T017 [P2] Log network errors as non-fatal exceptions in AuthRepository, ProfileRepository, ReviewRepository

## Phase 7: Polish
- [x] T018 [P2] Update CHANGELOG.md
- [x] T019 [P1] Build verification: ./gradlew assembleDebug
