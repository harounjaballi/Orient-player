export type Key = 'up' | 'down' | 'left' | 'right' | 'ok' | 'back' | 'chup' | 'chdown' | 'play' | 'pause' | 'playpause' | 'stop' | 'forward' | 'rewind' | '0' | '1' | '2' | '3' | '4' | '5' | '6' | '7' | '8' | '9'

/** Codes de Samsung, LG, Hisense et d'un clavier de PC réunis : ils ne se contredisent pas. */
const CODES: { [code: number]: Key } = {
  37: 'left', 38: 'up', 39: 'right', 40: 'down', 13: 'ok',
  8: 'back', 27: 'back', 461: 'back', 10009: 'back',
  33: 'chup', 34: 'chdown', 427: 'chup', 428: 'chdown',
  415: 'play', 19: 'pause', 10252: 'playpause', 413: 'stop', 417: 'forward', 412: 'rewind'
}

export function keyOf(event: { keyCode: number }): Key | null {
  const code = event.keyCode
  if (code >= 48 && code <= 57) return String(code - 48) as Key
  if (code >= 96 && code <= 105) return String(code - 96) as Key
  return CODES[code] || null
}
