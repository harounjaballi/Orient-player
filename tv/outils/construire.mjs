// Fabrique les trois versions dans tv/dist : tizen (dossier), webos (dossier et .ipk), vidaa (dossier à héberger).
import { build } from 'esbuild'
import { execFileSync } from 'node:child_process'
import { cpSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('..', import.meta.url))
const version = readFileSync(root + 'VERSION', 'utf8').trim()
const define = {
  VERSION: version,
  // Valeurs publiques, déjà présentes dans chaque APK : l'accès aux données est contrôlé par la base.
  SUPABASE_URL: process.env.SUPABASE_URL || 'https://isjuqfywlzwarxfdskjn.supabase.co',
  SUPABASE_KEY: process.env.SUPABASE_ANON_KEY || 'sb_publishable_4Zn2Sv3H_gwRVTrLGWU8Vg_34WSRWqZ',
  REALTIME_URL: process.env.REALTIME_URL || '', // seulement pour les essais
  CLIENT_SITE: process.env.CLIENT_SITE_URL || 'https://orient-player-client.vercel.app'
}

rmSync(root + 'dist', { recursive: true, force: true })
for (const name of ['tizen', 'webos', 'vidaa']) {
  const out = `${root}dist/${name}/`
  mkdirSync(out, { recursive: true })
  await build({
    entryPoints: [root + 'src/main.ts'], outfile: out + 'app.js', bundle: true, minify: true, charset: 'utf8', logLevel: 'warning',
    target: ['chrome53'], // webOS 4, 2018
    define: Object.fromEntries(Object.entries(define).map(([key, value]) => [key, JSON.stringify(value)]))
  })
  cpSync(root + 'public/style.css', out + 'style.css')
  cpSync(root + '../app/src/main/res/font/plus_jakarta_sans.ttf', out + 'police.ttf')
  for (const [tab, art] of [['live', 'live_tv'], ['movie', 'movies'], ['series', 'series'], ['radio', 'radios'], ['favorites', 'favorites'], ['search', 'search']]) cpSync(`${root}../app/src/main/res/drawable/card_art_${art}.png`, `${out}carte_${tab}.png`)
  cpSync(root + '../app/src/main/res/font/reem_kufi_bold.ttf', out + 'marque.ttf')
  cpSync(root + 'public/logo.png', out + 'logo.png')
  cpSync(root + '../app/src/main/res/drawable/img_orient_hero_cinema.webp', out + 'cinema.webp')
  const page = readFileSync(root + 'public/index.html', 'utf8')
    .replace('<!--MARQUE-->', name === 'tizen' ? '<script src="$WEBAPIS/webapis/webapis.js"></script>' : '<link rel="icon" href="icon.png">')
    .replace('<!--VIDEO-->', name === 'tizen' ? '<object type="application/avplayer"></object>' : '')
  writeFileSync(out + 'index.html', page)
  for (const size of name === 'webos' ? ['', '130'] : ['']) cpSync(`${root}public/icon${size || (name === 'webos' ? '80' : '512')}.png`, `${out}icon${size}.png`)
  if (name === 'vidaa') {
    cpSync(root + 'node_modules/hls.js/dist/hls.min.js', out + 'hls.js')
    cpSync(root + 'node_modules/mpegts.js/dist/mpegts.js', out + 'mpegts.js')
  }
}
writeFileSync(root + 'dist/tizen/config.xml', readFileSync(root + 'paquets/tizen/config.xml', 'utf8').replace('version="VERSION"', `version="${version}"`))
writeFileSync(root + 'dist/webos/appinfo.json', readFileSync(root + 'paquets/webos/appinfo.json', 'utf8').replace('VERSION', version))
execFileSync(process.execPath, [root + 'node_modules/@webos-tools/cli/bin/ares-package.js', '--no-minify', '-o', root + 'dist', root + 'dist/webos'], { stdio: 'inherit' })
console.log(`Orient Player TV ${version} : dist/tizen, dist/webos + .ipk, dist/vidaa`)
