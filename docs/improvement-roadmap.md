# Steady Gym improvement priorities

Prepared 25 November 2026 · Baseline: version 1.1.0 · Status: Now features implemented in 1.2; remaining backlog proposed

Implementation update: priorities 1–7 are included in [version 1.2](release-1.2.md). Physical-device checks for priority 3 and device-specific timer behavior remain pending. The original scoring and estimates below are retained as the planning baseline.

Performance update (priority 18, partly addressed): saving a set used to perform four full history reads and now performs one, plus single-row lookups. On an API 35 emulator with a synthetic history this took a save from about 0.35 s to 0.08 s at 50 sessions and from about 3.0 s to 0.7 s at 1,000 sessions (25,000 sets). A full refresh still loads every session and set, which remains the main cost at large histories, so lazy loading of session plan snapshots or pagination is still open. These figures come from one emulator on a development machine, not a phone.

Prioritize making each gym visit easier and protecting the records accumulated during it. The next small release should improve backup visibility, set entry, phone usability and access to preferred technique guides. Follow it with reliable rest alerts, flexible session editing and clearer plan imports. Keep food tracking for a separate future phase.

These priorities assume one person using a representative Android phone, weights in kg, local storage, APK updates and a preference for a simple interface. Value scores are product judgments based on those requirements and the current implementation, not measured usage data. This file proposes changes; it does not change the application.

## What already exists

Version 1.1 already provides day editing and swapping, an 883-entry offline catalogue, aliases, personal/scheduled/previously performed views, custom exercise creation, machine photos and setup notes, per-machine history, automatic weight/reps prefilling, an on-screen rest countdown, set editing/deletion, plan import/export and photo-inclusive backups. Active sessions retain their original plan snapshots.

The suggestions below extend those features. In particular, a new generic exercise list, basic timer, basic backup or basic day editor would duplicate existing functionality.

## How to read the scores

| Score | User value | Implementation effort |
| --- | --- | --- |
| 1 | Rare convenience | Up to 1 engineering day |
| 2 | Occasional improvement | 2–3 engineering days |
| 3 | Useful recurring improvement | 4–7 engineering days |
| 4 | Major benefit in normal use | 8–15 engineering days |
| 5 | Essential to the core experience or protecting records | More than 15 engineering days; split before committing |

Effort includes design, implementation, migration where needed and verification by one developer familiar with this codebase. It excludes waiting for user feedback or acquiring external content. Estimates apply to the limited scope described here; they are directional rather than delivery promises. Timer behavior, identity migration and content review carry the most uncertainty.

**Value/effort = value score divided by effort score.** It is a rough comparison of ordinal scores, not financial ROI. Higher is better. Priority first considers the release band, then this ratio, with dependencies and impact breaking ties. A cheaper later convenience therefore need not precede a core workflow improvement. “Now” means proposed next work, not an existing defect or an approved implementation commitment.

## Prioritized backlog

| Rank | Release band | Improvement and smallest useful scope | Value | Effort | V/E | Why this position |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | Now | **Backup status and reminders.** Show last successful export and an optional in-app reminder after a chosen number of sessions. Explain plan export versus full backup. | 5 | 2 | 2.50 | Local records and photos become increasingly valuable; existing backups depend on remembering to export. |
| 2 | Now | **Faster set entry.** Configurable kg/reps step buttons, a clear next-set number, an explicit repeat-last-set action and immediate undo. Keep existing prefilling. | 5 | 2 | 2.50 | Benefits almost every working set and reduces keyboard use. |
| 3 | Now | **physical-device usability and accessibility pass.** Check large text, keyboard overlap, reachability, screen-reader labels, camera/pickers and interruption recovery on the actual phone; fix observed problems. | 4 | 2 | 2.00 | Emulator verification exists; actual-device behavior and gym usability still need validation. |
| 4 | Now | **Personal technique guides.** Pin an HTTPS demonstration link and personal cues to an exercise; show an easy-to-find setup checklist. Preserve supplied instructions separately. | 4 | 2 | 2.00 | Helps a returning gym user avoid repeating searches; most catalogue entries currently offer search rather than curated direct videos. |
| 5 | Now | **Rest timer that survives leaving the exercise.** Session-level timer, persistent expiry, optional completion vibration/notification and quick adjustment. | 5 | 3 | 1.67 | The current timer is screen state with no background completion alert; switching to a video is a common workflow. |
| 6 | Now | **Change this session only.** Add, replace, reorder or skip exercises for the current visit, with an explicit choice to leave the weekly routine unchanged. Support reopening an accidentally finished session. | 5 | 3 | 1.67 | Handles occupied equipment and incomplete sessions without permanently rewriting the plan. |
| 7 | Now | **Import comparison and plan rollback.** Show added/removed exercises, changed targets and moved days before applying; retain the previous routine for one-step restoration. | 5 | 3 | 1.67 | Re-importing is a core workflow; the current preview summarizes the incoming plan without a detailed comparison. |
| 8 | Next | **Favourite exercises and maintain custom entries.** Pin favourites, edit custom names/cues and archive unused custom entries without removing historical references. | 3 | 2 | 1.50 | Makes a large catalogue easier to navigate; custom entries can currently be created but not maintained through a dedicated editor. |
| 9 | Next | **Warm-up labels and session notes.** Mark a set as warm-up versus working; optionally record effort and a short session note. | 3 | 2 | 1.50 | Separates preparation from working-set completion and gives future comparisons useful context. |
| 10 | Next | **Searchable history and log export.** Filter by exercise, machine and dates; export readable CSV records for personal analysis. | 3 | 2 | 1.50 | History currently revolves around session cards; backups and plan JSON do not provide a convenient analysis table. |
| 11 | Next | **Progress by exercise and machine.** Show recent-session trends for load and reps, and clearly scoped personal bests. | 4 | 3 | 1.33 | Makes progress visible while respecting differences between machines. Build after set-type labels in item 9. |
| 12 | Next | **User-controlled exercise identity links.** Let the user link alternate imported names to a known catalogue identity, review matches and undo links. | 4 | 3 | 1.33 | Exact aliases already help discovery; unknown names and changed imported IDs can still fragment the personal collection. |
| 13 | Next | **Useful replacement suggestions.** Rank a small, reviewed set of alternatives by movement, muscle and available equipment; prefer previously used options. | 4 | 3 | 1.33 | Improves the picker when equipment is busy. A shared muscle alone should not imply equivalent programming. |
| 14 | Next | **Logging modes appropriate to the exercise.** Support duration/distance, bodyweight and assisted movements; make per-dumbbell versus total load explicit. | 4 | 3 | 1.33 | The broad catalogue currently feeds a kg/reps logger; planks, treadmill work and assistance loads need different meanings. |
| 15 | Next | **Move one occurrence in a calendar.** Distinguish “this week only” from “every week,” with clear planned, completed and skipped states. | 4 | 4 | 1.00 | Current day moves change the recurring routine. Requires dated occurrences and builds on item 6. |
| 16 | Next | **Catalogue quality improvements.** Review the user's scheduled/favourite movements first; improve equipment tags, aliases, instructions and direct demonstration links. | 4 | 4 | 1.00 | Better coverage of the exercises actually used is more valuable than adding raw catalogue volume. The effort covers an initial reviewed subset, not all 883 entries. |
| 17 | Later | **Reusable routine templates.** Save and duplicate a day or whole routine, then explicitly activate a selected template. | 3 | 3 | 1.00 | Useful for travel or changing training blocks, but routine imports and the day editor already cover basic changes. |
| 18 | Later | **Performance as history grows.** Benchmark a large synthetic log, then add targeted queries, indexes, caching or pagination where measured. | 3 | 3 | 1.00 | Repository refreshes currently load all history and rebuild personal catalogue views. This is a growth risk, not a demonstrated current slowdown. |
| 19 | Later | **Reviewable progression suggestions.** Apply rules explicitly supplied in the plan and propose next targets with supporting history; require user acceptance. | 3 | 4 | 0.75 | Depends on clear load semantics, set types and comparable history. Avoid automatic increases or assuming a missed target has one cause. |
| 20 | Deferred | **Food tracker as a separate module.** Begin with manual meals, reusable foods and daily totals; consider richer lookup only after requirements are agreed. | 3 | 5 | 0.60 | Deferred from the current product scope. It introduces a separate workflow and should not complicate workout logging now. |

## Acceptance criteria for the first seven priorities

**1. Backup visibility:** successful export updates its timestamp; cancelled or failed exports do not. The reminder can be dismissed or disabled. A restore drill on a test installation preserves plan, sets, machines, photos and custom exercises. Make clear that a second file on the same phone does not protect against losing that phone; the user can copy the export elsewhere without adding cloud sync to the app.

**2. Faster logging:** after selecting exercise and machine, a repeated set can be saved with one deliberate tap. Step sizes are configurable and cannot produce invalid values. The copied load belongs to the selected machine. Undo removes only the just-created set, and rapid taps do not create unintended duplicates.

**3. Phone usability:** complete a workout, import a plan and add a machine photo on the supported Android phone. Check enlarged system text, keyboard-open layouts and TalkBack traversal. Save and resume through locking, switching to a video and process recreation without losing sets. This combines manual and automated checks, consistent with [Android's accessibility testing guidance](https://developer.android.com/guide/topics/ui/accessibility/testing).

**4. Personal guides:** a personal link and cues survive app restart, a plan import and backup/restore. Removing an override reveals the original guide. If no app can open the link, show an actionable message. Keep machine-specific seat/setup notes attached to the machine, where they already belong.

**5. Rest alerts:** the timer remains visible across workout screens and resumes from persisted state after process recreation. Test screen-off completion on the actual phone, cancellation, replacement by a new timer and denied permissions. Android 13+ requires permission for ordinary notifications; exact alarms have separate restrictions, so implementation needs a small platform investigation before committing to timing guarantees. Keep an in-app fallback. See [notification permissions](https://developer.android.com/develop/ui/compose/notifications/notification-permission) and [alarm scheduling](https://developer.android.com/develop/background-work/services/alarms).

**6. Session flexibility:** an explicit “this session” edit changes the session's exercise list without changing next week's routine. Existing sets retain their original exercise and machine identity. Skipped exercises remain distinguishable from completed ones. Reopening a session cannot create two simultaneously active sessions. Keep permanent edits in the existing day editor.

**7. Import comparison:** preview changed days, exercise identities and targets against the currently edited routine. Flag potentially renamed exercises instead of silently merging them. Cancel leaves all data untouched. Rollback restores the prior routine while preserving sets, photos, custom entries and active-session snapshots. Full backup restoration remains a separate operation.

## Release sequence and dependencies

| Proposed increment | Included priorities | Approximate engineering effort | Exit condition |
| --- | --- | --- | --- |
| A: Daily usability | 1–4 | 8–12 days | Phone checks pass; logging is quicker and backup/guide controls are understandable. |
| B: Flexible and reliable sessions | 5–7 | 12–21 days | Background timer behavior is verified; session edits and plan rollback preserve records. |
| C: Personal history | 8–12 | Re-estimate after A and B | Use actual workout feedback to select a subset; introduce warm-up labels before progress comparisons. |
| D: Broader planning and exercise support | 13–16 | Re-estimate after C | Exercise identity, session changes and logging modes are stable enough for calendar exceptions and richer suggestions. |
| Future options | 17–20 | Separate scope decisions | Add only when an observed need justifies the extra interface and maintenance. |

Increments A and B total approximately **20–33 engineering days**, not elapsed calendar days. Split them into smaller APK updates if feedback can be gathered sooner. The full backlog is not a commitment to build every feature.

Item 7 can flag identity changes without implementing item 12's persistent linking system. Item 12 should introduce an explicit link layer rather than rewrite historical sets. Item 13 should start with a small reviewed substitution list; item 16 later broadens it. After item 14 introduces new logging modes, extend item 11's progress views rather than comparing duration or assistance with ordinary lifted weight.

Every change that adds stored fields must include migration and backup round-trip coverage. Preserve existing exercise and machine IDs, historical session snapshots and compatibility with older backups. Keep the current signing identity for APK updates. These are delivery requirements within the estimates, not separate feature requests.

## How to validate value without adding analytics

Use a short, voluntary checklist after three real workouts. Record observations locally; no account or telemetry service is needed. The targets below are proposed acceptance goals, not existing measurements.

| Outcome | Suggested check |
| --- | --- |
| Less phone interaction | Compare the same logging task before and after item 2; target at least 25% less interaction time and one tap for a repeated set. |
| Fewer interruptions | Verify an appropriate rest alert while the screen is locked and while watching a video, with enabled permissions. Record any missed or duplicate alerts. |
| Easier adaptation | Replace an unavailable exercise for one session, then confirm the recurring routine is unchanged. |
| Understandable imports | Before confirming, the user can identify the intended target/day changes and any unexpected removals. |
| Trusted records | Zero lost or reassigned sets in upgrade, interruption, plan rollback and backup/restore scenarios. |
| Better discovery | For the user's own alternate exercise names, the correct existing movement is easy to find without creating another record. |

Re-score the backlog after these checks. Frequent equipment substitutions would increase the priority of item 13; regular cardio would move item 14 forward; unclear historical naming would favor item 12. Keep optional notes and advanced controls collapsed by default.

## Ideas to leave out for now

Social feeds, leaderboards, mandatory accounts, cloud sync, wearable integrations, camera-based form analysis and automatic AI-generated routines are not priorities for this personal offline app. Their additional complexity is not justified by the stated use case. A larger catalogue alone also has diminishing value until names, instructions and selection are dependable. Food tracking remains deferred despite its potential later value.

## Evidence behind the assessment

The baseline is documented in [README](../README.md), [build verification](verification.md) and [catalogue provenance](../catalog/README.md). The specific implementation gaps can be traced to:

- [ExerciseScreen.kt](../app/src/main/java/com/steadygym/ui/ExerciseScreen.kt): existing prefilling, machine selection, screen-local countdown and external guide opening.
- [GymRepository.kt](../app/src/main/java/com/steadygym/data/GymRepository.kt): current data model, snapshot preservation, custom-entry creation, backups and whole-history loading.
- [GymApp.kt](../app/src/main/java/com/steadygym/ui/GymApp.kt) and [GymViewModel.kt](../app/src/main/java/com/steadygym/GymViewModel.kt): import preview and plan replacement.
- [PlanEditor.kt](../app/src/main/java/com/steadygym/model/PlanEditor.kt): weekday-based recurring moves and swaps.
- [HistoryScreen.kt](../app/src/main/java/com/steadygym/ui/HistoryScreen.kt): session-centric history and set correction.
- [AndroidManifest.xml](../app/src/main/AndroidManifest.xml): current app permissions and disabled platform backup.

Scores and release recommendations are analyst estimates informed by this baseline. The linked Android documentation supports platform constraints, not the value scores.
