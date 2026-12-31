# Media viewer Other panel: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans.

**Goal:** short media viewer menu with the rest under Other.
**Spec:** docs/superpowers/specs/2026-12-31-media-viewer-other-menu-design.md
**Architecture:** all actions are added to the menu as before. Right before the
menu opens, item views are moved between the main list and a swipe-back panel.
`popupLayout.findViewWithTag` searches both, so show/hide calls keep working.

## Global constraints

Atomic commits; each APK change bumps `MAUVE_VERSION_CODE` by one; CHANGELOG
`[Unreleased]`; no subagents.

## Review focus

- Every item in Other (icon must not disappear).
- A single item left for Other.
- A tall Other panel in landscape scrolls.
- Reopening after swiping to other media (items move back in order, full alpha).
- A disabled PiP item stays dimmed after moving.

## Task 1: viewer

- `app/exteraless/media/MediaViewerMenu.java`: `enum Action { titleRes, iconRes,
  ConfigItem config }`, `static boolean[] overflow(boolean[] visible, boolean[] main)`.
- `NaConfig.kt`: a key per action; defaults true only for the five.
- Test `MediaViewerMenuTest`: unpicked visible goes to Other; a single one stays;
  hidden unpicked goes to Other without counting.
- `PhotoViewer.java`: always add all actions; Other panel; redistribute in
  `onShowSubMenu`.
- `ActionBarMenuItem.checkHideMenuItem`: count the panel's items.
- `PeerStoriesView.java`: drop the two config conditions.

## Task 2: settings

- `OpenExteraChatsActivity`, `NekoChatSettingsActivity`: build rows, counter and
  toggle-all from `MediaViewerMenu.Action.values()`.
