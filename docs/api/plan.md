# Plan API

The JSON API of this week's Plan (`/app/plan`) and of the recurring Plan editor (`/app/plan/edit`). `HomeViews#week` and `PlanEditViews` hold the rules.

Conventions, authentication, CSRF and the Problem Details shape are those of [the Session loop API](session-loop.md).

The examples use the seeded week, on Thursday 17 December 2026, 10:30 Madrid. Lists are shortened.

## GET /api/plan

Monday to Sunday of this week, as facts the SPA words (ADR 0010). `today` is the Athlete's date. Each day has its `sessions` by time, Unplanned ones included; a day without any is a rest day.

A Session has the fields of a Home one (`sessionId`, `date`, `time`, `minutes`, `title`, `status`, `effort`; see [the Session loop API](session-loop.md)) and:

| Field | Value |
| --- | --- |
| `fixed` | Whether it is a Fixed session of the Plan. |
| `change` | `"proposed"` while an Adjustment of it waits for the Athlete; `"changed"` when it is not as the Plan has it, because of an accepted Adjustment or a set removed by hand; otherwise `""`. A proposal is not stored. |
| `prescription` | The doses it will be done with, `percent` of the one-rep max or reps in `reserve`; empty for a Fixed or an Unplanned session. |

### 200

```json
{
  "today": "2026-12-17",
  "days": [
    {
      "date": "2026-12-17",
      "sessions": [
        {
          "sessionId": "thu-boxing",
          "date": "2026-12-17",
          "time": "09:00",
          "minutes": 60,
          "title": "Boxeo",
          "status": "open",
          "effort": null,
          "fixed": true,
          "change": "",
          "prescription": []
        },
        {
          "sessionId": "thu-full-body",
          "date": "2026-12-17",
          "time": "17:00",
          "minutes": 75,
          "title": "Gimnasio · Torso y pierna",
          "status": "open",
          "effort": null,
          "fixed": false,
          "change": "",
          "prescription": [
            { "name": "Back squat", "sets": 4, "percent": 80.0, "reserve": null },
            { "name": "Romanian deadlift", "sets": 3, "percent": null, "reserve": 2 }
          ]
        }
      ]
    }
  ]
}
```

## GET /api/plan/edit

The recurring Plan as it is now. Without `session`, `form` is empty (to add a Session); with `?session=<id>`, it holds that planned Session as stored, never adjusted.

### 200 — `GET /api/plan/edit?session=thu-full-body`

```json
{
  "base": "2026-12-14T00:00",
  "sessions": [
    { "id": "thu-boxing", "day": "THURSDAY", "time": "09:00", "title": "Boxeo" },
    { "id": "thu-full-body", "day": "THURSDAY", "time": "17:00", "title": "Gimnasio · Torso y pierna" }
  ],
  "choices": [
    { "value": "fixed:Boxeo", "discipline": "Boxeo", "name": null },
    { "value": "type:8:Gimnasio:Torso y pierna", "discipline": "Gimnasio", "name": "Torso y pierna" }
  ],
  "form": {
    "session": "thu-full-body",
    "choice": "type:8:Gimnasio:Torso y pierna",
    "day": "THURSDAY",
    "time": "17:00",
    "minutes": "75",
    "exercises": [
      {
        "name": "Back squat",
        "region": "LOWER_BODY",
        "sets": "4",
        "intensityKind": "PERCENT",
        "intensity": "80.0"
      }
    ]
  }
}
```

`base` is the version the form edits; send it back with a write. It is `""` before the first Plan. `choices` are the Session kinds: a Fixed session of a `discipline` when `name` is `null`, otherwise a non-fixed one of that Session type. Their `value` is opaque. An exercise's `region` is `LOWER_BODY` or `UPPER_BODY`, and its `intensityKind` is `PERCENT` or `RIR`.

### 404

`This Session is not in the current recurring Plan.`

## POST /api/plan/edit

Saves one recurring Session: adds it when `session` is `""`, otherwise replaces that one. It takes effect immediately; occurrences already started keep the Plan in force at their start (ADR 0006).

Every field is the **text** the Athlete entered, so that the server can say what is wrong with it. A field left out counts as `""`. A Fixed Session ignores `exercises`.

```json
{
  "base": "2026-12-14T00:00",
  "session": "",
  "choice": "fixed:Boxeo",
  "day": "FRIDAY",
  "time": "13:15",
  "minutes": "42",
  "exercises": []
}
```

`200` answers the editor in its new state, with an empty `form`.

## POST /api/plan/edit/remove

```json
{ "base": "2026-12-14T00:00", "session": "fri-boxing" }
```

`200` answers the editor in its new state, with an empty `form`.

## Refusals of the writes

Nothing is stored. Invalid input is refused before a stale `base`.

| Status | `detail` |
| --- | --- |
| `400` | `The request body could not be read.` |
| `400` | `Invalid Plan version. Reload the editor before saving.` |
| `400` | `Choose a day of the week.` |
| `400` | `Enter a start time such as 09:00.` |
| `400` | `Enter the minutes as a whole number.` |
| `400` | `Choose an existing Discipline` |
| `400` | `Choose a Fixed Discipline or a non-fixed Session type.` |
| `400` | `Choose an existing Session type` |
| `400` | `Choose a body region.` |
| `400` | `Enter sets as a whole number.` |
| `400` | `Choose RIR or % 1RM.` |
| `400` | `Enter RIR as a whole number.` |
| `400` | `Enter % 1RM as a number.` |
| `400` | `Duration must be a positive whole number of minutes` |
| `400` | `A non-fixed Session needs at least one exercise` |
| `400` | `Name each exercise` |
| `400` | `No such planned Session: <id>` |
| `409` | `The Plan has changed. Reload it before saving.` |
| `409` | `A Plan edit cannot start at this time. Try again later.` |

Engine rules on a value (for example a number of sets below 1) answer `400` with their own message.

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "The Plan has changed. Reload it before saving.",
  "instance": "/api/plan/edit"
}
```

The SPA says itself what is missing before it sends a save, and words a refusal from its status. On `400` or `409` it keeps what was entered. On `409` it also offers to load the current Session, or the current week when the Session has left it; that discards the draft.
