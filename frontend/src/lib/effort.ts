/** How a Session felt: the words the Athlete reads instead of the CR-10 effort behind them. */
export type Feel = 'Suave' | 'Normal' | 'Duro' | 'A tope'

// The cuts are the engine's default thresholds: 7 is a Hard session, 8 a systemically hard one.
export const feelOf = (effort: number): Feel =>
  effort <= 3 ? 'Suave' : effort <= 6 ? 'Normal' : effort <= 7 ? 'Duro' : 'A tope'

/** Whether a Session felt "Duro" or "A tope". */
export const feltHard = (effort: number) => ['Duro', 'A tope'].includes(feelOf(effort))
