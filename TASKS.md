# Open work

Priorities are proposed for the next maintainer. A task here records evidence and acceptance criteria. It does not authorize publishing instruments, changing branches or promoting a release.

| Priority | Status and task | Acceptance criteria |
| --- | --- | --- |
| High | **Open** if the schedule issue recurs. Reproduce a deleted or disabled schedule still presenting a future prompt. | Record app version, SHA, zone, exact steps and whether the Today row is a prompt or saved history. Exercise Delete and Disable separately, including process restart and a pending notification. Future actionable prompts from the affected schedule disappear and saved sessions remain. Add a regression test if behavior differs from `b668101`. |
| High | **Unverified** real-device notifications and TalkBack. | Record device, Android version and tested SHA. Check notification permission, quiet hours, delete/disable, lock, reboot, time-zone change, idle delivery and exhaustion of the locked-device horizon. Walk through Today, the questionnaire, schedule editing and ABC with TalkBack, including emotion controls and navigation. Record reproducible issues individually. |
| High for any new bundled form | **Blocked** Wilhelm–Schoebi, digiBP and PANAS. | Obtain the exact cited language form and redistribution permission. Confirm anchors, scoring, missingness and cadence against the primary source and counterevidence. Produce known-answer and boundary tests, validate migration and update the catalog. Keep the corresponding gate closed until then. [Current instrument gates](https://github.com/amanfucci/mood-cairns/blob/17aa91b/docs/instruments.md) |
| Normal | **Open when requested** questionnaire cadence and English variants for local packs. | For each exact form, document recall window, validation protocol and timing evidence. Label a suggested frequency or morning/midday/evening slot as a product or personal preference when the source does not establish one. For a requested English variant, locate the exact English source and key before drafting or scheduling. Validate a local-only JSON pack against the current parser and known examples. Keep it outside Git. |
| Normal | **Open decision** for release promotion. | Ask the maintainer whether the feature line will stay separate or be promoted. Before release, verify supported signing and upgrade paths, CI provenance, and access to a current APK. Keep documentation updates independent of app-history merges. |
| Lower | **Known limitation** atomicity across the encrypted mood database and the legacy scheduling database. | Retain the documented limitation unless a scoped design addresses interruption between commits. If changed, show which recovery or fault-injection tests cover the interrupted restore paths. |

## Unresolved questions

- Does the reported Home behavior still reproduce on the latest feature build after Delete, or does the visible row represent a retained draft or submitted session? The historical question alone does not establish a current defect.
- Is there source evidence for the preferred schedule of a specific English form in the user’s intended population and purpose? If evidence is insufficient, report the gap. A questionnaire’s recall window alone cannot establish an ideal notification hour.
- Which local-only form, if any, does the maintainer want independently reviewed for bundling? The private import requests did not authorize publication.
