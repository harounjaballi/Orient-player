'use client'

import Link from 'next/link'
import { FormEvent, useEffect, useState } from 'react'
import { Credentials, Device, ListedPlaylist, Playlist, PlaylistEdit, Protocol, deletePlaylist, errorText, login, savePlaylist, unlockPlaylist } from './api'
import { Lang, PATHS, translate } from './lang'
import { formatMac } from './mac'

const SESSION_KEY = 'orient-player-session'
const STATUS: Record<Lang, Record<string, string>> = {
  fr: { ACTIVE: 'Actif', PENDING: 'En attente d’activation', EXPIRED: 'Activation expirée', BLOCKED: 'Bloqué' },
  en: { ACTIVE: 'Active', PENDING: 'Waiting for activation', EXPIRED: 'Activation expired', BLOCKED: 'Blocked' },
}
const PROTOCOLS: Record<Lang, Record<Protocol, string>> = {
  fr: { XTREAM: 'Xtream Codes', M3U: 'Lien M3U', STALKER: 'Portail Stalker' },
  en: { XTREAM: 'Xtream Codes', M3U: 'M3U link', STALKER: 'Stalker portal' },
}

export default function PlaylistManager({ lang }: { lang: Lang }) {
  const t = translate(lang)
  const [credentials, setCredentials] = useState<Credentials>({ mac: '', key: '' })
  const [device, setDevice] = useState<Device | null>(null)
  const [playlists, setPlaylists] = useState<ListedPlaylist[]>([])
  const [editing, setEditing] = useState<Playlist | 'new' | null>(null)
  const [pin, setPin] = useState('')
  // Action qui attend le PIN d'une playlist protégée.
  const [asking, setAsking] = useState<{ id: string; action: 'edit' | 'delete' } | null>(null)
  const [message, setMessage] = useState<{ text: string; ok: boolean } | null>(null)
  const [busy, setBusy] = useState(false)
  const [keyVisible, setKeyVisible] = useState(false)

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setMessage(null)
    try {
      await action()
    } catch (error) {
      setMessage({ text: errorText(error, lang), ok: false })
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
    setAsking(null)
    setPin('')
    setMessage(null)
    setCredentials({ mac: '', key: '' })
  }

  const edit = (playlist: Playlist | 'new', currentPin = '') => {
    setPin(currentPin)
    setAsking(null)
    setEditing(playlist)
  }

  async function remove(playlist: ListedPlaylist, currentPin = '') {
    if (!window.confirm(`${t('Supprimer cette playlist ?', 'Delete this playlist?')} ${playlist.name}`)) return
    await run(async () => {
      await deletePlaylist(credentials, playlist.id, currentPin)
      setAsking(null)
      setEditing(null)
      await load(credentials)
      setMessage({ text: t('Playlist supprimée.', 'Playlist deleted.'), ok: true })
    })
  }

  const notice = message && <p role="status" className={`notice ${message.ok ? 'ok' : 'bad'}`}>{message.text}</p>

  if (!device) {
    return (
      <main className="page login">
        <div>
          <h1>{t('Ma playlist', 'My playlist')}</h1>
          <p className="lead">{t('Ajoutez votre playlist ici, sans taper de longues adresses avec la télécommande.', 'Add your playlist here, without typing long addresses on a remote control.')}</p>
          <h2>{t('Où trouver ces informations ?', 'Where do I find these details?')}</h2>
          <p>{t('Dans l’application, sur l’accueil, touchez l’adresse MAC en haut de l’écran. L’adresse et la clé à 6 chiffres s’affichent.', 'On the app’s home screen, tap the MAC address at the top. The address and the 6-digit key appear.')}</p>
          <p>{t('Vous pouvez aussi scanner le QR code affiché à côté : la connexion se fait alors toute seule.', 'You can also scan the QR code shown next to them, which signs you in automatically.')}</p>
          <p>{t('L’application n’est pas encore installée ?', 'App not installed yet?')} <Link href={PATHS.download[lang]}>{t('Téléchargez-la', 'Download it')}</Link>.</p>
          <p>{t('Orient Player est uniquement un lecteur : nous ne fournissons aucune playlist.', 'Orient Player is only a player: we do not provide playlists.')}</p>
        </div>
        <section className="panel">
          {notice}
          <form onSubmit={(event) => { event.preventDefault(); run(async () => { await load(credentials); offerToRemember(credentials) }) }}>
            <label>{t('Adresse MAC', 'MAC address')}
              <input required minLength={17} name="mac" className="mono" placeholder="00:1A:79:00:00:00" autoComplete="username" value={credentials.mac}
                onChange={(event) => setCredentials({ ...credentials, mac: formatMac(event.target.value) })} />
            </label>
            <label>{t('Clé appareil (6 chiffres)', 'Device key (6 digits)')}
              <input required name="key" type={keyVisible ? 'text' : 'password'} className="mono" inputMode="numeric" pattern="[0-9]{6}" autoComplete="current-password" value={credentials.key}
                onChange={(event) => setCredentials({ ...credentials, key: event.target.value.trim() })} />
            </label>
            <label className="check"><input type="checkbox" checked={keyVisible} onChange={(event) => setKeyVisible(event.target.checked)} />{t('Afficher la clé', 'Show the key')}</label>
            <button className="primary" disabled={busy}>{busy ? t('Connexion…', 'Signing in…') : t('Se connecter', 'Sign in')}</button>
          </form>
        </section>
      </main>
    )
  }

  const expiry = device.plan === 'PERMANENT' ? t('activation permanente', 'permanent activation')
    : device.expires_at_ms > 0 ? `${t('jusqu’au', 'until')} ${new Date(device.expires_at_ms).toLocaleDateString(t('fr-FR', 'en-GB'))}` : ''

  return (
    <main className="page medium">
      <div className="row between title">
        <h1>{t('Ma playlist', 'My playlist')}</h1>
        <button onClick={logout}>{t('Se déconnecter', 'Sign out')}</button>
      </div>
      {notice}
      <section className="panel">
        <div className="row between">
          <h3 className="mono">{device.mac}</h3>
          <span className={`status ${device.status}`}>{STATUS[lang][device.status] ?? device.status}</span>
        </div>
        <p className="muted small">{[device.model, device.status === 'ACTIVE' && expiry].filter(Boolean).join(', ')}</p>
        {device.status !== 'ACTIVE' && <p className="small">{t('Vous pouvez préparer vos playlists. Elles arriveront dans l’application dès que votre appareil sera activé.', 'You can set up your playlists now. They will reach the app as soon as your device is activated.')}</p>}
      </section>

      <div className="row between">
        <h2>{t('Mes playlists', 'My playlists')}</h2>
        {editing === null && <button className="primary" onClick={() => edit('new')}>{t('Ajouter une playlist', 'Add a playlist')}</button>}
      </div>

      {editing !== null && (
        <PlaylistForm lang={lang} key={editing === 'new' ? 'new' : editing.id} initial={editing === 'new' ? null : editing} busy={busy}
          onCancel={() => setEditing(null)}
          onSave={(playlist) => run(async () => {
            await savePlaylist(credentials, playlist, editing === 'new' ? null : editing.id, pin)
            await load(credentials)
            setEditing(null)
            setMessage({ text: t('Playlist enregistrée. Dans l’application, ouvrez Mes playlists puis Actualiser pour la recevoir tout de suite.', 'Playlist saved. To get it right away, open the playlists screen in the app and refresh.'), ok: true })
          })} />
      )}

      {playlists.length === 0 && editing === null && <p className="muted">{t('Aucune playlist pour le moment.', 'No playlists yet.')}</p>}
      {playlists.map((playlist) => (
        <section className="panel" key={playlist.id}>
          <div className="row between">
            <div>
              <h3>{playlist.name}</h3>
              <p className="muted small">{PROTOCOLS[lang][playlist.protocol]}, {playlist.server_url === undefined ? t('protégée par un PIN', 'PIN protected') : hostOf(playlist.server_url)}</p>
            </div>
            <div className="row">
              <button disabled={busy} onClick={() => playlist.server_url === undefined ? setAsking({ id: playlist.id, action: 'edit' }) : edit(playlist)}>{t('Modifier', 'Edit')}</button>
              <button disabled={busy} className="danger" onClick={() => playlist.protected ? setAsking({ id: playlist.id, action: 'delete' }) : remove(playlist)}>{t('Supprimer', 'Delete')}</button>
            </div>
          </div>
          {asking?.id === playlist.id && (
            <PinForm key={asking.action} lang={lang} busy={busy} action={asking.action} onCancel={() => setAsking(null)}
              onPin={(value) => asking.action === 'delete' ? remove(playlist, value)
                : run(async () => edit(await unlockPlaylist(credentials, playlist.id, value), value))} />
          )}
        </section>
      ))}
    </main>
  )
}

function PinForm({ lang, busy, action, onPin, onCancel }: {
  lang: Lang; busy: boolean; action: 'edit' | 'delete'; onPin: (pin: string) => void; onCancel: () => void
}) {
  const t = translate(lang)
  const [value, setValue] = useState('')
  return (
    <form className="pin" onSubmit={(event) => { event.preventDefault(); onPin(value) }}>
      <label>{action === 'edit' ? t('PIN pour modifier cette playlist', 'PIN to edit this playlist') : t('PIN pour supprimer cette playlist', 'PIN to delete this playlist')}
        <input autoFocus required className="mono secret" inputMode="numeric" pattern="[0-9]{4}" maxLength={4} autoComplete="off" title={t('4 chiffres', '4 digits')}
          value={value} onChange={(event) => setValue(event.target.value)} />
      </label>
      <div className="row">
        <button className="primary" disabled={busy}>{t('Valider', 'Confirm')}</button>
        <button type="button" onClick={onCancel}>{t('Annuler', 'Cancel')}</button>
      </div>
    </form>
  )
}

/** Propose au navigateur d'enregistrer la MAC et la clé, comme un compte. Chrome et Edge seulement ; les autres le proposent d'eux-mêmes. */
function offerToRemember({ mac, key }: Credentials) {
  const Credential = (window as unknown as { PasswordCredential?: new (data: { id: string; password: string }) => globalThis.Credential }).PasswordCredential
  if (Credential) navigator.credentials.store(new Credential({ id: mac, password: key })).catch(() => {})
}

function hostOf(url: string) {
  try { return new URL(url).host } catch { return url }
}

function PlaylistForm({ lang, initial, busy, onSave, onCancel }: {
  lang: Lang; initial: Playlist | null; busy: boolean; onSave: (playlist: PlaylistEdit) => void; onCancel: () => void
}) {
  const t = translate(lang)
  const [protocol, setProtocol] = useState<Protocol>(initial?.protocol ?? 'XTREAM')

  const [removePin, setRemovePin] = useState(false)

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const value = (name: string) => String(data.get(name) ?? '').trim()
    onSave({
      name: value('name'), protocol, server_url: value('server_url'),
      username: value('username'), password: value('password'), stalker_mac: value('stalker_mac'),
      newPin: removePin ? '' : value('new_pin') || null,
    })
  }

  return (
    <form className="panel" onSubmit={submit}>
      <h3>{initial ? t('Modifier la playlist', 'Edit playlist') : t('Nouvelle playlist', 'New playlist')}</h3>
      <label>Type
        <select value={protocol} onChange={(event) => setProtocol(event.target.value as Protocol)}>
          {Object.entries(PROTOCOLS[lang]).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
      </label>
      <label>{t('Nom', 'Name')}<input name="name" maxLength={80} placeholder={t('Ma playlist', 'My playlist')} defaultValue={initial?.name} /></label>
      <label>{protocol === 'M3U' ? t('Lien du fichier M3U', 'M3U file link') : t('Adresse du serveur', 'Server address')}
        <input name="server_url" type="url" required placeholder="http://example.com:8080" defaultValue={initial?.server_url}
          onChange={(event) => { if (/\.m3u|get\.php/i.test(event.target.value)) setProtocol('M3U') }} />
      </label>
      {protocol === 'XTREAM' && <>
        <label>{t('Nom d’utilisateur', 'Username')}<input name="username" required autoComplete="off" defaultValue={initial?.username} /></label>
        <label>{t('Mot de passe', 'Password')}<input name="password" className="secret" required autoComplete="off" defaultValue={initial?.password} /></label>
      </>}
      {protocol === 'STALKER' && (
        <label>{t('Adresse MAC du portail (vide : celle de l’application)', 'Portal MAC address (empty: the app’s own)')}<input name="stalker_mac" className="mono" autoComplete="off" onChange={(event) => { event.target.value = formatMac(event.target.value) }} defaultValue={initial?.stalker_mac} /></label>
      )}
      {!removePin && <label>{initial?.protected ? t('Nouveau PIN (vide : garder l’actuel)', 'New PIN (empty: keep the current one)') : t('PIN à 4 chiffres (facultatif)', '4-digit PIN (optional)')}
        <input name="new_pin" className="mono" inputMode="numeric" pattern="[0-9]{4}" maxLength={4} autoComplete="off" title={t('4 chiffres', '4 digits')} />
      </label>}
      {initial?.protected && <label className="check"><input type="checkbox" checked={removePin} onChange={(event) => setRemovePin(event.target.checked)} />{t('Retirer le PIN', 'Remove the PIN')}</label>}
      <p className="muted small">{t('Avec un PIN, personne ne peut voir, modifier ou supprimer cette playlist sur ce site sans le connaître. PIN oublié : supprimez la playlist dans l’application, puis ajoutez-la de nouveau.', 'With a PIN, nobody can view, edit or delete this playlist on this site without it. Forgot the PIN? Delete the playlist in the app, then add it again.')}</p>
      <p className="muted small">{t('Ajoutez uniquement une playlist que vous avez le droit d’utiliser.', 'Only add a playlist you have the right to use.')}</p>
      <div className="row">
        <button className="primary" disabled={busy}>{busy ? t('Enregistrement…', 'Saving…') : t('Enregistrer', 'Save')}</button>
        <button type="button" onClick={onCancel}>{t('Annuler', 'Cancel')}</button>
      </div>
    </form>
  )
}
