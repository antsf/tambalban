# Tasks: Add Workshop from Edit Profile

> **Status 2027-01-02:** selesai; pintu masuknya sekarang tombol Tambah di layar Tambal ban, bukan Edit profil.

**Branch**: `018-add-workshop` | **Input**: `specs/018-add-workshop/spec.md`

## Phase 1: Activity + ViewModel Setup

- [x] T001 [P] Create `app/src/main/java/com/tambal_ban/auth/ui/AddWorkshopActivity.kt` extending BaseActivity with ViewBinding (ActivityAddWorkshopBinding), inflate activity_add_workshop.xml, setup toolbar
- [x] T002 Create `app/src/main/java/com/tambal_ban/auth/viewmodel/AddWorkshopFormState.kt` data class with form fields (name, address, city, phone, province, openingHours, lat, lon, selectedImageUri, isLoadingLocation, locationError)
- [x] T003 [P] Update `app/src/main/java/com/tambal_ban/auth/viewmodel/ProfileViewModel.kt`: add submitWorkshop() method, fetchCurrentLocation(), updateFormField(); track form state + submission result via LiveData

## Phase 2: Form Wiring + Location

- [x] T004 [P] Wire Activity form fields to observe ViewModel formState LiveData; on text change call updateFormField()
- [x] T005 [P] Implement form field validation in ViewModel: required checks, phone format, lat/lon range; expose errors via LiveData
- [x] T006 Wire "Current Location" button click: call viewModel.fetchCurrentLocation(), show loading state, update lat/lon fields on success, show toast on error
- [x] T007 Implement ViewModel.fetchCurrentLocation(): call LocationService.getLastKnownLocation(), fallback to Jakarta default on error

## Phase 3: Image + Submit

- [x] T008 [P] Register ActivityResultLauncher for GetContent (photo picker); store Uri in ViewModel, show preview in ivPhotoPreview
- [x] T009 Wire submit button: validate form, call viewModel.submitWorkshop(formState), disable button during loading
- [x] T010 Implement ViewModel.submitWorkshop(): create WorkshopSubmission, call WorkshopRepository.addWorkshop(), update submissionResult LiveData

## Phase 4: Success Flow + Integration

- [x] T011 Wire success callback: observe submissionResult, show Snackbar "Terkirim, sedang ditinjau admin", finish() after 2s
- [x] T012 Wire error handling: observe failure, show Toast, keep form visible for retry
- [x] T013 [P] Update `app/src/main/java/com/tambal_ban/auth/ui/EditProfileActivity.kt`: add "Tambah Tambal Ban" button/menu, launch Intent to AddWorkshopActivity
- [x] T014 [P] Update `app/src/main/res/layout/activity_edit_profile.xml`: add button/menu item if needed

## Phase 5: Verify

- [x] T015 Run `./gradlew compileDebugKotlin`; verify zero errors
- [x] T016 Run `./gradlew assembleDebug`; verify APK builds
- [x] T017 Update `CHANGELOG.md`: document "Add Workshop from Edit Profile" feature
- [x] T018 Manual E2E test: tap menu → form opens → fill fields → submit → snackbar → back to Edit Profile

**MVP Scope**: All tasks (Phases 1-5)  
**Time**: 3-4 hours (single dev)
