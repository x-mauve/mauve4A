# Readable mauve version names

## Intent

Users should see the version as a product name ("Mauve 0.4 Developer Preview 1")
instead of a technical tag (`0.4.0-preview.1`). The raw string stays one tap away
for bug reports, and a setting brings back the old look everywhere.

## Goals

- Render `X.Y.Z[-preview|rc.N]` as a display name:

  | Input             | Output                            |
  |-------------------|-----------------------------------|
  | `0.4.1`           | Mauve 0.4.1                       |
  | `0.4.0`           | Mauve 0.4                         |
  | `1.0.0`           | Mauve 1.0                         |
  | `0.4.0-preview.1` | Mauve 0.4 Developer Preview 1     |
  | `0.6.0-rc.2`      | Mauve 0.6 Release Candidate 2     |
  | `0.4.2-preview.1` | Mauve 0.4.2 Developer Preview 1   |
  | unparseable       | Mauve <raw string>                |

  A patch of 0 is always dropped. Strings are English only, hardcoded.
- About header and updater sheet: the "mauve" title and the version line become one
  bold line with the rendered name. Tapping it copies the old string
  (`0.5.0 (10166) · abc1234`) to the clipboard and shows a `Toast` with it.
- "Update available" dialog subtitle: `<rendered remote version> · <size>`. If the
  remote version can't be parsed, fall back to the release name as today.
- Other settings: a new "Appearance" group before Experimental with an
  "Enable legacy version render" switch (default off, stored in `GeneralConfig`).
  When on, all three places look exactly as before; tap-to-copy still works.

## Non-goals

- No change to version scheme, tags, `MAUVE_VERSION_NAME`, `BUILD_VERSION_STRING`
  or version ordering.
- Crash logs and plugin logs keep the raw version.
- No translations for the new strings.

## Approaches

1. **Chosen:** a pure-Java `app.exteraless.updater.MauveVersion` that parses,
   compares and renders; `GitHubUpdater` drops its private parser and uses it.
   Unit-testable on the JVM.
2. A Gradle `buildConfigField` with a precomputed display name: rejected, the
   update dialog must render remote versions at runtime.
3. A render helper on top of the existing private parser in `GitHubUpdater`:
   rejected, two parsers and Android-bound, hard to test.

## Constraints

- Atomic commits, each APK-affecting commit bumps `MAUVE_VERSION_CODE` by one.
- CHANGELOG entry under `[Unreleased]`.

## Left to the builder

- Exact layout tweaks so the merged title line matches existing typography.
