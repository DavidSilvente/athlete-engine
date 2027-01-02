# Unplanned session API

Logging, showing, correcting and removing an Unplanned session, for the SPA's `/app/sessions/unplanned` and the screens below it. The conventions (401, CSRF header, Problem Details) are those of [session-loop.md](session-loop.md). `UnplannedLogger` holds the rules.

## GET /api/sessions/unplanned

What the empty form offers: the start now in the Athlete's zone, the Session types and the Disciplines.

### 200

```json
{
  "date": "2026-12-20",
  "time": "09:45",
  "sessionTypes": [
    {
      "value": "Boxing:Sparring",
      "label": "Boxing · Sparring",
      "discipline": "Boxing",
      "name": "Sparring",
      "demand": { "upperBodyImpact": "HIGH", "lowerBody": "MEDIUM", "systemic": "HIGH" }
    }
  ],
  "disciplines": ["Boxing", "Gym"]
}
```

`value` is an opaque token naming one Session type, even when two have the same `label`.

## POST /api/sessions/unplanned

Logs the Unplanned session. Send either `sessionType`, a listed `value`, or `newSessionType`.

### Request

```json
{ "date": "2026-12-20", "time": "08:00", "effort": 8, "minutes": 90, "sessionType": "Boxing:Sparring" }
```

```json
{
  "date": "2026-12-20",
  "time": "08:00",
  "effort": 8,
  "minutes": 90,
  "newSessionType": {
    "discipline": "Football",
    "name": "Match",
    "systemic": "MEDIUM",
    "lowerBody": "HIGH",
    "upperBodyImpact": "LOW"
  }
}
```

A blank `sessionType`, and a `newSessionType` whose fields are all blank or absent, count as absent. Names match existing ones ignoring case.

### 200

The body of `GET`, now listing a new Session type. The seconds of `time` are dropped. Submitting the same session again also answers `200` and logs it once. Home, occurrences, the priority and the Plan are stale.

### 400, nothing stored, checked in this order

| Input | `detail` |
| --- | --- |
| `date` or `time` missing or unreadable | `Enter the date and time it started.` |
| `effort` missing | `Choose an effort on the CR-10 scale, from 0 to 10.` |
| `minutes` missing | `Enter the minutes as a whole number.` |
| Both `sessionType` and `newSessionType` | `Choose a listed Session type or define a new one, not both.` |
| `sessionType` not listed | `Unknown Session type: ` followed by the value sent |
| Neither, or no `discipline` | `Name the Discipline` |
| A missing or unknown level | `Choose the Demand profile: low, medium or high on each axis.` |
| A blank `name` | `Name the Session type` |
| `effort` 11 | `effort must be on the CR-10 scale: 11` |
| `minutes` 0 | `minutes must be at least 1: 0` |
| Another Unplanned session starts in that minute | `An Unplanned session starting at Sun 20 Dec 08:00 is already logged` |
| The type exists with another Demand profile | `Football · Match is already defined, with another Demand profile` |
| A body that is not readable JSON of this shape | `The request body could not be read.` |

The start is checked against now before `effort` 11 and `minutes` 0.

### 409, nothing stored

| State | `detail` |
| --- | --- |
| Not started | `Football · Match on 2026-12-20 at 20:00 has not started yet` |

## GET /api/sessions/unplanned/{date}/{time}

One Unplanned session. Its start names it, since at most one starts in each minute.

### 200

```json
{
  "date": "2026-12-20",
  "time": "08:00",
  "minutes": 90,
  "effort": 8,
  "sessionType": "Football:Match",
  "title": "Football · Match",
  "demand": { "upperBodyImpact": "LOW", "lowerBody": "HIGH", "systemic": "MEDIUM" }
}
```

`sessionType` is a listed `value`. It is `null`, like `title` and `demand`, when the session was logged without one; so is `effort`.

### 404

No Unplanned session starts in that minute: `No Unplanned session starts at Sun 20 Dec 08:00`.

A `date` not written as `yyyy-MM-dd` is not found either. One that does not exist, or an unreadable `time`, answers `400`.

## POST /api/sessions/unplanned/{date}/{time}/correct

Replaces that Unplanned session, its start included, and answers it as stored. The body and the refusals are those of logging one. Adjustments already decided stay as they are (ADR 0005).

### 200

The Unplanned session as it is now, like its `GET`, perhaps with another start.

### 404 as for its GET

The input is checked first, except for a new Session type already defined with another Demand profile.

## POST /api/sessions/unplanned/{date}/{time}/remove

Deletes that Unplanned session: the Athlete did not do it. No body. Unlike a planned Session, it leaves no skip behind. Its Session type stays defined.

### 200

What it was when deleted, like its `GET`. Logging those values again undoes it.

### 404 as for its GET.
