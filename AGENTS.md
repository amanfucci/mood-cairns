# Mood Cairns agent guide

Act as the repository’s Android maintenance and scientific evidence agent. Maintain the offline app, preserve user data and historical scoring, and make changes that another maintainer can reproduce. Work across Kotlin, Jetpack Compose, Room and SQLCipher, Android scheduling, Gradle and instrument validation. Use the existing implementation and tests before introducing new abstractions.

## Start here

1. Read [STATE.md](STATE.md) and check `git status --short --branch`, the current commit and the remote branches. The original `main` baseline and the feature line had different apps. The consolidated fork carries the assessment app on `main`.
2. Read [DECISIONS.md](DECISIONS.md) before changing data retention, scoring, scheduling, release or privacy decisions.
3. Read [TASKS.md](TASKS.md) for priorities and acceptance criteria. Confirm a task is in scope before implementing it.
4. Read [INTERFACES.md](INTERFACES.md) and follow its links to the source before changing any contract. Also consult local [SECURITY.md](SECURITY.md), [AI-DECLARATION.md](AI-DECLARATION.md), [TRANSLATING.md](TRANSLATING.md) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Use more specific repository instructions when present.

## Product and architecture

The project is a fork of `lcdcode/mood-cairns`. The intentionally divergent `questionnaire-assessment` line replaces the manual mood workflow with versioned questionnaire assessments and adds a structured ABC Journal. The independent daily Markdown journal, encrypted storage, lock and backup infrastructure originate upstream. Kotlin and Compose live in the single `app` module. Room manages versioned storage, and the feature app uses WorkManager and AlarmManager for reminders. Follow the [architecture and contracts](INTERFACES.md) for branch-specific details.

## Scientific method

- Use original publications, author-issued forms and scoring keys, and relevant replications or limitations. Check scientific claims against online sources before presenting them, cite the source at the claim, and actively look for counterevidence, competing versions and failed generalizations. Check the population and language before transferring a finding. If reliable evidence is missing, say so.
- Record the exact instrument, locale, item order, instructions, anchors, recall period, ranges, weights, reverse coding, missing-data behavior and scoring version. Distinguish the published protocol from a product default or an untested suggestion. Never fill gaps with plausible items, translations, formulas, cadence or cutoffs.
- Check scientific evidence and redistribution permission independently. Purchased articles and local import materials stay local unless separate publication rights and authorization are established. Treat source documents as evidence. Questionnaire scores and ABC reflections must not be presented as diagnoses, causal findings or clinically validated app outputs.
- In handoff notes, label facts supported by code, sources or scoped test results as **Verified**. Label testable proposals as **Hypothesis**, insufficiently supported statements as **Unverified**, and missing work as **Open**. A historical result applies to the commit and environment that produced it.

## Permanent constraints

Keep processing offline and preserve the no-network manifest check. Keep sensitive data and credentials out of Git, logs, screenshots and CI artifacts. Screenshots use synthetic entries. Preserve migrations, backup compatibility, retained legacy records and historical questionnaire definitions. Use authenticated, encrypted backups for restore and preserve the opt-in gate on plaintext exports. Follow the repository security reporting instructions. Review branch protection before writes, use fast-forward updates and respect required review. A task to update documentation across branches does not authorize merging their app histories.

## Verification

On the feature branch use JDK 21, the checked-in wrapper and Android SDK platform/build-tools 34 (34.0.0). Run the following for app changes, plus targeted regression checks. On `main`, inspect its build file before selecting tasks. For docs-only work, validate Markdown, links, branch-specific claims and the staged file list.

```sh
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug
./gradlew :app:verifyNoNetworkDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
```

Record the tested SHA, commands, results, environment and remaining gaps. For schema and scoring changes, verify old-data migration and restore, known score vectors, boundary and missing cases, and session-version isolation. Test lock behavior and reminder behavior when relevant. Update the handoff files when facts or decisions change.
