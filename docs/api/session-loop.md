# Session loop API

The JSON API the SPA (`/app/`, ADR 0009) uses for the Session loop: Home, a Session occurrence, and the writes on it (log, correct, not done, skip, undo a skip, remove one set, accept, reject). Its conventions apply to the other contracts in this folder too. Issue #101.

## Conventions

| Topic | Rule |
| --- | --- |
| Base path | `/api`, same origin as the SPA. |
| Authentication | The session cookie from the sign-in form. Signed out, every `/api/**` request answers `401` with no body and no `Location`. |
| CSRF | Every `POST` sends the value of the `XSRF-TOKEN` cookie in the `X-XSRF-TOKEN` header. A `POST` without it answers `403`. The SPA treats `401` and `403` without a session the same way: go to `/login`. |
| Request cache | `/api/**` is never saved as the page to return to after sign-in, so signing in never lands on a JSON URL. |
| Bodies | `application/json`, UTF-8. Dates are ISO `YYYY-MM-DD`, times `HH:mm` in the Athlete's zone. |
| Display text | Fields named `day`, `title`, `label`, `headline`, `reason`, `logged`, `change`, `dose` are English text the server formats (`Labels`). The SPA shows them as they are and never rebuilds them. The screens of ADR 0010 word the facts themselves and do not read these fields. |
| Writes | A successful write answers `200` with the Session occurrence in its new state, re-evaluated now, so the SPA needs no second request. Every write may change other occurrences, so they also make every other screen of the SPA stale. |
| Errors | `application/problem+json` (RFC 9457). `detail` says why, in English; the screens of ADR 0010 word it themselves from the status. |

### Error statuses

| Status | When |
| --- | --- |
| `400` | The input is invalid. Nothing is stored. |
| `404` | The planned Session has no occurrence on that date. |
| `409` | The occurrence's state refuses the write (already logged, skipped, not started, no longer proposed). Nothing is stored. |

A Problem body:

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Choose an effort on the CR-10 scale, from 0 to 10.",
  "instance": "/api/sessions/thu-boxing/2026-12-17/log"
}
```

`title` is the HTTP reason phrase. The SPA shows `detail`. On `400` it keeps what the Athlete entered. On `409` it refetches the occurrence and shows `detail` as a notice above it.

## Examples

The examples use the seeded week of the integration tests, with the clock at Thursday 17 December 2026, 10:30 Madrid. Lists are shortened to their first items. Every `detail` is verbatim from the code that raises it today. Success bodies show the shape and representative values; the integration tests pin the exact values.

---

## GET /api/home

What is next, what waits for the Athlete and how the last three days loaded the body (`HomeViews#home`). It gives facts, and the SPA words them (ADR 0010).

### 200

```json
{
  "now": "2026-12-17T10:30",
  "recent": [
    { "axis": "UPPER_BODY_IMPACT", "level": "hard", "session": { "date": "2026-12-15", "title": "Boxing · Sparring" } },
    { "axis": "SYSTEMIC", "level": "hard", "session": { "date": "2026-12-15", "title": "Boxing · Sparring" } },
    { "axis": "LOWER_BODY", "level": "", "session": null }
  ],
  "missing": [
    { "sessionId": "thu-boxing", "date": "2026-12-17", "time": "09:00", "minutes": 60, "title": "Boxing", "status": "open", "effort": null }
  ],
  "pending": [],
  "today": [
    { "sessionId": "thu-boxing", "date": "2026-12-17", "time": "09:00", "minutes": 60, "title": "Boxing", "status": "open", "effort": null },
    { "sessionId": "thu-full-body", "date": "2026-12-17", "time": "17:00", "minutes": 75, "title": "Gym · Full Body", "status": "open", "effort": null }
  ],
  "next": { "sessionId": "thu-full-body", "date": "2026-12-17", "time": "17:00", "minutes": 75, "title": "Gym · Full Body", "status": "open", "effort": null }
}
```

| Field | Meaning |
| --- | --- |
| `now` | The Athlete's local date and time, to the minute. |
| `recent` | One per demand axis: its strongest load (`"hard"`, `"moderate"` or `""`) from two days ago to now, and the last Session that put it there. |
| `missing` | "Log first": the Sessions to log before the engine proposes anything, from the first to the last. |
| `pending` | The occurrences a proposed Adjustment would change, each once. |
| `today` | Every Session of the day, Unplanned ones included, by time. |
| `next` | The next occurrence that has not started nor been skipped, in the next two weeks, or `null`. |

Every Session has the same fields:

| Field | Meaning |
| --- | --- |
| `sessionId` | `null` for an Unplanned session. |
| `minutes` | The ones logged, or else the planned ones; `null` when `incomplete`. |
| `title` | The Session type it was logged or will be done as; `null` when it was logged without one. |
| `status` | `"open"`, `"logged"`, `"skipped"` or, for a log without effort or Session type, `"incomplete"`. |
| `effort` | The one logged, or `null`. |

---

## GET /api/sessions/{sessionId}/{date}

One Session occurrence in its current state, re-evaluated now. Stores nothing.

### 200

```json
{
  "sessionId": "thu-boxing",
  "date": "2026-12-17",
  "day": "Thu 17 Dec",
  "time": "09:00",
  "minutes": 60,
  "title": "Boxing",
  "badge": "BO",
  "fixed": true,
  "exercises": [],
  "status": "open",
  "logged": null,
  "canLog": true,
  "canSkip": true,
  "change": null,
  "reduced": false,
  "adjustmentsNotShown": false,
  "sessionTypes": ["Conditioning", "Sparring", "Technique"],
  "demand": null,
  "types": [
    { "name": "Sparring", "demand": { "upperBodyImpact": "HIGH", "lowerBody": "MEDIUM", "systemic": "HIGH" } }
  ],
  "log": null,
  "prescription": [],
  "exchangedFrom": null,
  "eased": false,
  "removeSetChoices": [],
  "accumulation": [],
  "missingLogs": [
    {
      "day": "Thu 17 Dec",
      "time": "09:00",
      "discipline": "Boxing",
      "what": "effort and Session type",
      "sessionId": "thu-boxing",
      "date": "2026-12-17"
    }
  ],
  "adjustments": {
    "forThis": [],
    "other": []
  }
}
```

`accumulation` is only filled for an open, not started, non-fixed occurrence, e.g. on `sat-upper` after two logged Sparring Sessions:

```json
{ "axis": "UPPER_BODY_IMPACT", "label": "Upper body / impact", "recent": 2, "previous": 0, "sustained": false }
```

An occurrence with a proposal that changes it (`thu-full-body` after logging `thu-boxing` as Conditioning at effort 8; the Exchange proposed alongside is left out):

```json
{
  "sessionId": "thu-full-body",
  "date": "2026-12-17",
  "adjustments": {
    "forThis": [
      {
        "key": {
          "rule": "R3_SYSTEMIC",
          "lever": "CUT_INTENSITY",
          "occurrences": [
            { "sessionId": "thu-full-body", "date": "2026-12-17" }
          ]
        },
        "label": "Cut intensity",
        "occurrences": ["Thu 17 Dec Gym · Full Body"],
        "reason": "Boxing · Conditioning at effort 8 on Thu 09:00 was systemically hard: cut the intensity of Gym · Full Body.",
        "proposed": [
          { "name": "Back squat", "dose": "4 × 72% 1RM" },
          { "name": "Romanian deadlift", "dose": "3 × RIR 4" }
        ],
        "comparison": [
          { "name": "Back squat", "planned": "4 × 80% 1RM", "proposed": "4 × 72% 1RM" },
          { "name": "Romanian deadlift", "planned": "3 × RIR 2", "proposed": "3 × RIR 4" }
        ],
        "sessions": [
          { "sessionId": "thu-full-body", "date": "2026-12-17", "time": "17:00", "title": "Gym · Full Body" }
        ],
        "from": [{ "name": "Back squat", "sets": 4, "percent": 80.0, "reserve": null }],
        "to": [{ "name": "Back squat", "sets": 4, "percent": 72.0, "reserve": null }]
      }
    ],
    "other": []
  }
}
```

(Fields not repeated are as in the first example.)

| Field | Meaning |
| --- | --- |
| `status` | `"open"`, `"logged"` or `"skipped"`. |
| `logged` | E.g. `"effort 8, 60 min, Boxing · Conditioning · load 480"`; the SPA shows it as "Logged: …". `null` unless logged. |
| `canLog` | Open and started. `canSkip`: open. |
| `change` | `"Exchanged: planned as …"` or `"Adjusted: an accepted Adjustment changed the planned Prescription"`, or `null`. |
| `reduced` | The Athlete removed one set for this Session only; the SPA says "Adjusted: You removed one set for this Session only." |
| `adjustmentsNotShown` | A non-fixed occurrence before last week; the SPA says "Adjustments are not shown for occurrences before last week". |
| `sessionTypes` | Names of the Session types the log may choose; empty unless `fixed`. |
| `demand` | What its Session type demands on each axis (`LOW`, `MEDIUM`, `HIGH`); `null` when `fixed`, where `types` has one per Session type the log may choose. |
| `log` | `{ "effort", "minutes", "sessionType" }` as logged, or `null`. |
| `prescription` | The exercises as they will be done: `sets`, and either `percent` of the one-rep max or the reps in `reserve`; the other is `null`. |
| `exchangedFrom` | The Session type the Plan has, when an accepted exchange replaced it, or `null`. |
| `eased` | Whether an accepted cut changed its Prescription. |
| `removeSetChoices` | `[{ "exercise": "…", "name": "…", "dose": "…", "sets": 4 }]`: the exercises one set can be removed from, only while open and not started; send `exercise` to remove-set. |
| `accumulation` | The "Before this Session" evidence. Non-empty only while open and not started (`canSkip` and not `canLog`). `label` is the name of the axis; `sustained` is `previous >= 2`. |
| `missingLogs` | "Log first": Sessions to log before the engine proposes anything. `sessionId`/`date` are `null` for an incomplete log of an Unplanned session. |
| `adjustments.forThis` / `.other` | The proposals that change this occurrence, and the other proposals for the next 24 h. None is hidden. `key` is what accept and reject send back (ADR 0008); its first occurrence is the target. `label` is "Exchange", "Cut volume" or "Cut intensity". `occurrences` are display lines (the SPA joins them with " ⇄ "). `comparison` is empty unless the proposal changes this occurrence; then `proposed` pairs with it by position. `sessions` are the occurrences it changes, the target first; for a cut, `from` and `to` are the target's Prescription now and after it, paired by position. |

### 404

```json
{ "type": "about:blank", "title": "Not Found", "status": 404, "detail": "thu-boxing has no occurrence on 2026-12-18", "instance": "/api/sessions/thu-boxing/2026-12-18" }
```

---

## POST /api/sessions/{sessionId}/{date}/log

Logs the occurrence. For a Fixed session, either names a listed Session type or defines a new one in the same transaction.

### Request

```json
{ "effort": 8, "minutes": 60, "sessionType": "Conditioning" }
```

Defining a new Session type (Fixed sessions only):

```json
{
  "effort": 8,
  "minutes": 60,
  "newSessionType": { "name": "Pads", "systemic": "HIGH", "lowerBody": "MEDIUM", "upperBodyImpact": "HIGH" }
}
```

| Field | Rule |
| --- | --- |
| `effort` | Integer on the CR-10 scale, 0 to 10. |
| `minutes` | Integer, at least 1. |
| `sessionType` | Optional; a name from `sessionTypes`. Blank counts as absent. |
| `newSessionType` | Optional; levels are `LOW`, `MEDIUM` or `HIGH`. All fields blank or absent counts as absent. |

### 200

The occurrence with `status: "logged"`, e.g. `"logged": "effort 8, 60 min, Boxing · Conditioning · load 480"`.

### 400, checked in this order

Each row is the answer when it is the only problem. With several, the first row in this order answers. The occurrence's state (409) is checked after the Fixed-session row and before `minutes` 0 and `effort` 11.

| Input | `detail` |
| --- | --- |
| `effort` missing or `null` | `Choose an effort on the CR-10 scale, from 0 to 10.` |
| `minutes` missing or `null` | `Enter the minutes as a whole number.` |
| Both `sessionType` and `newSessionType` | `Choose a listed Session type or define a new one, not both.` |
| `sessionType` not listed | `Unknown Session type: Pads` |
| `newSessionType` on a non-Fixed session | `Only a Fixed session can define a new Session type here.` |
| `newSessionType` with a missing or unknown level | `Choose the Demand profile: low, medium or high on each axis.` |
| `newSessionType` with a blank name | `Name the Session type` |
| A Fixed session without a Session type | `thu-boxing on 2026-12-17 is a Fixed session: log its Session type` |
| `minutes` 0 | `minutes must be at least 1: 0` |
| `effort` 11 | `effort must be on the CR-10 scale: 11` |
| A body that is not readable JSON of this shape (malformed, wrong types) | `The request body could not be read.` |

### 409

| State | `detail` |
| --- | --- |
| Not started | `thu-boxing on 2026-12-17 has not started yet` |
| Skipped | `thu-boxing on 2026-12-17 is skipped, so it cannot be logged` |
| Already logged | `thu-boxing on 2026-12-17 is already logged` |

### 404 as for GET.

---

## POST /api/sessions/{sessionId}/{date}/correct

Replaces what was logged. The request, its `200` and its `400` answers are those of `log`; every field is sent again, not only the changed ones. Adjustments already decided stay as they are ([ADR 0005](../adr/0005-decided-adjustments-survive-plan-edits.md)); the proposals still open are evaluated again.

### 409

| State | `detail` |
| --- | --- |
| Not logged | `thu-boxing on 2026-12-17 is not logged, so it cannot be corrected` |

### 404 as for GET.

---

## POST /api/sessions/{sessionId}/{date}/not-done

"I didn't do it after all": the occurrence ends up skipped and its log, if any, is gone, in one transaction. No body. Sending it again changes nothing.

### 200

The occurrence with `status: "skipped"`.

### 404 as for GET.

---

## POST /api/sessions/{sessionId}/{date}/undo-skip

Opens a skipped occurrence again. No body. It changes nothing on an occurrence that is not skipped. A set removed before the skip stays removed.

### 200

The occurrence, with `status: "open"` when it was skipped.

### 404 as for GET.

---

## POST /api/sessions/{sessionId}/{date}/skip

Marks the occurrence as skipped ("I didn't do it" / "I won't do it"). No body.

### 200

The occurrence with `status: "skipped"`.

### 409

```json
{ "type": "about:blank", "title": "Conflict", "status": 409, "detail": "thu-boxing on 2026-12-17 is logged, so it cannot be skipped", "instance": "/api/sessions/thu-boxing/2026-12-17/skip" }
```

### 404 as for GET.

---

## POST /api/sessions/{sessionId}/{date}/remove-set

Removes one set from one exercise of this occurrence only; the recurring Plan stays the same.

### Request

```json
{ "exercise": ":dGh1LWZ1bGwtYm9keQAyMDI2LTEyLTE3AEd5bQBGdWxsIEJvZHkAMABCYWNrIHNxdWF0AExPV0VSX0JPRFkANABwZXJjZW50OjgwLjA=" }
```

`exercise` is a value from `removeSetChoices[].exercise`: an opaque token the SPA sends back unchanged.

### 200

The occurrence with `reduced: true` and the exercise's dose one set lower.

### 400

| Input | `detail` |
| --- | --- |
| `exercise` missing or blank | `Choose one exercise for this Session only.` |

### 409

| State | `detail` |
| --- | --- |
| No longer a choice (started, logged, skipped, already removed, unknown exercise) | `You can no longer remove a set from that exercise.` |

### 404 as for GET.

---

## POST /api/sessions/{sessionId}/{date}/adjustments/accept

Accepts the proposal named by `key`. The path names the occurrence the Athlete decides from; the answer is that occurrence.

### Request

```json
{
  "key": {
    "rule": "R3_SYSTEMIC",
    "lever": "CUT_INTENSITY",
    "occurrences": [{ "sessionId": "thu-full-body", "date": "2026-12-17" }]
  }
}
```

| Field | Values |
| --- | --- |
| `rule` | `R1_LOWER_BODY_CLASH`, `R2_UPPER_BODY_CLASH`, `R3_SYSTEMIC` |
| `lever` | `CUT_VOLUME`, `CUT_INTENSITY`, `EXCHANGE` |
| `occurrences` | At least one; the target first. Each needs both `sessionId` and `date`. |

### 200

The occurrence re-evaluated: the proposal is gone, and `change` says how it changed the occurrence when it was its target.

### 400

| Input | `detail` |
| --- | --- |
| An occurrence without `sessionId` or `date` | `each occurrence needs a planned Session id and a date` |
| No occurrences | `an Adjustment changes at least its target` |
| Unknown `rule` or `lever`, or an unreadable body | `The request body could not be read.` |

### 409

```json
{ "type": "about:blank", "title": "Conflict", "status": 409, "detail": "This Adjustment is no longer proposed", "instance": "/api/sessions/thu-full-body/2026-12-17/adjustments/accept" }
```

### 404 as for GET.

---

## POST /api/sessions/{sessionId}/{date}/adjustments/reject

Rejects the proposal named by `key`, with the Athlete's optional reason ("Why not?").

### Request

```json
{
  "key": {
    "rule": "R3_SYSTEMIC",
    "lever": "CUT_INTENSITY",
    "occurrences": [{ "sessionId": "thu-full-body", "date": "2026-12-17" }]
  },
  "reason": "I feel fresh today"
}
```

`reason` is optional. It is trimmed; blank counts as no reason. The server sets no length limit; the SPA's field allows 500 characters.

### 200, 400, 409, 404

As for accept. `409` has the same `detail`: `This Adjustment is no longer proposed`.
