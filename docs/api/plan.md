# Plan API

The JSON API of this week's Plan (`/app/plan`) and of the recurring Plan editor (`/app/plan/edit`). It applies the same rules as the pages (`WeekPlanController#plan`, `PlanEditController`) and answers with the same messages.

Conventions, authentication, CSRF and the Problem Details shape are those of [the Session loop API](session-loop.md).

The examples use the seeded week, on Thursday 17 December 2026, 10:30 Madrid. Lists are shortened.

## GET /api/plan

Monday to Sunday of this week. `today` is the Athlete's date. Each day has the shape of a Home day (`date`, `label`, `sessions`, `unplanned`); `label` is always the date, and a day with neither is a rest day. Proposals show as a `chip` and are not stored.

### 200

```json
{
  "today": "2026-12-17",
  "days": [
    {
      "date": "2026-12-17",
      "label": "Thu 17 Dec",
      "sessions": [
        {
          "sessionId": "thu-boxing",
          "date": "2026-12-17",
          "time": "09:00",
          "minutes": 60,
          "title": "Boxing",
          "badge": "BO",
          "fixed": true,
          "status": "",
          "chip": "Planned",
          "logged": null,
          "exercises": []
        },
        {
          "sessionId": "thu-full-body",
          "date": "2026-12-17",
          "time": "17:00",
          "minutes": 75,
          "title": "Gym · Full Body",
          "badge": "GY",
          "fixed": false,
          "status": "",
          "chip": "Planned",
          "logged": null,
          "exercises": [
            { "name": "Back squat", "dose": "4 × 80% 1RM" },
            { "name": "Romanian deadlift", "dose": "3 × RIR 2" }
          ]
        }
      ],
      "unplanned": []
    }
  ]
}
```

An item of `unplanned`:

```json
{ "time": "11:00", "title": "Boxing · Sparring", "minutes": 90, "logged": "effort 8 · load 720" }
```

## GET /api/plan/edit

The recurring Plan as it is now. Without `session`, `form` is empty (to add a Session); with `?session=<id>`, it holds that planned Session as stored, never adjusted.

### 200 — `GET /api/plan/edit?session=thu-full-body`

```json
{
  "base": "2026-12-14T00:00",
  "sessions": [
    { "id": "thu-boxing", "label": "Thursday 09:00 · Boxing" },
    { "id": "thu-full-body", "label": "Thursday 17:00 · Gym · Full Body" }
  ],
  "choices": [
    { "value": "fixed:Boxing", "label": "Fixed · Boxing" },
    { "value": "type:3:Gym:Full Body", "label": "Non-fixed · Gym · Full Body" }
  ],
  "days": [{ "value": "MONDAY", "label": "Monday" }],
  "regions": [
    { "value": "LOWER_BODY", "label": "Lower body" },
    { "value": "UPPER_BODY", "label": "Upper body" }
  ],
  "intensityKinds": [
    { "value": "RIR", "label": "RIR (reps in reserve)" },
    { "value": "PERCENT", "label": "% 1RM" }
  ],
  "form": {
    "session": "thu-full-body",
    "choice": "type:3:Gym:Full Body",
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

`base` is the version the form edits; send it back with a write. It is `""` before the first Plan. Option `value`s are opaque.

### 404

`This Session is not in the current recurring Plan.`

## POST /api/plan/edit

Saves one recurring Session: adds it when `session` is `""`, otherwise replaces that one. It takes effect immediately; occurrences already started keep the Plan in force at their start (ADR 0006).

Every field is the **text** the Athlete entered, as the page's form sends it, so that the server refuses it with the page's message. A field left out counts as `""`. A Fixed Session ignores `exercises`.

```json
{
  "base": "2026-12-14T00:00",
  "session": "",
  "choice": "fixed:Boxing",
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

Nothing is stored. The checks run in the page's order, so invalid input is said before a stale `base`.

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

On `400` or `409` the SPA keeps what was entered. On `409` it also offers to reload the current Session, or the current Plan when the Session has left it; reloading discards the draft.
