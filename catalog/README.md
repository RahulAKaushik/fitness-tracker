# Offline catalogue provenance

Source: [yuhonas/free-exercise-db](https://github.com/yuhonas/free-exercise-db), `dist/exercises.json`, fetched 24 November 2026. The checked-in snapshot contains 876 records and is distributed under the [Unlicense](https://github.com/yuhonas/free-exercise-db/blob/main/LICENSE.md). A copy of the license is bundled in `app/src/main/assets/exercise_catalog_license.txt`.

Snapshot SHA-256: `5bb747e3fc658f095a60dcbf6d53c96627acdcc6ffb6fffde86f7e26995d40bf`.

Run `python3 scripts/build-catalog.py` to reproduce `app/src/main/assets/exercise_catalog.json` without accessing the network. The generator retains the source instructions, categories, equipment and primary muscles, excludes remote image assets, adds curated aliases and the original video links, and reuses original Steady Gym IDs for 23 explicit matches. Seven original-plan entries remain additional records, producing 883 catalogue entries. New dataset IDs derive deterministically from the upstream ID and its hash.

Aliases describe alternate names for a known movement. Name matching ignores punctuation/case and expands standalone DB and BB abbreviations. No fuzzy matching or automatic consolidation of historical machine/load records is performed. Exact names which map to more than one entry are treated as ambiguous. The original `hack_squat_or_leg_press` entry is deliberately retained as a legacy combined choice; individual hack-squat and leg-press entries can be selected for new programming.

This is a broad reference catalogue, not an exhaustive list of every exercise variation or an automatically prescribed training program. The current workout logger is designed for kg/reps sets; cardio and stretching references do not add time/distance tracking.
