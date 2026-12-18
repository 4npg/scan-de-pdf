# Auto Paper Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Automatically crop and straighten wide-angle document photos and improve text readability.

**Architecture:** Extend the shared Java detector and image enhancer. Surface uncertain crop and blur in the existing A4 preview.

**Tech Stack:** Android, Java 17, Gradle.

**Spec:** `docs/superpowers/specs/2026-12-18-auto-paper-design.md`

## Global Constraints

Tối đa 20 ảnh mỗi bộ, một ảnh mỗi trang A4, xử lý offline.

## Review Focus

Small off-center paper, rotated and shaded paper, missing edges, printed borders, and blurry text with a clean control image.

- [x] Add regression cases in `checks/CoreChecks.java` for compact page geometry and the blur metric. Retain the existing crop, enhancement and A4 checks.
- [x] Extend `PageGeometry.detect` and `PageImages` to scan the wider frame and reuse the perspective transform. Update `ImageEnhancer` for a bounded sharpen pass and blur check.
- [x] Persist the blur result in `Draft.Page` and surface warnings in `MainActivity` and `PageEditor`. Draft records without quality metadata load with the blur warning disabled.
- [x] Increment the APK version, run `:app:coreChecks :app:lintDebug :app:assembleDebug`, and verify the APK signature.
