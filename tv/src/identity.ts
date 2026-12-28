import { hardwareId, platform } from './platform.ts'
import { read, write } from './store.ts'

export type Identity = { mac: string; secret: string; code: string; key: string }

/** SHA-256 écrit ici : les télés ne donnent pas crypto.subtle à une application installée. */
export function sha256(text: string): number[] {
  const bytes = unescape(encodeURIComponent(text)).split('').map((c) => c.charCodeAt(0))
  const length = bytes.length * 8
  bytes.push(0x80)
  while (bytes.length % 64 !== 56) bytes.push(0)
  for (let i = 7; i >= 0; i--) bytes.push(Math.floor(length / Math.pow(256, i)) & 255)
  const k: number[] = [], h: number[] = []
  for (let n = 2; k.length < 64; n++) {
    let prime = true
    for (let d = 2; d * d <= n; d++) if (n % d === 0) { prime = false; break }
    if (!prime) continue
    const fraction = (x: number) => ((x - Math.floor(x)) * 4294967296) | 0
    if (h.length < 8) h.push(fraction(Math.pow(n, 1 / 2)))
    k.push(fraction(Math.pow(n, 1 / 3)))
  }
  const rotate = (x: number, n: number) => (x >>> n) | (x << (32 - n))
  for (let at = 0; at < bytes.length; at += 64) {
    const m: number[] = []
    for (let i = 0; i < 64; i++) {
      if (i < 16) m[i] = (bytes[at + i * 4] << 24) | (bytes[at + i * 4 + 1] << 16) | (bytes[at + i * 4 + 2] << 8) | bytes[at + i * 4 + 3]
      else {
        const a = m[i - 15], b = m[i - 2]
        m[i] = (m[i - 16] + (rotate(a, 7) ^ rotate(a, 18) ^ (a >>> 3)) + m[i - 7] + (rotate(b, 17) ^ rotate(b, 19) ^ (b >>> 10))) | 0
      }
    }
    const v = h.slice()
    for (let i = 0; i < 64; i++) {
      const t1 = (v[7] + (rotate(v[4], 6) ^ rotate(v[4], 11) ^ rotate(v[4], 25)) + ((v[4] & v[5]) ^ (~v[4] & v[6])) + k[i] + m[i]) | 0
      const t2 = ((rotate(v[0], 2) ^ rotate(v[0], 13) ^ rotate(v[0], 22)) + ((v[0] & v[1]) ^ (v[0] & v[2]) ^ (v[1] & v[2]))) | 0
      v.unshift((t1 + t2) | 0)
      v.pop()
      v[4] = (v[4] + t1) | 0
    }
    for (let i = 0; i < 8; i++) h[i] = (h[i] + v[i]) | 0
  }
  const out: number[] = []
  for (const word of h) out.push((word >>> 24) & 255, (word >>> 16) & 255, (word >>> 8) & 255, word & 255)
  return out
}

const hex = (bytes: number[]) => bytes.map((b) => (b < 16 ? '0' : '') + b.toString(16)).join('')

/** Même calcul que VirtualMacManager.codesFor sur Android. Ne jamais le changer : les activations y sont rattachées. */
export function identityFor(seed: string): Identity {
  const hash = sha256(seed)
  const six = (at: number) => String((((hash[at] << 16) | (hash[at + 1] << 8) | hash[at + 2]) % 900000) + 100000)
  const code = six(3)
  return {
    mac: '00:1A:79:' + [0, 1, 2].map((i) => hex([hash[i]])).join(':').toUpperCase(),
    secret: hex(sha256('secret-' + seed)), code: code.slice(0, 3) + '-' + code.slice(3), key: six(6)
  }
}

function randomSeed(): string {
  const values = new Uint8Array(16)
  crypto.getRandomValues(values)
  const bytes: number[] = []
  for (let i = 0; i < 16; i++) bytes.push(values[i])
  return hex(bytes)
}

export async function loadIdentity(): Promise<Identity> {
  let seed = read<string>('seed', '')
  if (!seed) {
    seed = `orient-${platform}-${(await hardwareId()) || randomSeed()}`
    write('seed', seed)
  }
  return identityFor(seed)
}

/** Deux télés ont reçu la même adresse MAC (très rare) : celle-ci en prend une autre. */
export function changeIdentity(): Identity {
  const seed = read<string>('seed', '') + '+'
  write('seed', seed)
  return identityFor(seed)
}
