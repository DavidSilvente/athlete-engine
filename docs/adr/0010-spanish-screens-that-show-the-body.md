# The screens speak Spanish and show the body, not the engine's numbers

**Status: accepted, in progress.** Hoy, Mi cuerpo, Mi semana and the screens of one Session follow it; the Unplanned session, the Plan and the Discipline priority stay in English until their turn. Extends [ADR 0009](0009-react-spa-over-a-json-api.md).

The Athlete could not tell what the app was saying. Screens repeated the engine's own terms and numbers ("effort 8 · load 480", "systemically hard"), which the rules need and a person does not. The SPA now has three places: Hoy (what is next), Mi cuerpo (what training is doing to the body) and Mi semana (what was done and what comes). A figure coloured by zone replaces the numbers.

- **The API sends facts and the SPA words them.** The display text of ADR 0009 is English and written in Java. For the redesigned screens the API adds the facts behind it (codes, dates, minutes, levels), and the SPA holds the Spanish text. An English field is removed once no screen reads it.
- **Four words stand for the effort.** Suave is 0-3, Normal 4-6, Duro 7 and A tope 8-10; picking one saves 3, 5, 7 or 9. Correcting only the minutes keeps the effort logged. The cuts are the default thresholds of the rules: 7 makes a Hard session and 8 a systemically hard one. The stored effort stays CR-10.
- **The figure shows load received, never recovery.** It colours the three demand axes with the hard and moderate levels of the weekly stats. A percentage of recovery would be the opaque score that [ADR 0001](0001-explicit-rules-over-fatigue-model.md) rejects.

## Considered options

- **Translate the text in Java**: fewer changes to the SPA, but each screen's wording would stay split between two languages and two builds.
- **Colour individual muscles**: more detail, but the engine knows a Body region and three axes, not muscles. It needs muscles per exercise and per Session type first.

## Consequences

- Names the Athlete stored, such as "Boxing · Conditioning", are data and appear as they are.
- An Athlete who changes the thresholds in the Rule settings keeps these four words. The weekly colours follow the setting, so a "Normal" Session can then be red there; the log form and its result paint with the default thresholds.
- `GLOSSARY.md` keeps the English terms of the code, the API and the documentation.
