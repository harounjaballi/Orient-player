'use client'

import { FormEvent, useCallback, useEffect, useState } from 'react'
import { Act, ago, dateAndTime, errorText, supabase } from './shared'

type Status = { configured: boolean; last_at: string | null }
type Copy = { version: number; made_at: string; accounts: { role: string }[]; devices: { mac: string }[]; playlists: unknown[]; moves: unknown[] }
type Restored = { ok: boolean; error?: string; accounts: number; devices: number; playlists: number; moves: number }

const SECRET_PAGE = 'https://github.com/harounjaballi/Orient-player/settings/secrets/actions/new'
const RUNS_PAGE = 'https://github.com/harounjaballi/Orient-player/actions/workflows/sauvegarde.yml'
const DAY = 86_400_000

const hex = (bytes: ArrayBuffer) => [...new Uint8Array(bytes)].map((byte) => byte.toString(16).padStart(2, '0')).join('')
const sha256 = async (text: string) => hex(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text)))

/** Même calcul que dans sauvegarde.yml : le code d'accès envoyé au serveur ne permet pas de retrouver la clé. */
const accessCode = (key: string) => sha256(`acces:${key}`)

/** Ouvre un fichier fait par « openssl enc -aes-256-cbc -pbkdf2 -iter 200000 », dans le navigateur seulement. */
async function open(file: File, key: string): Promise<Copy> {
  const data = new Uint8Array(await file.arrayBuffer())
  if (new TextDecoder().decode(data.slice(0, 8)) !== 'Salted__') throw new Error('format')
  const secret = await crypto.subtle.importKey('raw', new TextEncoder().encode(key), 'PBKDF2', false, ['deriveBits'])
  const bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt: data.slice(8, 16), iterations: 200_000 }, secret, 384)
  const aes = await crypto.subtle.importKey('raw', bits.slice(0, 32), 'AES-CBC', false, ['decrypt'])
  const packed = await crypto.subtle.decrypt({ name: 'AES-CBC', iv: bits.slice(32) }, aes, data.slice(16))
  const copy = JSON.parse(await new Response(new Blob([packed]).stream().pipeThrough(new DecompressionStream('gzip'))).text())
  if (copy.version !== 1) throw new Error('format')
  return copy
}

export default function Backup({ busy, act }: { busy: boolean; act: Act }) {
  const [status, setStatus] = useState<Status | null>(null)
  const [failed, setFailed] = useState(false)
  const [newKey, setNewKey] = useState('')
  const [copy, setCopy] = useState<Copy | null>(null)
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null)

  const load = useCallback(async () => {
    const { data, error } = await supabase.rpc('admin_backup_status')
    setFailed(!!error)
    if (!error) setStatus(data)
  }, [])
  useEffect(() => { load() }, [load])

  async function createKey() {
    if (status?.configured && !window.confirm('Créer une nouvelle clé ? Les sauvegardes déjà faites auront toujours besoin de l’ancienne clé, et il faudra remplacer celle de GitHub.')) return
    const key = btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '')
    const hash = await sha256(await accessCode(key))
    if (await act(() => supabase.rpc('admin_set_backup_key', { p_hash: hash }), 'Clé créée. Suivez les étapes ci-dessous avant de quitter la page.')) setNewKey(key)
    load()
  }

  async function read(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setCopy(null)
    setMessage(null)
    try {
      setCopy(await open(form.get('file') as File, String(form.get('key')).trim()))
    } catch {
      setMessage({ ok: false, text: 'Ce fichier ne s’ouvre pas avec cette clé. Vérifiez la clé, et choisissez le fichier .enc qui se trouve dans le .zip.' })
    }
  }

  async function restore() {
    if (!copy || !window.confirm('Remettre ce qui manque ? Rien de ce qui existe aujourd’hui ne sera modifié. Les appareils que vous avez supprimés depuis cette sauvegarde reviendront.')) return
    const { data, error } = await supabase.rpc('admin_restore_backup', { p_data: copy })
    const result = data as Restored | null
    setMessage(!error && result?.ok
      ? { ok: true, text: `Remis : ${result.devices} appareils, ${result.playlists} playlists, ${result.accounts} comptes, ${result.moves} mouvements de points.` }
      : { ok: false, text: errorText(result?.error) })
  }

  if (failed) return <p role="alert" className="notice bad">Sauvegarde indisponible. Collez d’abord sauvegarde.sql dans Supabase, puis actualisez la page.</p>
  if (!status) return <p className="muted">Chargement…</p>
  const late = status.configured && (!status.last_at || Date.now() - Date.parse(status.last_at) > 2 * DAY)

  return <>
    <section className="panel" style={{ maxWidth: 720 }}>
      <h3>Sauvegarde de chaque nuit</h3>
      {!status.configured && <p className="notice bad" style={{ margin: 0 }}>Pas encore activée. Créez la clé pour commencer.</p>}
      {status.configured && <p className={`notice ${late ? 'bad' : 'ok'}`} style={{ margin: 0 }}>
        {status.last_at ? `Dernière sauvegarde le ${dateAndTime(status.last_at)}, ${ago(status.last_at)}.` : 'Aucune sauvegarde pour l’instant.'}
        {late && <> Ouvrez <a href={RUNS_PAGE} target="_blank" rel="noreferrer">la page GitHub des sauvegardes</a> et choisissez « Run workflow ».</>}
      </p>}
      <p className="muted small" style={{ margin: 0 }}>Appareils, playlists, comptes et points sont copiés sur GitHub et gardés 30 jours. Chaque copie est chiffrée : sans votre clé, personne ne peut l’ouvrir.</p>
      {newKey && <>
        <label>Votre clé, affichée une seule fois<input className="mono" readOnly value={newKey} onFocus={(event) => event.currentTarget.select()} /></label>
        <ol style={{ margin: 0 }}>
          <li>Copiez la clé et gardez-la dans un endroit sûr, hors de cet ordinateur. Sans elle, les sauvegardes sont perdues.</li>
          <li>Ouvrez <a href={SECRET_PAGE} target="_blank" rel="noreferrer">la page des secrets GitHub</a>. Dans Name, écrivez <strong className="mono">SAUVEGARDE_CLE</strong>. Dans Secret, collez la clé, puis Add secret.</li>
          <li>Ouvrez <a href={RUNS_PAGE} target="_blank" rel="noreferrer">la page des sauvegardes</a> et choisissez Run workflow pour faire la première.</li>
        </ol>
      </>}
      <div className="row">
        {newKey && <button onClick={() => navigator.clipboard.writeText(newKey)}>Copier la clé</button>}
        <button className={status.configured ? '' : 'primary'} disabled={busy} onClick={createKey}>{status.configured ? 'Changer la clé' : 'Créer la clé'}</button>
      </div>
    </section>

    <form className="panel" style={{ maxWidth: 720 }} onSubmit={read}>
      <h3>Ouvrir une sauvegarde</h3>
      <p className="muted small" style={{ margin: 0 }}>Téléchargez-la depuis <a href={RUNS_PAGE} target="_blank" rel="noreferrer">GitHub</a>, ouvrez le .zip, puis choisissez le fichier .enc. Il est ouvert sur votre appareil.</p>
      <label>Fichier<input name="file" type="file" accept=".enc" required /></label>
      <label>Clé de sauvegarde<input name="key" type="password" required autoComplete="off" /></label>
      <div className="row"><button className="primary">Ouvrir</button></div>
      {copy && <>
        <p style={{ margin: 0 }}>Sauvegarde du <strong>{dateAndTime(copy.made_at)}</strong> : {copy.devices.length} appareils, {copy.playlists.length} playlists, {copy.accounts.length} comptes, {copy.moves.length} mouvements de points.</p>
        <div className="row"><button type="button" disabled={busy} onClick={restore}>Remettre ce qui manque</button></div>
      </>}
      {message && <p role={message.ok ? 'status' : 'alert'} className={`notice ${message.ok ? 'ok' : 'bad'}`} style={{ margin: 0 }}>{message.text}</p>}
    </form>
  </>
}
