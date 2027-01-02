# Athlete Engine

A training decision engine that adjusts an athlete's existing multi-discipline plan based on the load they actually accumulate.

## Language

### Athlete and training

**Athlete**:
A person who trains in two or more Disciplines and follows a Plan.
_Avoid_: User, client, trainee

**Discipline**:
A distinct mode of training the Athlete practises, such as strength training or boxing. No Discipline is privileged in the model. Its name is unique among the Athlete's Disciplines, ignoring case.
_Avoid_: Sport, activity, modality

**Session**:
A single, bounded bout of training in exactly one Discipline, on a given day and time.
_Avoid_: Workout, class, training

**Session type**:
The kind of Session within a Discipline, such as Lower or Upper for strength, or Sparring or Technique for boxing. Its name is unique within its Discipline, ignoring case: naming one again in another case means the existing one.
_Avoid_: Category, tag, focus

**Demand profile**:
The qualitative demand (low, medium or high) a Session type places on each of three axes: systemic, lower body, and upper body/impact. Set by the Athlete when defining the Session type.
_Avoid_: Fatigue score, intensity, cost

**Fixed session**:
A Session whose day and time are set by someone other than the Athlete (a coach, a club timetable) and that the engine cannot move.
_Avoid_: Locked session, mandatory session

**Unplanned session**:
A Session the Athlete logs that was not in the Plan. It counts toward recent load like any other Session. The Athlete logs at most one Unplanned session per start, to the minute: another one with the same start is the same Session logged again.
_Avoid_: Extra session, ad-hoc workout

**Logged session**:
A Session the Athlete has recorded as done, with its effort rating, its duration and, when not known beforehand, its Session type. The Athlete may correct the log of a planned Session, or mark it as not done after all; Decided Adjustments stay as they are.
_Avoid_: Entry, record, workout log

**Missing log**:
A Session that started within the look-back window before now and whose effort rating or Session type the Athlete has not yet logged. This window is measured from now, not from a planned Session. While one exists, the engine proposes no Adjustments and asks for the log instead.
_Avoid_: Incomplete session, pending session

**Skipped session**:
A Session occurrence the Athlete marks as not done, before or after its time. It adds no load, is never a Missing log, and the engine neither adjusts it nor exchanges with it. A Session occurrence is either logged or skipped, never both. The Athlete may undo the skip, which opens the occurrence again. Like a Decided Adjustment, it stays with its Session occurrence through Plan edits and lapses if that occurrence leaves the Plan.
_Avoid_: Missed session, cancelled session

### Load

**Session load**:
The internal load of one Session: the Athlete's post-session effort rating (CR-10) multiplied by its duration in minutes, in arbitrary units.
_Avoid_: sRPE score, strain, training load (when meaning one Session)

**Hard session**:
A Logged session whose effort rating reaches the Athlete's threshold for hard and whose start falls within the look-back window measured back from the planned Session's start, including the exact boundary. Hardness is judged against each planned Session: the threshold is raised when the planned Session's Discipline outranks the recent Session's in the Discipline priority.
_Avoid_: Intense session, heavy session, tough session

### Planning

**Plan**:
The week of Sessions (Monday to Sunday) the Athlete intends to do, repeated every week until the Athlete edits it. Authored by the Athlete or their coach, never by the engine. Editing a Session, even its day or Session type, keeps it the same Session; only removing it ends it. An edit applies from the moment it is made and never rewrites the past: a Session occurrence that starts before the edit keeps the Plan as it was then, and the Athlete corrects past occurrences only by logging or skipping them. Each edit makes a new Plan version, in force from that moment until the next edit; before the first one nothing was planned.
_Avoid_: Program, routine, schedule

**Session occurrence**:
One dated instance of a Session in the Plan, in a particular week (e.g. this week's Thursday Full Body), identified by that Session and its date, whatever the Session's current content. It starts with the Session type and Prescription of the Plan as it was at its start; an accepted Adjustment changes its Effective content, never the Plan.
_Avoid_: Scheduled session, slot, instance

**Effective content**:
The Session type and Prescription a non-fixed Session occurrence will actually hold: the Plan's as it was at the occurrence's start, then any accepted exchange (taking the partner's content from that same Plan), then accepted cuts applied in acceptance order. Adjustment rules evaluate Effective content, never the Plan's.
_Avoid_: Current content, adjusted session

**Evaluated span**:
The three weeks, Monday to Sunday, that the engine evaluates around now: last week, this week and next week. Only Session occurrences in it have Effective content; an older one is shown with the Plan's content as it was at its start, without its accepted Adjustments.
_Avoid_: Window (the look-back window is a different, shorter span), horizon, evaluation period

**Prescription**:
The exercises, sets and target intensity planned for a non-fixed Session. Fixed sessions have no Prescription, only a day, time and duration.
_Avoid_: Workout template, routine

**Body region**:
The part of the body an exercise in a Prescription mainly loads: lower body or upper body.
_Avoid_: Muscle group, body part

**Adjustment**:
A change the engine proposes, with its reason, to a planned, non-fixed Session in response to recent load. The Athlete accepts or rejects it. "Reject" means only this decision of the Athlete; input the engine refuses is invalid input, not rejected.
_Avoid_: Recommendation, suggestion, modification

**Decided Adjustment**:
An Adjustment the Athlete has accepted or rejected; a proposal is not one until then, and is never stored (ADR 0008). The engine never proposes a decided Adjustment again, and only accepted ones change Effective content. A rejected exchange blocks more than its own pairing: the engine proposes no other exchange of that Session occurrence, with any partner, and the partner stays free for other occurrences. It stays with its Session occurrence through Plan edits, and lapses if that occurrence leaves the Plan. An accepted exchange stays with each of its two occurrences on its own: an occurrence keeps it while the Plan as it was at that occurrence's start still has the partner, not Fixed, on the partner's day. A rejected exchange lapses only with the occurrence it targeted: its partner leaving the Plan does not reopen exchanges of that occurrence.
_Avoid_: Resolved adjustment, answered adjustment

**Acceptance order**:
The order in which the Athlete accepted their Adjustments, one decision after another, whatever time each decision records. Accepted cuts on one Session occurrence apply in it.
_Avoid_: Decision time order, chronological order

**Acceptance rate**:
Of the Adjustments targeting a week's Session occurrences that the Athlete decided, the share they accepted. Proposals not yet decided never count; Decided Adjustments that later lapsed still do.
_Avoid_: Hit rate, approval rate

**Adherence**:
Of a week's Session occurrences planned so far (started, or skipped beforehand), Fixed ones included, the share the Athlete logged. A Skipped session counts as planned but not completed; Unplanned sessions do not count.
_Avoid_: Compliance, completion rate

**Adjustment rule**:
An explicit, explainable condition that, given recent Sessions, produces an Adjustment and its reason.
_Avoid_: Heuristic, policy, algorithm

**Rule settings**:
An Athlete's own parameters for the shared Adjustment rules: which rules are active, the effort thresholds (for a hard Session, its raised value under Discipline priority, and for the systemic rule), the look-back window, which Levers each demand axis allows, and how much each Lever cuts.
_Avoid_: Preferences, config, custom rules

**Lever**:
One kind of change an Adjustment may make to a Prescription: reducing volume, reducing intensity, or exchanging Session types with a later planned Session of the same week (days and times stay put). Moving or skipping a Session is not a Lever; those stay with the Athlete.
_Avoid_: Knob, action, option

**Discipline priority**:
The Athlete's current ranking of their Disciplines, deciding which one yields first when load is high. It is set by the Athlete and can change over time. It may rank only some Disciplines: one the Athlete has not ranked outranks none and is outranked by none, as the engine never infers a priority the Athlete has not stated. A new Discipline, including one defined while logging an Unplanned session, starts unranked until the Athlete ranks it.
_Avoid_: Main sport, focus, goal
