import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { readdirSync, readFileSync } from 'node:fs'
import test from 'node:test'
import { build } from 'esbuild'

const src = new URL('../src/', import.meta.url).pathname
globalThis.navigator ??= { userAgent: '', language: 'fr' }
globalThis.window = globalThis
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

test('aucun texte sans traduction', async () => {
  const { TEXTS } = await load('i18n.ts')
  const code = readdirSync(src).filter((name) => name !== 'i18n.ts').map((name) => readFileSync(src + name, 'utf8')).join('\n')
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
  for (const recent of [/display:\s*grid/, /\bgap:/, /\binset:/, /aspect-ratio/, /clamp\(|[^-]min\(|[^-]max\(/, /:focus-visible/, /var\(/]) assert.equal(recent.test(css), false, String(recent))
})
