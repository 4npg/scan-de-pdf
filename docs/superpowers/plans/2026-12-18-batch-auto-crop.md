# Batch Auto Crop Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Automatically finish crop detection for a whole selection before showing the A4 preview.

**Architecture:** Reuse the current edge detector with a retry near a detected outline and an independent lower-contrast retry. Run retries on the import worker before saving the draft.

**Tech Stack:** Android, Java 17, Gradle.

**Spec:** `docs/superpowers/specs/2026-12-18-batch-auto-crop-design.md`

## Global Constraints

Xử lý offline tối đa 20 ảnh mỗi bộ, một ảnh mỗi trang A4. Một khung gợi ý cần bằng chứng ở cả bốn cạnh của ảnh đích.

## Review Focus

Trang đầu mép mờ, ảnh khác vị trí, thiếu một mép, khung in bên trong trang, ảnh đơn không có gợi ý.

- [x] Add `checkCropRetry` to `checks/CoreChecks.java` for a weak-contrast page displaced from its guide, a single image, and a missing edge with a guide. Also check a guide aligned with a printed frame.
- [x] Implement `PageGeometry.retry(int[], int, int, List<float[]>)` and reuse normal line fitting and side validation. Have `PageImages.retryCrop(File, List<float[]>)` recompute blur on a recovered crop only.
- [x] Finish retries in `MainActivity.importPages` after first-pass analysis and before committing the draft. Leave first-pass crops and unrelated draft pages alone.
- [x] Set version 1.5, run core checks, lint and debug build, then verify the signed APK.
