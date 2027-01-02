# Weekly stats API

`GET /api/stats`, used by the SPA's `/app/stats` and `/app/body` (ADR 0009, ADR 0010). `StatsViews` builds it. Authentication, bodies, display text and errors follow [session-loop.md](session-loop.md#conventions). It only reads: signed out it answers `401`.

## Fields

| Field | Content |
| --- | --- |
| `logFirst` | The Sessions to log before the engine proposes anything, shaped like Home's `decision`; `null` when none is missing. `sessionId` and `date` are `null` when there is no occurrence to open. |
| `alerts` | The pending Adjustments; `sessionId` and `date` name the target occurrence. Empty, with `logFirst` `null`, means there is nothing to watch out for. |
| `week` | This week so far; `null` when nothing was ever planned. |
| `week.monday`, `week.today` | The first day of the week and the last one it covers. |
| `week.areas[].axis` | `UPPER_BODY_IMPACT`, `SYSTEMIC` or `LOWER_BODY`. |
| `week.sessions` | The Logged sessions of the week, planned and Unplanned, from the first to the last. |
| `week.areas[].cells` | Monday to Sunday: the strongest Session loading the area that day. `level` is `hard`, `moderate` or, with no load, empty like `effort`. |
| `week.training.heights` | The trend, oldest first, at most six weeks, as percentages of the highest load. `trendLabel` says the same in words. |
| `week.training.disciplines[].share` | The Discipline's percentage of the week's load. |
| `lastWeek` | `null` when there is no earlier week. |
| `adherence`, `adherencePercent` | `null` when nothing was planned so far. |
| `acceptance`, `acceptancePercent` | `null` when no Adjustment was decided. |
| `earlier` | Earlier weeks, newest first. |

A change to a log, a skip or a decision changes the stats; read them again.

## 200

The seeded week of the integration tests, after logging Monday to Thursday of the week of 14 December and Thursday boxing of the next one, on Thursday 24 December 2026 at 10:30 Madrid. `days`, `areas`, `cells` and `alerts` are shortened.

```json
{
  "logFirst": null,
  "alerts": [
    {
      "line": "Cut intensity: Thu 24 Dec Gym · Full Body",
      "reason": "Boxing · Conditioning at effort 8 on Thu 09:00 was systemically hard: cut the intensity of Gym · Full Body.",
      "sessionId": "thu-full-body",
      "date": "2026-12-24"
    }
  ],
  "week": {
    "range": "Week of Mon 21 Dec · up to Thu 24 Dec",
    "monday": "2026-12-21",
    "today": "2026-12-24",
    "days": [{ "letter": "M", "name": "Monday" }],
    "areas": [
      {
        "name": "Systemic",
        "axis": "SYSTEMIC",
        "cells": [
          { "effort": "", "level": "" },
          { "effort": "8", "level": "hard" }
        ],
        "hard": 1,
        "moderate": 0
      }
    ],
    "sessions": [
      { "date": "2026-12-24", "title": "Boxing · Conditioning", "minutes": 60, "effort": 8 }
    ],
    "hardThreshold": 7,
    "hardNote": "Hard = effort 7 or more on a Session type rated High on that area. Last week: upper 2, systemic 2, lower 1.",
    "training": {
      "load": "480",
      "lastWeek": "vs 1,905 last week",
      "trendLabel": "Last 2 weeks: 1905, 480",
      "heights": [100, 25],
      "disciplines": [{ "name": "Boxing", "load": "480", "share": 100 }],
      "adherence": "1 of 4",
      "adherencePercent": "25%",
      "acceptance": null,
      "acceptancePercent": null
    }
  },
  "earlier": [
    {
      "monday": "Mon 14 Dec",
      "adherence": "4 of 8 completed (50%)",
      "acceptance": "No Adjustments decided",
      "load": "1,905"
    }
  ]
}
```
