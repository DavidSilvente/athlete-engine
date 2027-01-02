# Discipline priority API

`GET` and `POST /api/priority`, for the SPA's `/app/priority`. The conventions (401, CSRF header, Problem Details) are those of [session-loop.md](session-loop.md). `DisciplineRanking` holds the rules.

## GET /api/priority

The ranked Disciplines highest first, then the unranked ones by name.

### 200

```json
{ "disciplines": [{ "discipline": "Gimnasio", "rank": 1 }, { "discipline": "Boxeo", "rank": null }] }
```

## POST /api/priority

Replaces the ranking. A `rank` of `null` leaves the Discipline unranked, and so does leaving it out. Ranks need not be consecutive.

### Request

```json
{ "disciplines": [{ "discipline": "Boxeo", "rank": 2 }, { "discipline": "Gimnasio", "rank": 1 }] }
```

### 200

The saved state, as for `GET`. A new ranking can change proposals, so Home, occurrences and the Plan are stale.

### 400, nothing stored

| Input | `detail` |
| --- | --- |
| `disciplines` missing, or a `null` entry | `Choose a rank for each Discipline, or leave it unranked.` |
| `rank` below 1 or above the number of entries | `Choose a rank for each Discipline, or leave it unranked.` |
| Two entries with the same rank | `Give each ranked Discipline its own rank.` |
| A ranked entry without `discipline` | `Name the Discipline` |
| A ranked Discipline the Athlete does not have | `Unknown Discipline: Chess` |
| One Discipline ranked twice | `a Discipline is ranked twice: ` followed by the ranking sent |
| A body that is not readable JSON of this shape, e.g. `"rank": "1"` | `The request body could not be read.` |
