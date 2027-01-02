/** How a Session felt: the words the Athlete reads instead of the CR-10 effort behind them. */
export type Feel = 'Suave' | 'Normal' | 'Duro' | 'A tope'

// The cuts are the engine's default thresholds: 7 is a Hard session, 8 a systemically hard one.
export const feelOf = (effort: number): Feel =>
  effort <= 3 ? 'Suave' : effort <= 6 ? 'Normal' : effort <= 7 ? 'Duro' : 'A tope'

/** Whether a Session felt "Duro" or "A tope". */
export const feltHard = (effort: number) => ['Duro', 'A tope'].includes(feelOf(effort))

/** The words, with the effort each one saves and how it felt while training. */
export const feels: { feel: Feel; effort: number; hint: string }[] = [
  { feel: 'Suave', effort: 3, hint: 'Podía hablar sin parar' },
  { feel: 'Normal', effort: 5, hint: 'Me costaba hablar' },
  { feel: 'Duro', effort: 7, hint: 'Solo palabras sueltas' },
  { feel: 'A tope', effort: 9, hint: 'No podía más' },
]
