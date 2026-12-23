'use client'

import { createClient } from '@supabase/supabase-js'
import { FormEvent, useCallback, useEffect, useMemo, useState } from 'react'

const supabase = createClient(process.env.NEXT_PUBLIC_SUPABASE_URL!, process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY!)

type Device = {
  mac: string; client_name: string; model: string; device_type: string; status: string; plan: string; expires_at_ms: number
  activation_code: string; device_key: string; last_seen_at: string; created_at: string; playlist_count: number
}
type Log = { id: number; mac: string; action: string; detail: string; actor: string; created_at: string }
type Message = { id: number; name: string; contact: string; mac: string; message: string; created_at: string }
type Overview = { trial_days: number; devices: Device[]; logs: Log[]; messages: Message[] }

const STATUS: Record<string, string> = { ACTIVE: 'Actif', PENDING: 'En attente', EXPIRED: 'Expiré', BLOCKED: 'Bloqué' }
const PLANS: Record<string, string> = {
  MONTH_12: '12 mois', MONTH_6: '6 mois', MONTH_3: '3 mois', MONTH_1: '1 mois', TRIAL: 'Essai 7 jours', PERMANENT: 'Permanent',
}
const ACTIONS: Record<string, string> = {
  NOUVEL_APPAREIL: 'Nouvel appareil', ABONNEMENT: 'Abonnement', PLAYLIST: 'Playlist enregistrée',
  PLAYLIST_SUPPRIMEE: 'Playlist supprimée', BLOCAGE: 'Blocage', DEBLOCAGE: 'Déblocage', SUPPRESSION: 'Appareil supprimé',
}
const dateTime = (value: string) => new Date(value).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' })

export default function Page() {
  const [signedIn, setSignedIn] = useState<boolean | null>(null)

  useEffect(() => {
    const { data } = supabase.auth.onAuthStateChange((_event, session) => setSignedIn(session !== null))
    return () => data.subscription.unsubscribe()
  }, [])

  if (signedIn === null) return <main><p className="muted">Chargement…</p></main>
  return signedIn ? <Dashboard /> : <Login />
}

function Login() {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [visible, setVisible] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    setBusy(true)
    setError('')
    const result = await supabase.auth.signInWithPassword({ email: String(data.get('email')), password: String(data.get('password')) })
    if (result.error) {
      setError(result.error.code === 'invalid_credentials'
        ? 'E-mail ou mot de passe incorrect. Affichez le mot de passe pour vérifier ce que le navigateur a rempli.'
        : 'Connexion impossible pour le moment. Vérifiez Internet, puis réessayez dans quelques minutes.')
    }
    setBusy(false)
  }

  return (
    <main>
      <section className="panel narrow">
        <h1>Orient <em>Player</em></h1>
        <p className="muted">Administration</p>
        {error && <p role="alert" className="notice bad">{error}</p>}
        <form onSubmit={submit}>
          <label>E-mail<input name="email" type="email" required autoComplete="username" /></label>
          <label>Mot de passe<input name="password" type={visible ? 'text' : 'password'} required autoComplete="current-password" /></label>
          <button type="button" aria-pressed={visible} onClick={() => setVisible(!visible)}>
            {visible ? 'Masquer le mot de passe' : 'Afficher le mot de passe'}
          </button>
          <button className="primary" disabled={busy}>{busy ? 'Connexion…' : 'Se connecter'}</button>
        </form>
      </section>
    </main>
  )
}

function Dashboard() {
  const [data, setData] = useState<Overview | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [tab, setTab] = useState<'devices' | 'messages' | 'logs' | 'settings'>('devices')
  const [filter, setFilter] = useState('')
  const [search, setSearch] = useState('')

  const load = useCallback(async () => {
    const { data: overview, error: failure } = await supabase.rpc('admin_overview')
    if (failure) {
      setError(failure.code === '42501' ? 'Ce compte n’est pas administrateur. Ajoutez-le à la table op_admins.' : 'Données indisponibles. Réessayez plus tard.')
    } else {
      setData({ ...overview, messages: overview.messages ?? [] })
      setError('')
    }
  }, [])

  useEffect(() => { load() }, [load])

  async function act(name: string, params: object) {
    setBusy(true)
    const { data: result, error: failure } = await supabase.rpc(name, params)
    await load()
    if (failure || !result?.ok) setError('L’action n’a pas été enregistrée. Réessayez.')
    setBusy(false)
  }

  const visible = useMemo(() => {
    const text = search.trim().toLowerCase()
    return (data?.devices ?? []).filter((device) =>
      (!filter || device.status === filter) &&
      (!text || [device.mac, device.client_name, device.activation_code, device.model].some((value) => value.toLowerCase().includes(text))))
  }, [data, filter, search])

  const count = (status: string) => data?.devices.filter((device) => device.status === status).length ?? 0

  return (
    <main className="wide">
      <header>
        <h1>Orient <em>Player</em></h1>
        <div className="row">
          <button aria-pressed={tab === 'devices'} onClick={() => setTab('devices')}>Appareils</button>
          <button aria-pressed={tab === 'messages'} onClick={() => setTab('messages')}>Messages{data && data.messages.length > 0 ? ` (${data.messages.length})` : ''}</button>
          <button aria-pressed={tab === 'logs'} onClick={() => setTab('logs')}>Historique</button>
          <button aria-pressed={tab === 'settings'} onClick={() => setTab('settings')}>Réglages</button>
          <button onClick={() => load()}>Actualiser</button>
          <button onClick={() => supabase.auth.signOut()}>Se déconnecter</button>
        </div>
      </header>
      {error && <p role="alert" className="notice bad">{error}</p>}
      {!data && !error && <p className="muted">Chargement…</p>}

      {data && tab === 'devices' && <>
        <div className="stats">
          <button aria-pressed={filter === ''} onClick={() => setFilter('')}><b>{data.devices.length}</b>Tous</button>
          {Object.entries(STATUS).map(([status, label]) => (
            <button key={status} aria-pressed={filter === status} onClick={() => setFilter(status)}><b>{count(status)}</b>{label}</button>
          ))}
        </div>
        <label style={{ marginBottom: 14 }}>Rechercher
          <input type="search" placeholder="MAC, nom du client, code d’activation ou modèle" value={search} onChange={(event) => setSearch(event.target.value)} />
        </label>
        {visible.length === 0
          ? <p className="muted">{data.devices.length === 0 ? 'Aucun appareil. Un appareil apparaît ici dès la première ouverture de l’application.' : 'Aucun appareil ne correspond.'}</p>
          : <div className="scroll"><table>
            <thead><tr><th>Client</th><th>Appareil</th><th>Statut</th><th>Dernière connexion</th><th>Abonnement</th><th>Actions</th></tr></thead>
            <tbody>{visible.map((device) => <DeviceRow key={device.mac} device={device} busy={busy} act={act} />)}</tbody>
          </table></div>}
      </>}

      {data && tab === 'messages' && (data.messages.length === 0
        ? <p className="muted">Aucun message. Ceux du formulaire de contact du site client arrivent ici.</p>
        : data.messages.map((item) => (
          <section className="panel" key={item.id}>
            <div className="row between">
              <h3>{item.name}</h3>
              <button className="danger" disabled={busy} onClick={() => {
                if (window.confirm(`Supprimer le message de ${item.name} ?`)) act('admin_delete_message', { p_id: item.id })
              }}>Supprimer</button>
            </div>
            <p className="muted small">{dateTime(item.created_at)}, répondre à : <strong>{item.contact}</strong>{item.mac && <>, appareil <span className="mono">{item.mac}</span></>}</p>
            <p style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', margin: 0 }}>{item.message}</p>
          </section>
        )))}

      {data && tab === 'logs' && (data.logs.length === 0 ? <p className="muted">Aucune activité.</p> : <div className="scroll"><table>
        <thead><tr><th>Date</th><th>Appareil</th><th>Action</th><th>Détail</th><th>Origine</th></tr></thead>
        <tbody>{data.logs.map((log) => (
          <tr key={log.id}><td>{dateTime(log.created_at)}</td><td className="mono">{log.mac}</td><td>{ACTIONS[log.action] ?? log.action}</td>
            <td>{PLANS[log.detail] ?? log.detail}</td><td>{log.actor}</td></tr>
        ))}</tbody>
      </table></div>)}

      {data && tab === 'settings' && (
        <form className="panel" style={{ maxWidth: 480 }} onSubmit={(event) => {
          event.preventDefault()
          act('admin_set_trial_days', { p_days: Number(new FormData(event.currentTarget).get('days')) })
        }}>
          <label>Essai gratuit des nouveaux appareils, en jours
            <input key={data.trial_days} name="days" type="number" min={0} max={365} required defaultValue={data.trial_days} />
          </label>
          <p className="muted small">0 : chaque nouvel appareil attend votre activation.</p>
          <div className="row"><button className="primary" disabled={busy}>Enregistrer</button></div>
        </form>
      )}
    </main>
  )
}

function DeviceRow({ device, busy, act }: { device: Device; busy: boolean; act: (name: string, params: object) => Promise<void> }) {
  const [plan, setPlan] = useState('MONTH_12')
  const blocked = device.status === 'BLOCKED'
  const label = device.client_name || device.mac

  return (
    <tr>
      <td>
        <strong>{device.client_name || <span className="muted">Sans nom</span>}</strong><br />
        <button disabled={busy} onClick={() => {
          const name = window.prompt('Nom du client', device.client_name)
          if (name !== null) act('admin_update_device', { p_mac: device.mac, p_blocked: null, p_client_name: name.trim() })
        }}>Renommer</button>
      </td>
      <td>
        <span className="mono">{device.mac}</span><br />
        <span className="muted">{device.model}<br />Code <span className="mono">{device.activation_code}</span> · Clé <span className="mono">{device.device_key}</span><br />
          {device.playlist_count} playlist{device.playlist_count > 1 ? 's' : ''}</span>
      </td>
      <td>
        <span className={`status ${device.status}`}>{STATUS[device.status]}</span><br />
        <span className="muted">{device.plan === 'PERMANENT' ? 'Permanent' : device.expires_at_ms > 0
          ? `${device.plan === 'TRIAL' ? 'Essai gratuit' : PLANS[device.plan] ?? ''}, jusqu’au ${new Date(device.expires_at_ms).toLocaleDateString('fr-FR')}` : ''}</span>
      </td>
      <td>{dateTime(device.last_seen_at)}</td>
      <td>
        <div className="row">
          <select aria-label={`Durée pour ${label}`} value={plan} onChange={(event) => setPlan(event.target.value)}>
            {Object.entries(PLANS).map(([value, text]) => <option key={value} value={value}>{text}</option>)}
          </select>
          <button className="primary" disabled={busy} onClick={() => {
            if (window.confirm(`${device.status === 'ACTIVE' ? 'Prolonger' : 'Activer'} ${label} : ${PLANS[plan]} ?`)) {
              act('admin_set_subscription', { p_mac: device.mac, p_plan: plan })
            }
          }}>{device.status === 'ACTIVE' ? 'Prolonger' : 'Activer'}</button>
        </div>
      </td>
      <td>
        <div className="row">
          <button disabled={busy} onClick={() => {
            if (blocked || window.confirm(`Bloquer ${label} ?`)) act('admin_update_device', { p_mac: device.mac, p_blocked: !blocked, p_client_name: null })
          }}>{blocked ? 'Débloquer' : 'Bloquer'}</button>
          <button className="danger" disabled={busy} onClick={() => {
            if (window.confirm(`Supprimer ${label}, son abonnement et ses playlists ? Cette action est définitive.`)) act('admin_delete_device', { p_mac: device.mac })
          }}>Supprimer</button>
        </div>
      </td>
    </tr>
  )
}
