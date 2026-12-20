# DermaX – Prompt 1: audit, real face analysis, database, result screen

> **Read this first (honesty box)**
> * I could NOT build the Android app or run it on a phone here (no Android SDK). The **analysis core** was compiled
>   and its **17 unit tests were really executed (all passed)** — but only on *synthetic* images.
> * The Android parts (ML Kit, fragments, Room, layouts) are written carefully but **not compiled by me**. Expect to fix a
>   small compile error or two on first sync — send me the error text and I will fix it.
> * The thresholds (what counts as Low / Mild / Moderate / High) are **provisional**. They are NOT calibrated on real faces
>   or clinical data. Section 6 shows how to calibrate them with your own photos.
> * The analysis is **classic image processing + ML Kit face detection**. It is **not** a trained skin-AI model and the app says so.

---

## 1. Audit of your project (what I actually read)

The ZIP contains only the `src/` folder. **I did not receive `build.gradle.kts` / `libs.versions.toml`**, so I could not check your
dependencies or `minSdk`. Please send them (section 7).

| Area | Finding |
|---|---|
| Product scan (ML Kit OCR, LabelParser, ProductRepository, duplicates, ingredient links) | Looks complete and well structured. **Not touched.** |
| Room | Version 4, migrations 1→2→3→4 present, no destructive migration. Good. |
| `SkinScan` entity / DAO | Existed with numbers but nothing real wrote to it except **demo rows** (`isSample = 1`, userId 1). |
| `ScanFragment` | **Fake analysis confirmed**: `startDemoAnalysis()` waits 2.5 s then navigates. The photo is never examined. |
| `ScanResultFragment` + layout | **100 % hard-coded** (86 % health, 78 % hydration, "2 mild dark spots", fixed zone markers). |
| `ai/SkinAnalyzer.kt` | Empty placeholder class (`// MEMBER 3`). Not used. |
| "AI Powered" label on the scan preview, and "Scanning … hydration" text | Misleading for what the app can measure. **Changed.** |
| **Profile (important)** | You said skin type / concerns / goals / sensitivities / age group are saved. **No screen in the ZIP writes them.** `ProfileSetupFragment` saves name, email, age, location; `BudgetFragment` saves budget + local/international. The only values for `skinType`, `concerns`, `sensitivities`, `ageGroup` come from the **demo user row** inserted in `SampleData`. The result-screen concern chips were decoration (never saved). I made those chips save to `Users.concerns`. Skin type, goals, sensitivities, age group still have **no editing screen**. |
| **"Current user"** | Every screen uses `userDao().getCurrent()` = lowest user id. On a fresh install the **Demo User (id 1) is created first, and profile setup just renames it**. So the real user inherits the demo's sample scans/products. I did not change this (it would alter your data). My code only reads **real** scans (`isSample = 0`), so demo scans never mix in. |
| `Users.location` text field | Exists and is required in profile setup. It is just text (no GPS), so I left it. You said "no location features" — you may want to remove it later. |
| Rescan screen | Buttons still say "Camera will be added later". Not part of this step. |
| Home / Progress | Still static. They can now read real data through `SkinAnalysisRepository` (next step). |
| Weather / UV / Maps / GPS | None found. None added. |

## 2. Technical approach (and why)

**Pipeline:** photo → size check → **ML Kit face detection** (count faces, head angle, outline) → face checks →
**skin mask** (face outline minus eyes, brows, lips, edge band) → photo checks (brightness, glare, sharpness, skin area) →
**measurements** → Room → result screen.

| Option from your brief | Decision |
|---|---|
| A. ML Kit Face Detection | **Used**, only for: is there one usable face, how is it turned, where is the outline. It does **not** analyse skin and is not presented as AI skin analysis. Bundled model (works offline). |
| B. Computer vision | **Used, in plain Kotlin** (no OpenCV → no extra dependency, no ~10+ MB library). Everything needed (colour conversion, local contrast, blob finding) is simple maths. |
| C. Pretrained model (SkinLens etc.) | **Not integrated.** My web search did not find an authoritative SkinLens license page, so I cannot confirm its terms; and from your own earlier tests it has no clear-skin class, unreliable output, and expects close-up crops rather than whole faces. Other public models I saw have modest published scores (one acne detector reports mAP50 ≈ 0.47) and unclear training-data terms. A model is only worth adding if you can **validate it on your own photos**. It can be added later behind the same `SkinAnalysisEngine`. |

**What is measured** (all "estimates", all explained on screen):

| Feature | How | Honest limits shown to user |
|---|---|---|
| Acne-like red spots | small, round, locally redder spots (counted) | cannot tell acne from other marks; cannot separate blackheads/whiteheads/comedones |
| Redness | % of skin redder than your own median tone | lighting / flushing / make-up |
| Dark spots | small, round, locally darker spots (counted) | moles, freckles, shadows, stubble |
| Uneven tone | colour variation between 32 px blocks, lighting gradient removed first | strong lighting |
| Texture | fine-detail roughness | depends on sharpness / noise / filters |
| Visible pores | tiny dark dots — **only if the photo is very sharp and close**, otherwise "Not analyzed" | rough estimate |
| Oiliness, under-eye | **Not analyzed** (always) — lighting-dependent | stated on screen |
| Hydration, skin type, "skin health %" | **Not measured. Stored as 0 / empty. Never shown.** | stated on screen |

Levels are Low / Mild / Moderate / High. The 0-100 "index" is only a scale for comparing **your own** scans over time; it is not a probability and not a clinical score. No accuracy % is shown anywhere.

## 3. Files (copy the `src` folder from the ZIP over your project's `src`)

**New**
* `src/main/java/com/example/dermax/ai/skin/` : `SkinModels.kt`, `SkinAnalysisConfig.kt`, `FaceMask.kt`, `SkinPixelAnalyzer.kt`, `SkinImageQualityChecker.kt`, `SkinAdvice.kt`, `SkinImageLoader.kt`, `FaceDetectionManager.kt`, `SkinAnalysisEngine.kt`
* `src/main/java/com/example/dermax/data/repository/` : `SkinAnalysisRepository.kt`, `SkinResultJson.kt`, `ScanImageStore.kt`
* `src/main/java/com/example/dermax/ui/scan/SkinAnalysisViewModel.kt`
* `src/main/res/layout/item_metric_row.xml`
* `src/test/java/com/example/dermax/ai/skin/SkinPixelAnalyzerTest.kt`

**Replaced (complete files)**
* `data/entity/SkinScan.kt` (5 new columns), `data/dao/SkinScanDao.kt` (new queries), `data/Migrations.kt` (+`MIGRATION_4_5`), `data/AppDatabase.kt` (version 5)
* `ui/scan/ScanFragment.kt`, `ui/scan/ScanResultFragment.kt`
* `res/layout/fragment_scan.xml`, `res/layout/fragment_scan_result.xml`

`nav_graph.xml`, `AndroidManifest.xml`, product scanning, profile, budget: **unchanged**. No new permission is needed (the camera opens through the camera app, as before).

### Database (version 4 → 5, no data lost)
Adds to `SkinScans`: `createdAt`, `status` (COMPLETED / PARTIAL / LEGACY), `analysisVersion`, `imageSource` (CAMERA / GALLERY), `metricsJson` (full result incl. which features were "not analyzed"). Photos are saved as files in `filesDir/scan_images/` and only the path is stored. Every scan is a **new row**; nothing is overwritten. Rejected photos are **not** saved. I ran the exact migration SQL on a SQLite database with old rows: old rows kept, new columns defaulted, two same-day scans stayed separate. (Room's own schema check only happens on a device.)

## 4. Setup steps

1. Close Android Studio. Copy the `src` folder from this ZIP over `F:\Projects\Dermax Project\Dermax\app\src` (merge, allow overwrite). *(If your module is not called `app`, use that module's `src`.)*
2. Open `app/build.gradle.kts` → `dependencies { ... }` and add **one** line (next to your ML Kit text-recognition line):
   ```kotlin
   implementation("com.google.mlkit:face-detection:16.1.7")
   ```
   If you use `libs.versions.toml`, tell me and I will give the catalog form. If `by viewModels()` or `repeatOnLifecycle` shows red, also add
   `implementation("androidx.fragment:fragment-ktx:1.8.5")` and `implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")`.
3. **File → Sync Project with Gradle Files**. Wait for "BUILD SUCCESSFUL".
4. **Build → Rebuild Project**. Fix any red error and send me the text if you cannot.
5. Run on a phone/emulator. **Do NOT uninstall the old app first** — this lets you test the 4→5 migration on your existing data.

## 5. How to test

### A. Unit tests on your PC (no phone) — I ran these, 17/17 passed
Project panel → `app/src/test/java/.../ai/skin/SkinPixelAnalyzerTest.kt` → right-click → **Run**. They check: spot counting, red vs dark separation, redness patch, lighting gradient not counted as uneven tone, noise raises texture, pores/oiliness/under-eye "not analyzed", every reject reason, advice wording. *(These prove the maths on synthetic images only, not accuracy on real faces.)*

### B. Database migration (first run on your existing install)
1. App opens normally (no crash). If it crashes with "Migration didn't properly handle SkinScans", send me the Logcat text.
2. **View → Tool Windows → App Inspection → Database Inspector** → `dermax.db` → `SkinScans`. You should see the 2 old demo rows (`isSample = 1`, `status = LEGACY`) plus the new columns.

### C. Photo tests (do each, tick the result)
Open **Face Scan** (centre button). Use **Upload photo** (gallery) and **Capture scan** (camera).

| # | Photo | Expected |
|---|---|---|
| 1 | Clear, front-facing, daylight, face fills ≥ 1/3 of width, no glasses, hair away | Result screen with **your photo**, real levels, "Not analyzed" card (oiliness, under-eye, maybe pores) |
| 2 | No face (wall, object, pet) | Message "No face was detected…"; **no row added** |
| 3 | Blurry (out of focus / motion) | "The photo is blurry…" — if it is accepted, copy the `DermaXSkin` Logcat line to me so we tune `MIN_SHARPNESS` |
| 4 | Dark room | "The photo is too dark…" |
| 5 | Face cut by the photo edge, or very small in the frame | "Part of your face is outside…" or "…too small…" |
| 6 | Face turned sideways | "Your face is turned or tilted too much…" |
| 7 | Group photo | "More than one face was found…" |
| 8 | Gallery image | Works like #1 (source shown as "gallery photo") |
| 9 | Camera image | Works like #1 ("camera photo") |
| 10 | After a good scan, Database Inspector → run `SELECT id,date,status,imageSource,analysisVersion,imagePath,acne,redness,pigmentation,darkSpotCount,texture,isSample FROM SkinScans ORDER BY id DESC` | New row with `isSample = 0`, `status` COMPLETED/PARTIAL, `analysisVersion = dermax-heuristic-1.0`, a real `imagePath` |
| 11 | Close the app completely, reopen, Face Scan → **View last saved scan** | Same result, read from Room |
| 12 | Do 3 scans (also 2 on the same day) | 3 new rows, older rows still there, "View last saved scan" shows the newest |
| 13 | On the result screen toggle concern chips, reopen the screen | Chips stay as you left them; the "Suggested next steps" text changes; `Users.concerns` updated in the DB |

Also check by eye: **no hydration, no "skin health %", no accuracy %**, the disclaimer text is shown, and the demo rows are never displayed as your result.

### D. Logcat (for calibration)
Logcat filter: `DermaXSkin`. Every scan prints `QUALITY …` and one `METRIC …` line per feature (raw value, level, index). Use these to judge whether the levels feel right on your own test photos, then change **only** `SkinAnalysisConfig.kt`.

## 6. Known limitations (be upfront about them in your report)
* Thresholds are provisional; not clinically validated; accuracy on real faces is **untested** — a scientific claim needs a labelled set of real photos and a comparison with a dermatologist's rating.
* Beards, hair over the forehead, glasses, make-up, strong coloured light and beauty-filter photos can distort results.
* Detection cannot tell acne from other red marks, or moles from other dark marks; it counts candidates only.
* ML Kit contours cover one face; group photos are rejected rather than analysed.
* Skin-tone fairness is untested: the measurements are relative to each person's own skin, which helps, but **test with a range of skin tones** before claiming it works for everyone.
* Not done yet (next steps): Home/Progress/Rescan reading real scans, routine generator using the scan, assistant using the scan, screens to save skin type / sensitivities / goals.

## 7. What I need from you next
1. `app/build.gradle.kts` (and `gradle/libs.versions.toml` if present) → so I can check dependencies and `minSdk`.
2. Any compile error text from step 4.
3. Logcat `DermaXSkin` lines from tests #1, #3, #4 (so we can calibrate with real numbers).
