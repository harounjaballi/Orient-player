// Pour les essais : ouvre l'application dans un navigateur de PC ou sur une télé VIDAA du même Wi-Fi.
// Usage : node serveur.mjs [port]. À arrêter après l'essai : tout appareil du Wi-Fi peut s'en servir.
import { exec } from 'node:child_process'
import { createReadStream, existsSync, statSync } from 'node:fs'
import http from 'node:http'
import https from 'node:https'
import { networkInterfaces } from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const folder = [path.join(here, 'vidaa'), path.join(here, '../dist/vidaa')].find((item) => existsSync(item))
if (!folder) { console.error('Dossier « vidaa » introuvable : placez ce fichier à côté de lui.'); process.exit(1) }
const port = Number(process.argv[2]) || 8080
const types = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8', '.png': 'image/png', '.ttf': 'font/ttf', '.webp': 'image/webp' }

const relayPath = (address, base) => {
  const next = new URL(address, base)
  return /^https?:$/.test(next.protocol) ? `/relais/${next.protocol.slice(0, -1)}/${next.host}${next.pathname}${next.search}` : address
}

/** Demande la liste ou la chaîne à la place du navigateur, qui n'a pas le droit d'interroger un autre site. */
function relay(request, response) {
  const [, scheme, rest] = /^\/relais\/(https?)\/(.+)$/.exec(request.url) || []
  if (!rest || request.method !== 'GET') { response.writeHead(404); return response.end() }
  let target
  try { target = new URL(`${scheme}://${rest}`) } catch { response.writeHead(400); return response.end() }
  const headers = { 'user-agent': 'OrientPlayer/TV' }
  if (request.headers.range) headers.range = request.headers.range
  const upstream = (scheme === 'https' ? https : http).get(target, { headers }, (answer) => {
    const out = { 'content-type': answer.headers['content-type'] || 'application/octet-stream', 'cache-control': 'no-store' }
    for (const name of ['content-length', 'content-range', 'accept-ranges']) if (answer.headers[name]) out[name] = answer.headers[name]
    if (answer.headers.location) out.location = relayPath(answer.headers.location, target)
    // Une liste HLS donne l'adresse de ses morceaux : ils doivent passer par ici aussi.
    if (answer.statusCode === 200 && (/mpegurl/i.test(out['content-type']) || /\.m3u8$/i.test(target.pathname))) {
      const parts = []
      answer.on('data', (part) => parts.push(part))
      answer.on('end', () => {
        delete out['content-length']
        const text = Buffer.concat(parts).toString('utf8').split('\n').map((line) =>
          line.trim() && !line.startsWith('#') ? relayPath(line.trim(), target) : line.replace(/URI="([^"]+)"/g, (_, uri) => `URI="${relayPath(uri, target)}"`)).join('\n')
        response.writeHead(200, out)
        response.end(text)
      })
      return
    }
    response.writeHead(answer.statusCode, out)
    answer.pipe(response)
  })
  upstream.on('error', () => { if (!response.headersSent) response.writeHead(502); response.end() })
  response.on('close', () => upstream.destroy())
}

http.createServer((request, response) => {
  const url = request.url.split('?')[0]
  if (url === '/relais/ok') return response.end('oui')
  if (url.startsWith('/relais/')) return relay(request, response)
  const file = path.join(folder, path.normalize(url === '/' ? '/index.html' : decodeURIComponent(url)))
  if (!file.startsWith(folder + path.sep) || !existsSync(file) || !statSync(file).isFile()) { response.writeHead(404); return response.end() }
  response.writeHead(200, { 'content-type': types[path.extname(file)] || 'application/octet-stream', 'cache-control': 'no-store' })
  createReadStream(file).pipe(response)
}).on('error', (error) => {
  console.error(error.code === 'EADDRINUSE' ? '\nUNE ANCIENNE VERSION EST ENCORE OUVERTE.\nFermez toutes les autres fenetres noires, puis recommencez.\n' : error.message)
  process.exit(1)
}).listen(port, () => {
  if (process.argv.includes('ouvrir')) exec(`start "" http://localhost:${port}`)
  console.log(`Sur ce PC :  http://localhost:${port}`)
  for (const list of Object.values(networkInterfaces())) for (const item of list || []) if (item.family === 'IPv4' && !item.internal) console.log(`Sur la télé : http://${item.address}:${port}`)
})
