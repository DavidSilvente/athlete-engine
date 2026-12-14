# Plan edits apply forward only

An edit of the Plan applies from the moment it is made and never rewrites the past: a Session occurrence that starts before the edit keeps the Plan as it was then, including its Effective content and the content it takes from an exchange partner. So the Plan has a history of versions, each valid from an instant, and the engine receives them and builds every occurrence in the evaluated span from the version in force at that occurrence's start. Without this, removing a Session would silently drop its unlogged past occurrences from the Missing logs and change the adherence of weeks already closed. The Athlete corrects past occurrences only by logging or skipping them.

## Considered options

- **A single current Plan (the status quo)**: simplest, but every edit rewrites last week's expected Sessions, Missing logs and adherence.
- **Versions in whole weeks, from the next Monday**: avoids a Session occurring twice (or never) in the week it moves day, but a timetable change starting this week could only be followed by skipping and logging Unplanned sessions until Monday.
- **A validity date chosen by the Athlete, possibly in the future**: adds pending edits to the UI and the model without a use case in the MVP.
- **The caller builds the occurrences from the right versions**: moves occurrence-building, already the engine's job, out of the engine and out of its tests.

## Consequences

- A Session that moves day mid-week can occur twice, or not at all, in that week. Both are what was planned at each moment.
- Before the first version of the Plan nothing was planned: no occurrences, no Missing logs.
- Skipped sessions, like Decided Adjustments (ADR 0005), identify their occurrence by Session id and date, survive Plan edits, and are ignored when that occurrence no longer exists.
- Persistence stores Plan versions with the instant each one applies from, and keeps Session ids across versions.
