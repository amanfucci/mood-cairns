# ABC Journal

Open **ABC Journal → New ABC entry**. Write down what you remember and tap **Save**. You can save multiple entries per day and return to edit or delete them. A reflection can start with one field or emotion. Unsaved text stays in memory during the editing session.

- **A · Activating event** records what happened or what you noticed.
- **B · Belief or automatic thought** captures one thought to explore in your own words.
- **C · Consequences and emotions** distinguishes what you felt from what you did or wanted to do. Select several emotion labels if they fit and add your own wording.
- **Thought and emotion link** displays your thought next to the selected emotions. Write what the thought meant to you and how it might relate to the feelings you noticed.
- **Confutation** lets you record evidence for and against the thought and write a more balanced response.

## Design sources and limits

The ABC sequence follows the activating-event, belief, and consequence structure of the Western Australia Centre for Clinical Interventions thought diary. Beck’s worksheet and the NHS thought record separate automatic thoughts from emotions and prompt users to weigh evidence and consider alternatives. The journal uses original prompts adapted to short, self-guided entries. [Centre for Clinical Interventions thought diary](https://www.cci.health.wa.gov.au/-/media/CCI/Mental-Health-Professionals/Depression/Depression-Worksheets/Depression-Worksheet---09---Thought-Diary-Tri-fold.pdf) · [Beck Institute worksheet](https://beckinstitute.org/wp-content/uploads/2021/06/Thought-Record-Worksheet.pdf) · [NHS thought record](https://www.nhs.uk/every-mind-matters/mental-wellbeing-tips/self-help-cbt-techniques/thought-record/)

Recent research reviews affect labeling as a process of identifying emotions in words. The picker offers vocabulary and free text for simultaneous or ambiguous feelings. The side-by-side preview displays the user’s own account. The connection is a hypothesis for reflection, with no causal inference or scoring performed by the app. [The process of affect labeling](https://doi.org/10.1016/j.tics.2025.09.017)

A 2023 meta-analytic review addressed cognitive restructuring in psychotherapy. A 2024 randomized trial of a brief self-guided digital restructuring program for adolescents found no significant between-group improvements in internalizing symptoms. The ABC Journal has no measured clinical effectiveness. [Cognitive restructuring review](https://pubmed.ncbi.nlm.nih.gov/36913269/) · [Self-guided digital restructuring trial](https://pubmed.ncbi.nlm.nih.gov/39120779/)

## Storage and upgrade behavior

ABC entries use the existing SQLCipher mood database and app lock. The additive Room 9 → 10 migration creates a new table and leaves historical mood entries and questionnaires intact. The journal has no network access, automatic interpretation, notifications, or background monitoring.

**Settings → Encrypted backup and restore** includes ABC entries in full backup format v6. Restoring v6 replaces the ABC Journal with the backed-up entries. Restoring v1–v5 preserves local ABC entries. The separate daily Markdown journal keeps its own backup. Legacy mood history can still be exported with a full encrypted backup or the existing opt-in legacy CSV export.

Earlier manual mood entry, scale editing, charts, and legacy prompt scheduling have been removed. The shared daily journal, tags, questionnaire reminders, and backup tools remain available. Historical scales, recorded mood data, and legacy window metadata are retained for backup and migration compatibility. Old mood reminder broadcasts do not post notifications after upgrade.

## Verification

The Android test suite exercises ABC create, edit, discard, delete, activity recreation, encrypted backup round trips, and preservation on restoring a legacy backup. The same suite exercises questionnaire scheduling, notification deep links, and app lock behavior. The JVM suite covers emotion identity, validation, and serialization. The [APK workflow](../.github/workflows/android-apk.yml) builds the debug APK and runs the Android suite.
