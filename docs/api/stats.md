# Weekly stats API

`GET /api/stats`, used by the SPA's `/app/stats` and `/app/body` (ADR 0009). `StatsViews` builds it. It gives facts, and the SPA words them (ADR 0010). Authentication, bodies and errors follow [session-loop.md](session-loop.md#conventions). It only reads: signed out it answers `401`.

## Fields

| Field | Content |
| --- | --- |
| `missing` | The Sessions to log before the engine proposes anything, like [Home's](session-loop.md#get-apihome); empty when none is. |
| `week` | This week so far; `null` when nothing was ever planned. |
| `week.monday`, `week.today` | The first day of the week and the last one it covers. |
| `week.areas[].axis` | `UPPER_BODY_IMPACT`, `SYSTEMIC` or `LOWER_BODY`. |
| `week.areas[].levels` | Monday to Sunday, the strongest load a Session put on the area that day: `hard`, `moderate` or, with no load, empty. |
| `week.sessions` | The Logged sessions of the week, planned and Unplanned, from the first to the last. `sessionId` is `null` for an Unplanned one. |
| `weeks` | How each week went, newest first, from this one back to the week of the first Plan. Empty when nothing was ever planned. |
| `weeks[].minutes` | The minutes trained, planned or not. |
| `weeks[].completed`, `weeks[].planned` | The planned occurrences logged, out of those started by now or skipped beforehand. |
| `weeks[].accepted`, `weeks[].decided` | The Adjustments accepted, out of those accepted or rejected. |

A change to a log, a skip or a decision changes the stats; read them again.

## 200

The seeded week of the integration tests, after logging Monday to Thursday of the week of 14 December and Thursday boxing of the next one, on Thursday 24 December 2026 at 10:30 Madrid. `areas` is shortened.

```json
{
  "missing": [],
  "week": {
    "monday": "2026-12-21",
    "today": "2026-12-24",
    "areas": [{ "axis": "SYSTEMIC", "levels": ["", "", "", "hard", "", "", ""] }],
    "sessions": [
      { "sessionId": "thu-boxing", "date": "2026-12-24", "time": "09:00", "title": "Boxeo · Acondicionamiento", "minutes": 60, "effort": 8 }
    ]
  },
  "weeks": [
    { "monday": "2026-12-21", "minutes": 60, "completed": 1, "planned": 4, "accepted": 0, "decided": 0 },
    { "monday": "2026-12-14", "minutes": 255, "completed": 4, "planned": 8, "accepted": 0, "decided": 0 }
  ]
}
```
