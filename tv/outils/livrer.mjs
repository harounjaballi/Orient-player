// Range les trois versions et leur mode d'emploi dans tv/dist/orient-player-tv.
import { cpSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('..', import.meta.url))
const version = readFileSync(root + 'VERSION', 'utf8').trim()
const ipk = `app.orientplayer.tv_${version}_all.ipk`
const out = root + 'dist/orient-player-tv/'
mkdirSync(out, { recursive: true })
cpSync(root + 'dist/tizen', out + 'samsung-tizen', { recursive: true })
cpSync(root + 'dist/webos', out + 'lg-webos', { recursive: true })
cpSync(root + 'dist/vidaa', out + 'vidaa', { recursive: true })
cpSync(root + 'dist/' + ipk, out + ipk)
cpSync(root + 'outils/serveur.mjs', out + 'serveur.mjs')
cpSync(root + 'outils/demarrer.bat', out + 'demarrer.bat')
writeFileSync(out + 'LISEZ-MOI.md', readFileSync(root + 'LISEZ-MOI.md', 'utf8').replaceAll('_VERSION_', `_${version}_`))
