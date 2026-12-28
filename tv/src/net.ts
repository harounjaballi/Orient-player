import { platform } from './platform.ts'

export class HttpError extends Error {
  constructor(readonly status: number) { super(`HTTP ${status}`); Object.setPrototypeOf(this, HttpError.prototype) }
}

/**
 * Dans une page web (VIDAA, navigateur), un serveur IPTV peut refuser les demandes venues d'un autre site.
 * outils/serveur.mjs les transmet alors à sa place. Une application installée n'en a pas besoin.
 */
let hasRelay = false
/** Le serveur de la playlist a refusé une demande directe : les chaînes passeront aussi par le relais en premier. */
export let needsRelay = false
export async function findRelay() {
  if (platform !== 'web' && platform !== 'vidaa') return
  hasRelay = await getText('/relais/ok', 3000).then((text) => text === 'oui', () => false)
}
export const relayed = (url: string): string | null => {
  const parts = /^(https?):\/\/(.+)$/i.exec(url)
  return hasRelay && parts ? `${location.origin}/relais/${parts[1].toLowerCase()}/${parts[2]}` : null
}

function send(url: string, timeout: number, body?: string, headers: { [name: string]: string } = {}): Promise<string> {
  return new Promise((resolve, reject) => {
    const request = new XMLHttpRequest()
    request.open(body === undefined ? 'GET' : 'POST', url)
    request.timeout = timeout
    for (const name of Object.keys(headers)) request.setRequestHeader(name, headers[name])
    request.onload = () => (request.status >= 200 && request.status < 300 ? resolve(request.responseText) : reject(new HttpError(request.status)))
    request.onerror = request.ontimeout = () => reject(new HttpError(0))
    request.send(body)
  })
}

function getText(url: string, timeout: number) { return send(url, timeout) }

export async function download(url: string, timeout = 60_000): Promise<string> {
  try {
    return await getText(url, timeout)
  } catch (error) {
    const other = relayed(url)
    if (!other || !(error instanceof HttpError) || error.status !== 0) throw error
    const text = await getText(other, timeout)
    needsRelay = true
    return text
  }
}

export const post = (url: string, body: unknown, headers: { [name: string]: string }) => send(url, 15_000, JSON.stringify(body), headers)
