import type { Level } from '@/api/types'

// What is entered in NewSessionTypeFields.
export type NewType = { name: string; systemic: string; lowerBody: string; upperBodyImpact: string }

export const emptyNewType: NewType = {
  name: '',
  systemic: '',
  lowerBody: '',
  upperBodyImpact: '',
}

/** The fields filled in, as the API takes them; undefined when none is. */
export function newSessionType<T extends NewType>(entered: T) {
  const filled = Object.entries(entered).filter(([, value]) => value.trim() !== '')
  if (filled.length === 0) return undefined
  return Object.fromEntries(filled) as { [K in keyof T]?: K extends 'name' ? string : Level }
}
