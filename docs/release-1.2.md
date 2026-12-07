# Steady Gym 1.2

Version 1.2 implements the seven “Now” priorities from the improvement roadmap. Install the APK over version 1.1 to retain existing records. The update uses the same signing identity.

## What changed and where to find it

| Improvement | How to use it |
| --- | --- |
| Backup visibility and reminders | In **Plan**, see the last successful full backup and select a reminder interval of 1, 3, 5, 10 or 20 completed sessions, or turn reminders off. A reminder appears in Workout when due and can be deferred. |
| Faster set entry | Use the kg and reps increment buttons. Change their increments through **Set-entry steps** in logging or Plan. **Repeat last set** uses the selected exercise and machine. **Undo** removes only the just-saved set. Rapid repeated taps are suppressed. |
| Usability and accessibility | Controls wrap instead of overflowing; logging inputs and longer dialogs scroll with large text; checklist and setting controls have spoken labels. Editor titles truncate safely at large font sizes. |
| Personal technique guides | In **Technique & video**, or an exercise's catalogue page, choose **Add my guide**. Save a preferred HTTPS video link and one setup cue per line. The checklist is separate from the plan's supplied instructions. |
| Persistent rest timer | Saving a set starts the prescribed countdown. The timer is visible across app screens, can be adjusted by 15 seconds, and survives process recreation. Enable **Plan → Rest completion alerts** for notifications. |
| Session-only changes | Start a workout, then choose **Edit this session only**. Add, replace, reorder, change targets or skip exercises for that visit. Use **History → workout → Reopen this workout** to continue an accidentally finished session. |
| Import comparison and rollback | Import previews list changed days, exercises, targets, ordering and guidance, including changed-identity warnings. **Plan → Restore previous routine** restores the routine before the last edit/import without replacing workout records. |

## Behavior to be aware of

- Weekly editing remains under **Edit workout / move day**. Session-only editing keeps the weekly routine unchanged. Existing sets remain in History even if their exercise is removed from the current session. Skipped exercises are labelled explicitly and cannot receive new sets until included again.
- Personal guides are attached to the exercise ID, survive plan imports, and are included in full backups. Removing a personal guide leaves the supplied guide available. Machine-specific seat/setup notes remain with the machine.
- A full backup contains logs, photos, guides, custom exercises, preferences, session edits and the previous routine. Plan JSON contains only the recurring routine. Copy a full backup off the phone if it must survive loss of the device.
- The successful-export timestamp changes only after the file finishes writing. Cancelling or failing an export does not mark it successful. Restoring a backup resets export/reminder timestamps on that installation so they do not imply a recent local export.
- Backup format 3 restores formats 1, 2 and 3. Database schema 3 adds new storage without replacing existing records. An active timer is temporary device state and is not restored from a backup.
- Android notification permission is optional. Without it the visible countdown still works. Precise background alerts also need Android's “Alarms & reminders” access; without that access, Android may delay the notification. Sound and vibration follow the notification channel and phone settings. Force-stopping an app in Android settings disables its alarms until it is opened again.
- A previous routine is a single rollback point, replaced by the next routine edit/import. Rollback does not rewind sets or session changes. It is separate from restoring a full backup.

## Physical device checks remaining

No physical device was connected during development. Emulator checks do not establish physical-device camera, picker, TalkBack or battery-management behavior. Complete these checks on a supported Android phone:

1. Install over the previous APK and verify existing machine histories and photos.
2. Add a machine photo using both the camera and gallery picker; cancel each picker once and confirm existing data remains.
3. Log, repeat, undo and correct a set with the keyboard open and with enlarged system text. Check TalkBack labels and navigation through those controls.
4. Enable rest alerts, allow notifications and precise alarms, then lock the phone and switch to a video during a countdown. Check completion, cancellation and replacement by a new timer under the phone's usual battery settings.
5. Export a full backup to a chosen location and confirm the timestamp updates. Test restoration using a spare/test installation rather than replacing live records merely for a check.

Food tracking and the “Next”/“Later” backlog remain outside this release.
