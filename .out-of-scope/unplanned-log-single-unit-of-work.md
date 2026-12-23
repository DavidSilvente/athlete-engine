# Define a new Session type and log its Unplanned session in one unit of work

Logging an Unplanned session with a new Session type writes in two steps, and we do not plan to
merge them into one transaction.

## How it works today

`Logbook.logUnplanned` first validates the log (it has started, effort on the CR-10 scale, minutes,
no clash with a Session type of the same name and another Demand profile). Then it calls
`AthleteRepository.defineSessionType`, which adds the Session type and, when new, its Discipline.
Last it calls `LoggedSessionRepository.save`. Each repository method runs in its own transaction.

Invalid input is refused before anything is defined. Only a `save` that fails after a successful
definition leaves a partial write: a Session type (and maybe a Discipline) with no Logged session.

## Why this is out of scope

The partial write is harmless. An unused Session type only appears as one more option in the
Unplanned session form, and the next log can use it. It adds no load, is no Missing log, and no
Adjustment rule reads it. The Javadoc of `logUnplanned` records this.

The ways to make it one unit cost more than the risk they remove:

- **A repository method that both defines and saves** couples two ports
  (`AthleteRepository` and `LoggedSessionRepository`) for one use case.
- **A transaction boundary around the `Logbook` call** puts transaction handling in the web adapter,
  or makes the engine aware of transactions. Today it knows only its ports.

The app is a modular monolith (ADR 0003) for a single Athlete (ADR 0004). A `save` that fails after
validation passed means the database is down, not a race between Athletes.

Reconsider this if a partial write ever becomes harmful. For example, a new Discipline could change
how the engine evaluates load. #74 (the Discipline priority of a Discipline created while logging)
may lead there. Or another writer could appear that relies on Session types having been used.

## Prior requests

- #71: "Define a new Session type and save its Unplanned session in one unit of work (#7 review)"
