'use client'

import Link from 'next/link'
import { FormEvent, useEffect, useState } from 'react'
import { Credentials, Device, Playlist, Protocol, deletePlaylist, login, savePlaylist } from '../api'

const SESSION_KEY = 'orient-player-session'
const STATUS: Record<string, string> = { ACTIVE: 'Actif', PENDING: 'En attente d’activation', EXPIRED: 'Abonnement expiré', BLOCKED: 'Bloqué' }
const PROTOCOLS: Record<Protocol, string> = { XTREAM: 'Xtream Codes', M3U: 'Lien M3U', STALKER: 'Portail Stalker' }

export default function PlaylistManager() {
  const [credentials, setCredentials] = useState<Credentials>({ mac: '', key: '' })
  const [device, setDevice] = useState<Device | null>(null)
  const [playlists, setPlaylists] = useState<Playlist[]>([])
  const [editing, setEditing] = useState<Playlist | 'new' | null>(null)
  const [message, setMessage] = useState<{ text: string; ok: boolean } | null>(null)
  const [busy, setBusy] = useState(false)

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setMessage(null)
    try {
      await action()
    } catch (error) {
      setMessage({ text: (error as Error).message, ok: false })
    } finally {
      setBusy(false)
    }
  }

  async function load(current: Credentials) {
    const result = await login(current)
    setDevice(result.device)
    setPlaylists(result.playlists)
    setCredentials(current)
    try { sessionStorage.setItem(SESSION_KEY, JSON.stringify(current)) } catch {}
  }

  useEffect(() => {
    // Le QR code de l'application place la MAC et la clé après le # : on les lit puis on les efface de l'adresse.
    const hash = new URLSearchParams(window.location.hash.slice(1))
    const fromQr = { mac: hash.get('mac') ?? '', key: hash.get('key') ?? '' }
    if (window.location.hash) history.replaceState(null, '', window.location.pathname)
    let saved: Credentials | null = null
    try { saved = JSON.parse(sessionStorage.getItem(SESSION_KEY) ?? 'null') } catch {}
    const initial = fromQr.mac && fromQr.key ? fromQr : saved
    if (initial) {
      setCredentials(initial)
      run(() => load(initial))
    }
  }, [])

  function logout() {
    try { sessionStorage.removeItem(SESSION_KEY) } catch {}
    setDevice(null)
    setPlaylists([])
    setEditing(null)
    setMessage(null)
    setCredentials({ mac: '', key: '' })
  }

  const notice = message && <p role="status" className={`notice ${message.ok ? 'ok' : 'bad'}`}>{message.text}</p>

  if (!device) {
    return (
      <main className="page login">
        <div>
          <h1>Ma playlist</h1>
          <p className="lead">Ajoutez votre playlist ici, sans taper de longues adresses avec la télécommande.</p>
          <h2>Où trouver ces informations ?</h2>
          <p>Dans l’application, sur l’accueil, touchez l’adresse MAC en haut de l’écran. L’adresse et la clé à 6 chiffres s’affichent.</p>
          <p>Vous pouvez aussi scanner le QR code affiché à côté : la connexion se fait alors toute seule.</p>
          <p>L’application n’est pas encore installée ? <Link href="/telechargement">Téléchargez-la</Link>.</p>
        </div>
        <section className="panel">
          {notice}
          <form onSubmit={(event) => { event.preventDefault(); run(() => load(credentials)) }}>
            <label>Adresse MAC
              <input required className="mono" placeholder="00:1A:79:00:00:00" autoComplete="off" value={credentials.mac}
                onChange={(event) => setCredentials({ ...credentials, mac: event.target.value.toUpperCase() })} />
            </label>
            <label>Clé appareil (6 chiffres)
              <input required className="mono" inputMode="numeric" pattern="[0-9]{6}" autoComplete="off" value={credentials.key}
                onChange={(event) => setCredentials({ ...credentials, key: event.target.value.trim() })} />
            </label>
            <button className="primary" disabled={busy}>{busy ? 'Connexion…' : 'Se connecter'}</button>
          </form>
        </section>
      </main>
    )
  }

  const expiry = device.plan === 'PERMANENT' ? 'activation permanente'
    : device.expires_at_ms > 0 ? `jusqu’au ${new Date(device.expires_at_ms).toLocaleDateString('fr-FR')}` : ''

  return (
    <main className="page medium">
      <div className="row between title">
        <h1>Ma playlist</h1>
        <button onClick={logout}>Se déconnecter</button>
      </div>
      {notice}
      <section className="panel">
        <div className="row between">
          <h3 className="mono">{device.mac}</h3>
          <span className={`status ${device.status}`}>{STATUS[device.status] ?? device.status}</span>
        </div>
        <p className="muted small">{[device.model, device.status === 'ACTIVE' && expiry].filter(Boolean).join(', ')}</p>
        {device.status !== 'ACTIVE' && <p className="small">Vous pouvez préparer vos playlists. Elles arriveront dans l’application dès que votre appareil sera activé.</p>}
      </section>

      <div className="row between">
        <h2>Mes playlists</h2>
        {editing === null && <button className="primary" onClick={() => setEditing('new')}>Ajouter une playlist</button>}
      </div>

      {editing !== null && (
        <PlaylistForm key={editing === 'new' ? 'new' : editing.id} initial={editing === 'new' ? null : editing} busy={busy}
          onCancel={() => setEditing(null)}
          onSave={(playlist) => run(async () => {
            await savePlaylist(credentials, playlist, editing === 'new' ? null : editing.id)
            await load(credentials)
            setEditing(null)
            setMessage({ text: 'Playlist enregistrée. Dans l’application, ouvrez Mes playlists puis Actualiser pour la recevoir tout de suite.', ok: true })
          })} />
      )}

      {playlists.length === 0 && editing === null && <p className="muted">Aucune playlist pour le moment.</p>}
      {playlists.map((playlist) => (
        <section className="panel" key={playlist.id}>
          <div className="row between">
            <div>
              <h3>{playlist.name}</h3>
              <p className="muted small">{PROTOCOLS[playlist.protocol]}, {hostOf(playlist.server_url)}</p>
            </div>
            <div className="row">
              <button disabled={busy} onClick={() => setEditing(playlist)}>Modifier</button>
              <button disabled={busy} className="danger" onClick={() => {
                if (!window.confirm(`Supprimer la playlist « ${playlist.name} » ?`)) return
                run(async () => {
                  await deletePlaylist(credentials, playlist.id)
                  await load(credentials)
                  setMessage({ text: 'Playlist supprimée.', ok: true })
                })
              }}>Supprimer</button>
            </div>
          </div>
        </section>
      ))}
    </main>
  )
}

function hostOf(url: string) {
  try { return new URL(url).host } catch { return url }
}

function PlaylistForm({ initial, busy, onSave, onCancel }: {
  initial: Playlist | null; busy: boolean; onSave: (playlist: Omit<Playlist, 'id'>) => void; onCancel: () => void
}) {
  const [protocol, setProtocol] = useState<Protocol>(initial?.protocol ?? 'XTREAM')

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const value = (name: string) => String(data.get(name) ?? '').trim()
    onSave({
      name: value('name'), protocol, server_url: value('server_url'),
      username: value('username'), password: value('password'), stalker_mac: value('stalker_mac').toUpperCase(),
    })
  }

  return (
    <form className="panel" onSubmit={submit}>
      <h3>{initial ? 'Modifier la playlist' : 'Nouvelle playlist'}</h3>
      <label>Type
        <select value={protocol} onChange={(event) => setProtocol(event.target.value as Protocol)}>
          {Object.entries(PROTOCOLS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
      </label>
      <label>Nom<input name="name" maxLength={80} placeholder="Ma playlist" defaultValue={initial?.name} /></label>
      <label>{protocol === 'M3U' ? 'Lien du fichier M3U' : 'Adresse du serveur'}
        <input name="server_url" type="url" required placeholder="http://exemple.com:8080" defaultValue={initial?.server_url}
          onChange={(event) => { if (/\.m3u|get\.php/i.test(event.target.value)) setProtocol('M3U') }} />
      </label>
      {protocol === 'XTREAM' && <>
        <label>Nom d’utilisateur<input name="username" required autoComplete="off" defaultValue={initial?.username} /></label>
        <label>Mot de passe<input name="password" type="password" required autoComplete="new-password" defaultValue={initial?.password} /></label>
      </>}
      {protocol === 'STALKER' && (
        <label>Adresse MAC du portail (vide : celle de l’application)<input name="stalker_mac" className="mono" defaultValue={initial?.stalker_mac} /></label>
      )}
      <div className="row">
        <button className="primary" disabled={busy}>{busy ? 'Enregistrement…' : 'Enregistrer'}</button>
        <button type="button" onClick={onCancel}>Annuler</button>
      </div>
    </form>
  )
}
