# Scan đề PDF Implementation Plan

> **For agentic workers:** Use superpowers:executing-plans. Steps use checkbox syntax.

**Goal:** Build an offline Android app that combines 1–20 camera or imported images into one ordered PDF.

**Architecture:** One Activity manages a persistent private draft. Native camera and document picker supply images. A tested page detector proposes editable corners, and a streaming PDF writer uses one corrected JPEG at a time.

**Tech stack:** Java 17, Android SDK 35, min SDK 28, Gradle 8.9, AGP 8.7.3.

**Spec:** `docs/android-scan-to-pdf-design.md` from the project root.

## Global constraints

- Preserve color, original files, page order and edits.
- One image per PDF page, 1–20 pages and offline processing.
- Target about 15 seconds for 20 images, measured on physical Android hardware.

## Review focus

- Detection should fall back on weak edges and reject crossed corners.
- EXIF rotation, unreadable imports, and a batch larger than remaining capacity need explicit handling.
- Camera cancellation, repeated shots and a denied camera permission leave the existing draft intact.
- File write failure leaves the draft intact and allows retry.
- Final PDF contains ordered images, correct dimensions and one page per accepted input.

## Implementation

- [x] Write JVM regression checks for `PageGeometry.detect`, `PageGeometry.valid` and `PdfWriter.write`; observe failures before implementing.
- [x] Implement the detector, validated normalized corners and bounded-memory PDF writer. Rerun JVM checks, including 20 pages and failure propagation.
- [x] Implement native capture, batch import, draft recovery, corner editor, zoom, reorder and replacement in the Android app.
- [x] Wire PDF preview, share and Android document save to a complete temporary PDF. Build debug APK, lint, test and inspect the APK manifest. Run device tests where available.

## Execution record

- User approved immediate execution after design review. The parent workspace is not a Git repository, so implementation lives in its own directory.
- JVM checks first failed because the core implementation was absent. The skewed-page fixture then caught excessive edge padding. The final fixtures pass at 1, 15 and 20 PDF pages. pypdf parsed the 20-page PDF in strict mode and PyMuPDF rendered every page with the expected colors and order.
- Android SDK tooling verified the generated debug signature, launcher and API floor. ADB found no connected Android device.
- Independent review found a draft lifecycle race, premature deletion of capture files, an unchecked draft replacement, an incomplete SAF output on write failure and a printed-border false positive. The fixes guard inactive import callbacks, retain capture staging for retry, sync and atomically replace draft metadata, clean up a failed destination when supported and require sustained edge contrast. The printed-border regression failed before the fix and passed afterward.
- Final Gradle run: `:app:assembleDebug :app:coreChecks :app:lintDebug` succeeded. Device checks and the 20-page timing target remain unverified.
