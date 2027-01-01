import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { readdirSync, readFileSync } from 'node:fs'
import test from 'node:test'
import { build } from 'esbuild'

const src = new URL('../src/', import.meta.url).pathname
globalThis.navigator ??= { userAgent: '', language: 'fr' }
globalThis.window = globalThis
globalThis.document ??= { createElement: () => ({}), body: { classList: { toggle() {} } } }
async function load(name) {
  const out = await build({ entryPoints: [src + name], bundle: true, write: false, format: 'esm', define: { SUPABASE_URL: '""', SUPABASE_KEY: '""' } })
  return import('data:text/javascript;base64,' + Buffer.from(out.outputFiles[0].contents).toString('base64'))
}

test('même calcul que sur Android (IdentityTest.kt)', async () => {
  const { identityFor, sha256 } = await load('identity.ts')
  for (const text of ['', 'abc', 'é'.repeat(70), 'x'.repeat(55), 'x'.repeat(56), 'x'.repeat(64)]) {
    assert.equal(Buffer.from(sha256(text)).toString('hex'), createHash('sha256').update(text).digest('hex'))
  }
  const id = identityFor('orient-0123456789abcdef-board-modele')
  assert.deepEqual([id.mac, id.code, id.key], ['00:1A:79:43:A2:A4', '280-937', '380241'])
  assert.equal(id.secret.length, 64)
})

test('lecture d’une liste M3U', async () => {
  const { parseM3u, xtreamOf } = await load('catalog.ts')
  const { channels, titles, episodes } = parseM3u('#EXTM3U\r\n#EXTINF:-1 tvg-logo="http://l/1.png" group-title="Sport, HD",Match 1, le direct\r\nhttp://s/1.ts\r\n#EXTINF:-1 group-title="Films",Un film\nhttp://s/movie/u/p/2.mkv\n#EXTINF:-1 group-title="Séries",Ma série S01 E02\nhttp://s/series/u/p/9.mp4\n#EXTINF:-1 group-title="Séries",Ma série S01 E01\nhttp://s/series/u/p/8.mp4\n#EXTVLCOPT:x\n#EXTINF:-1,Sans groupe\nhttp://s/3.m3u8')
  assert.deepEqual(channels.map((c) => [c.name, c.category, c.logo, c.urls[0]]), [['Match 1, le direct', 'Sport, HD', 'http://l/1.png', 'http://s/1.ts'], ['Sans groupe', 'Autres', '', 'http://s/3.m3u8']])
  assert.deepEqual(titles.map((item) => [item.kind, item.name, item.url]), [['movie', 'Un film', 'http://s/movie/u/p/2.mkv'], ['series', 'Ma série', '']])
  assert.deepEqual(episodes[titles[1].key].map((item) => item.number), [1, 2])
  assert.deepEqual(xtreamOf({ protocol: 'M3U', server_url: 'http://s.tv:80/get.php?username=jean&password=a%26b&type=m3u_plus' }), { server: 'http://s.tv:80', username: 'jean', password: 'a&b' })
  assert.equal(xtreamOf({ protocol: 'M3U', server_url: 'http://s.tv/liste.m3u' }), null)
  assert.equal(xtreamOf({ protocol: 'XTREAM', server_url: 's.tv:8080/', username: 'u', password: 'p' }).server, 'http://s.tv:8080')
})

test('cases du guide mises bout à bout', async () => {
  const { cellsBetween } = await load('guide.ts')
  const program = (title, start, end) => ({ title, text: '', start, end })
  const cells = cellsBetween([program('B', 50, 80), program('A', 5, 30), program('B encore', 60, 90)], 10, 100)
  assert.deepEqual(cells.map((cell) => [cell.start, cell.end, cell.program && cell.program.title]), [[5, 30, 'A'], [30, 50, null], [50, 80, 'B'], [80, 90, 'B encore'], [90, 100, null]])
})

test('radios et langues des pistes', async () => {
  const { parseStations } = await load('radios.ts')
  const stations = parseStations(JSON.stringify([{ stationuuid: 'a', name: ' Mosaïque ', country: 'Tunisia', tags: 'pop,info,,a,b', codec: 'MP3', bitrate: 128, url_resolved: 'http://r/1' }, { url_resolved: '' }]))
  assert.deepEqual(stations, [{ id: 'a', name: 'Mosaïque', country: 'Tunisia', genre: 'pop • info • a', quality: 'MP3 • 128 kbps', logo: '', url: 'http://r/1' }])
  const { isInLanguage, arranged, visible } = await load('options.ts')
  assert.deepEqual([isInLanguage('ar', 'Track 1 - [Arabic]'), isInLanguage('fr', 'fre'), isInLanguage('fr', 'freedom')], [true, true, false])
  assert.deepEqual(arranged(['a', 'b', 'c'], { order: ['c', 'x', 'a'], hidden: [] }), ['c', 'a', 'b'])
  assert.deepEqual([visible(['a', 'b'], { order: [], hidden: ['a'] }), visible(['a'], { order: [], hidden: ['a'] })], [['b'], ['a']])
})

test('aucun texte sans traduction', async () => {
  const { TEXTS } = await load('i18n.ts')
  const code = readdirSync(src).filter((name) => name !== 'i18n.ts' && name !== 'options.ts').map((name) => readFileSync(src + name, 'utf8')).join('\n')
  const used = new Set()
  for (const call of code.matchAll(/\bt\(([^\n]*)/g)) for (const text of call[1].matchAll(/'([^']{3,})'/g)) if (/^[A-ZÀ-Þ]/.test(text[1]) && /[a-zà-ÿ]/.test(text[1])) used.add(text[1])
  for (const text of code.matchAll(/CatalogError\('([^']+)'\)|label: '([^']+)'|^\s*[:?].*'([A-ZÀ-Þ][^']{12,})'/gm)) used.add(text[1] || text[2] || text[3])
  const missing = [...used].filter((text) => !TEXTS[text] && !/^(Bearer|Content)/.test(text))
  assert.deepEqual(missing, [])
  for (const [text, both] of Object.entries(TEXTS)) assert.equal(both.every((other) => other && other.includes('%1') === text.includes('%1')), true, text)
})

test('le code et le style restent lisibles par une télé de 2018 (Chromium 53)', async () => {
  const out = await build({ entryPoints: [src + 'main.ts'], bundle: true, write: false, target: ['chrome53'], define: { SUPABASE_URL: '""', SUPABASE_KEY: '""', VERSION: '""', CLIENT_SITE: '""' }, logLevel: 'silent' })
  assert.deepEqual(out.warnings, [])
  const code = out.outputFiles[0].text
  for (const recent of [/\\p\{/, /\(\?<[=!]/, /\.padStart\(/, /\.flatMap\(/, /Object\.(entries|values|fromEntries)\(/, /\.at\(/, /\.replaceAll\(/, /\bglobalThis\b/, /\.finally\(/, /AbortController/, /\bfetch\(/, /\.replaceChildren\(/]) assert.equal(recent.test(code), false, String(recent))
  const css = readFileSync(new URL('../public/style.css', import.meta.url), 'utf8')
  for (const recent of [/display:\s*grid/, /\bgap:/, /\binset:/, /aspect-ratio/, /clamp\(|[^-]min\(|[^-]max\(/, /:focus-visible/]) assert.equal(recent.test(css), false, String(recent))
})

test('le format de chaîne le plus rapide d’abord, retenu pour chaque serveur', async () => {
  const kept = {}
  globalThis.localStorage = { getItem: (key) => kept[key] ?? null, setItem: (key, value) => { kept[key] = value } }
  const { fastestFirst, formatWorked, isUnproven } = await load('formats.ts')
  const urls = ['http://a.tv/live/u/p/1.m3u8', 'http://a.tv/live/u/p/1.ts'], [hls, ts] = urls
  assert.deepEqual(fastestFirst(urls), [ts, hls])
  assert.deepEqual(fastestFirst(['http://a.tv/1.m3u8']), ['http://a.tv/1.m3u8'])
  assert.equal(isUnproven(ts), true)
  formatWorked(hls, true)
  assert.deepEqual(fastestFirst(urls), [ts, hls]) // une chaîne ne suffit pas
  formatWorked(hls, true)
  assert.deepEqual(fastestFirst(urls), urls)
  assert.deepEqual(fastestFirst(urls.map((url) => url.replace('a.tv', 'b.tv')))[0], 'http://b.tv/live/u/p/1.ts')
  formatWorked(hls, false)
  assert.deepEqual(fastestFirst(urls), urls)
  formatWorked(ts, true)
  assert.deepEqual(fastestFirst(urls), [ts, hls])
  assert.equal(isUnproven(ts), false)
})
