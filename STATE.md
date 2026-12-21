# Repository state

Verified against GitHub on 2026-12-03. The SHAs below identify the branch tips immediately before this documentation handoff. Use `git rev-parse HEAD` for the checkout’s current SHA.

The consolidation brings the offline questionnaire and ABC Journal implementation to `main`. The table records the historical baselines before consolidation.

| Branch | Pre-handoff SHA | Implementation |
| --- | --- | --- |
| [main](https://github.com/amanfucci/mood-cairns/tree/main) | `9f9e4394926f857ae907c32a0173a1889622bec2` | Default branch. Upstream-derived manual mood app, application ID `com.lcdcode.moodcairns`, version 1.3.0 (13). |
| [questionnaire-assessment](https://github.com/amanfucci/mood-cairns/tree/questionnaire-assessment) | `17aa91b5e4995c1385240856c48042128de95825` | Divergent app, application ID `io.github.amanfucci.moodcairns`, version 1.5.0-abc (15). |

## Mood Fieldnotes rebrand

The maintainer approved the name Mood Fieldnotes for the consolidated assessment fork. Its Android application ID remains `io.github.amanfucci.moodcairns`. Existing backup locations, formats and release links continue to apply. The new launcher uses an original notebook icon. Screenshots from the earlier fork and the upstream store listing remain historical. [Installation and compatibility](README.md#install-and-build)

**Verified locally.** Android Asset Packaging Tool 2.20-13193326 compiled `app/src/main/res`. Static checks compared the worktree to [the pre-rebrand base](https://github.com/amanfucci/mood-cairns/commit/d01d1cd73df3299ec87ea454020370d3f29d802f) and verified the Android manifest apart from its label, localized format placeholders, backup folder strings, and unchanged license and instrument-rights files. Full Gradle and connected verification await an Android SDK and emulator.

## Completed and verified on the feature line

| Commit | Work |
| --- | --- |
| [ef3688c](https://github.com/amanfucci/mood-cairns/commit/ef3688c) | Offline assessments, English ISS v2, signed debug APK workflow, schema migration, encrypted history and imports, schedules and analytics. |
| [b668101](https://github.com/amanfucci/mood-cairns/commit/b668101) | Schedule deletion archives the identity and cancels unfinished occurrences. Use Settings → edit schedule → Delete schedule. Disable it for a temporary pause. Saved sessions are retained and Today can still show session history. |
| [4ad5a90](https://github.com/amanfucci/mood-cairns/commit/4ad5a90) | ABC Journal tab, editable entries with emotions and confutation, migration and backup. Retired manual mood entry, scale editing, manual charts and legacy reminder UI, keeping legacy data and compatible export and restore. |
| [d84a9bf](https://github.com/amanfucci/mood-cairns/commit/d84a9bf) | Full backup v6 requires an explicit ABC section, including when empty. Older payload formats preserve local ABC entries. |
| [17aa91b](https://github.com/amanfucci/mood-cairns/commit/17aa91b) | README explains divergence and AI use and includes six real Android screenshots with sample data. |

**Build evidence.** The GitHub Actions run for `d84a9bf` completed both jobs successfully. The README records 596 JVM tests and five Android 14 emulator tests for that feature build. The documentation-only README commit added a separate successful sample-data capture walkthrough on an API 29 emulator. The historical audit includes earlier test counts from other revisions. Use the SHA of the relevant run when reporting results. [Feature CI run](https://github.com/amanfucci/mood-cairns/actions/runs/46525994279) · [Feature README](https://github.com/amanfucci/mood-cairns/blob/17aa91b/README.md)

**Catalog and private imports.** English ISS v2 is the only bundled questionnaire asset. Wilhelm–Schoebi, digiBP and PANAS have catalog or test coverage with evidence or rights gates. Separate experimental local work explored Wilhelm–Schoebi, digiBP, Kashdan–Steger diary measures, PHQ-9, MPHQ-9, SIDAS and a short English NPI variant. Those conversations and scratch files do not establish inclusion in the app, redistribution rights, clinical validation or a verified cadence. They are unnecessary to build the repository. [Catalog and sources](https://github.com/amanfucci/mood-cairns/blob/17aa91b/docs/instruments.md)

**Open and unverified.** Real-device reminder delivery and TalkBack are still unverified in project evidence. The alarm projection has a finite horizon, and legacy reminder storage and encrypted storage lack a cross-file atomicity guarantee. There is insufficient evidence here to list a current reproducible schedule-deletion defect. Use [TASKS.md](TASKS.md) for a reproduction and acceptance plan. [Technical audit](https://github.com/amanfucci/mood-cairns/blob/17aa91b/docs/implementation-audit.md)
