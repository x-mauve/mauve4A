# Mauve Keyring 9: Finish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keyring is ready to be reviewed as a whole: it works in a release build, it is described, and everything that was left open is listed.

**Architecture:** No new behavior. What this stage finds is fixed in small commits.

**Tech Stack:** R8, pytest, JUnit 4.

**Spec:** both files, from the first line to the last.

**Look:** every board of the pages "v1".

**Before:** `…-8-chat.md`. **Next:** the review of the whole branch.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`.

## Review Focus

- An update over a build without Keyring: the tabs, the settings and Aether are as before. (Task 2)
- A release build: nothing is missing after R8. (Task 2)
- A settings export and an Orbit backup made with phrases saved. (Task 2)

---

### Task 1: Words

**Files:**
- Modify: `CHANGELOG.md`, `README.md` if it lists the services, `docs/superpowers/specs/2026-12-28-mauve-keyring-design.md`

- [ ] **Step 1: Changelog,** `[Unreleased]`, Added: what Keyring does, where it is, how it is protected, that plugins could get a phrase, and that it needs an Aether that sends the marks.
- [ ] **Step 2: The spec** says what was built. Correct each line that turned out otherwise, and "Not verified yet".
- [ ] **Step 3: Commit** `Describe Mauve Keyring in the changelog`

### Task 2: The release build and the backups

- [ ] **Step 1: Build** `./gradlew :TMessagesProj:assembleRelease -x :TMessagesProj:uploadCrashlyticsMappingFileRelease`: without `-x` the mapping file is sent to Firebase. Without the release keystore, build what can be built and say so in the report.
- [ ] **Step 2: On a device** go once through saving, showing, entering and a master password in that build.
- [ ] **Step 3: Export the settings** and save them to Orbit with a phrase saved. Expected: nothing of Keyring in the file except `OEAppearanceKeyringTab`. The import of an older file drops the pick of the tab.
- [ ] **Step 4: Update** over the last build without Keyring. Expected: the bar is as before.

### Task 3: All checks

- [ ] **Step 1: Run** `--tests 'app.exteraless.*'` and all of `tests/`. Expected: PASS.
- [ ] **Step 2: Borders:** `grep -rn "app.exteraless.keyring" TMessagesProj/src/main/java/app/exteraless/aether TMessagesProj/src/main/java/app/exteraless/orbit`. Expected: no output. No unused string, drawable or class of Keyring; nothing of the pages "Позже".
- [ ] **Step 3: Each screen next to its board** once more, light and dark, English and Russian, with TalkBack on.
- [ ] **Step 4: The list for the owner:** fingerprint, Android 7 to 10, a real phone with a slow processor, and everything the reports of stages 1 to 8 left open. It goes into the report, not into the repository.
- [ ] **Step 5: Commit** what was fixed, each fix by itself.
