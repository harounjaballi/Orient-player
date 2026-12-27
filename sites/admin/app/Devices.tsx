'use client'

import { FormEvent, useEffect, useMemo, useState } from 'react'
import { Act, ago, dateAndTime, Device, errorText, isOnline, Me, OFFERS, Panel, points, STATUS, supabase, until } from './shared'

export default function Devices({ panel, busy, act }: { panel: Panel; busy: boolean; act: Act }) {
  const { me, devices } = panel
  const [filter, setFilter] = useState('')
  const [search, setSearch] = useState('')
  const [order, setOrder] = useState<'created' | 'seen'>('created')

  const visible = useMemo(() => {
    const text = search.trim().toLowerCase()
    // La MAC se cherche aussi sans les « : ».
    const digits = text.replace(/[:\s-]/g, '')
    const found = devices.filter((device) =>
      (!filter || device.status === filter) &&
      (!text || [device.mac, device.client_name, device.activation_code, device.model, device.owner_name].some((value) => value?.toLowerCase().includes(text)) ||
        (digits !== '' && device.mac.replaceAll(':', '').toLowerCase().includes(digits))))
    return order === 'created' ? found : found.sort((a, b) => Date.parse(b.last_seen_at) - Date.parse(a.last_seen_at))
  }, [devices, filter, search, order])

  return <>
    <ActivateByMac me={me} devices={devices} busy={busy} act={act} />
    <div className="stats">
      <button aria-pressed={filter === ''} onClick={() => setFilter('')}><b>{devices.length}</b>Tous</button>
      {Object.entries(STATUS).map(([status, label]) => (
        <button key={status} aria-pressed={filter === status} onClick={() => setFilter(status)}><b>{devices.filter((device) => device.status === status).length}</b>{label}</button>
      ))}
    </div>
    <label style={{ marginBottom: 14 }}>Rechercher
      <input type="search" placeholder="MAC, nom du client, modèle ou revendeur" value={search} onChange={(event) => setSearch(event.target.value)} />
    </label>
    <div className="row" style={{ marginBottom: 14 }}>
      <span className="muted small">Trier par</span>
      <button aria-pressed={order === 'created'} onClick={() => setOrder('created')}>Plus récents</button>
      <button aria-pressed={order === 'seen'} onClick={() => setOrder('seen')}>Dernière connexion</button>
      <span className="online">{devices.filter(isOnline).length} en ligne</span>
    </div>
    {visible.length === 0
      ? <p className="muted">{devices.length > 0 ? 'Aucun appareil ne correspond.' : me.role === 'SUPER'
        ? 'Aucun appareil. Un appareil apparaît ici dès la première ouverture de l’application.'
        : 'Aucun client pour le moment. Saisissez l’adresse MAC de votre client ci-dessus pour l’activer.'}</p>
      : <div className="scroll"><table>
        <thead><tr><th>Client</th><th>Dernière connexion</th><th>Appareil</th><th>Statut</th><th>Activer</th><th>Actions</th></tr></thead>
        <tbody>{visible.map((device) => <DeviceRow key={device.mac} me={me} device={device} busy={busy} act={act} />)}</tbody>
      </table></div>}
  </>
}

const activate = (mac: string, plan: string, name: string | null) =>
  supabase.rpc('panel_activate', { p_mac: mac, p_plan: plan, p_client_name: name })

const price = (me: Me, cost: number) => me.role === 'SUPER' ? '' : ` : ${points(cost)}`

const RECENT_KEY = 'orient-player-recent-macs'
const readRecent = (): string[] => {
  try { return JSON.parse(localStorage.getItem(RECENT_KEY) ?? '[]') } catch { return [] }
}

/** Le revendeur vérifie d'abord l'appareil, pour ne pas dépenser ses points sur une adresse mal recopiée. */
function ActivateByMac({ me, devices, busy, act }: { me: Me; devices: Device[]; busy: boolean; act: Act }) {
  const [mac, setMac] = useState('')
  const [name, setName] = useState('')
  const [found, setFound] = useState<Device | null>(null)
  const [error, setError] = useState('')
  const [checking, setChecking] = useState(false)

  const [recent, setRecent] = useState<string[]>([])
  useEffect(() => setRecent(readRecent()), [])

  // Adresses vérifiées récemment sur cet ordinateur, puis clients déjà connus.
  const suggestions = useMemo(() => {
    const known = new Map(devices.map((device) => [device.mac, device.client_name || device.model]))
    return [...new Set([...recent, ...known.keys()])].filter((item) => item !== mac && item.includes(mac)).slice(0, 20)
      .map((item) => ({ mac: item, label: known.get(item) || undefined }))
  }, [devices, recent, mac])

  function type(value: string) {
    // Les « : » s'ajoutent tout seuls.
    const digits = value.toUpperCase().replace(/[^0-9A-F]/g, '').slice(0, 12)
    setMac(digits.match(/.{1,2}/g)?.join(':') ?? '')
    setFound(null)
    setError('')
  }

  async function check(event: FormEvent) {
    event.preventDefault()
    setChecking(true)
    const { data, error: failure } = await supabase.rpc('panel_find_device', { p_mac: mac })
    if (failure || !data?.ok) setError(errorText(data?.error))
    else {
      setFound(data.device)
      setName(data.device.client_name)
      const latest = [data.device.mac, ...readRecent().filter((item) => item !== data.device.mac)].slice(0, 10)
      setRecent(latest)
      try { localStorage.setItem(RECENT_KEY, JSON.stringify(latest)) } catch {}
    }
    setChecking(false)
  }

  return (
    <section className="panel">
      <h2 style={{ marginTop: 0 }}>Activer un client</h2>
      <form className="inline" onSubmit={check}>
        <label>Adresse MAC affichée dans l’application
          <input className="mono" value={mac} onChange={(event) => type(event.target.value)} placeholder="00:1A:79:00:00:00" required minLength={17} name="mac" list="known-macs" />
          <datalist id="known-macs">{suggestions.map((item) => <option key={item.mac} value={item.mac} label={item.label} />)}</datalist>
        </label>
        <button disabled={checking || busy}>{checking ? 'Vérification…' : 'Vérifier l’appareil'}</button>
      </form>
      {error && <p role="alert" className="notice bad" style={{ margin: '14px 0 0' }}>{error}</p>}
      {found && <div className="found">
        <p><strong>{found.model || 'Appareil trouvé'}</strong><br />
          <span className={`status ${found.status}`}>{STATUS[found.status]}</span> <span className="muted">{until(found)}</span></p>
        <label>Nom du client (facultatif)<input value={name} maxLength={100} onChange={(event) => setName(event.target.value)} /></label>
        <div className="row">
          {OFFERS.map((offer) => (
            <button key={offer.plan} className="primary" disabled={busy || (me.role !== 'SUPER' && me.points < offer.cost)} onClick={async () => {
              if (!window.confirm(`Activer ${name.trim() || found.mac}, ${offer.label.toLowerCase()}${price(me, offer.cost)} ?`)) return
              if (await act(() => activate(found.mac, offer.plan, name), 'Appareil activé. Le client doit choisir Refresh dans l’application.')) type('')
            }}>Activer {offer.label.toLowerCase()}{price(me, offer.cost)}</button>
          ))}
        </div>
        {me.role !== 'SUPER' && me.points < 2 && <p className="muted small" style={{ margin: 0 }}>Il vous reste {points(me.points)}. Demandez des points à votre revendeur.</p>}
      </div>}
    </section>
  )
}

function DeviceRow({ me, device, busy, act }: { me: Me; device: Device; busy: boolean; act: Act }) {
  const [plan, setPlan] = useState(OFFERS[0].plan)
  const blocked = device.status === 'BLOCKED'
  const label = device.client_name || device.mac
  const offer = OFFERS.find((item) => item.plan === plan)!
  const update = (isBlocked: boolean | null, name: string | null, success: string) =>
    act(() => supabase.rpc('panel_update_device', { p_mac: device.mac, p_blocked: isBlocked, p_client_name: name }), success)

  return (
    <tr>
      <td>
        <strong>{device.client_name || <span className="muted">Sans nom</span>}</strong><br />
        {device.owner_id !== me.id && <span className="muted">{device.owner_name ? `Chez ${device.owner_name}` : 'Sans revendeur'}<br /></span>}
        <button disabled={busy} onClick={() => {
          const name = window.prompt('Nom du client', device.client_name)
          if (name !== null) update(null, name.trim(), 'Nom enregistré.')
        }}>Renommer</button>
      </td>
      <td style={{ whiteSpace: 'nowrap' }}>
        <strong>{dateAndTime(device.last_seen_at)}</strong><br />
        {isOnline(device) ? <span className="online">En ligne</span> : <span className="muted">{ago(device.last_seen_at)}</span>}
      </td>
      <td>
        <span className="mono">{device.mac}</span><br />
        <span className="muted">{device.model}<br />
          {device.device_key && <>Code <span className="mono">{device.device_key}</span><br /></>}
          {device.playlist_count} playlist{device.playlist_count > 1 ? 's' : ''}</span>
      </td>
      <td><span className={`status ${device.status}`}>{STATUS[device.status]}</span><br /><span className="muted">{until(device)}</span></td>
      <td>
        {device.plan === 'PERMANENT' && !blocked ? <span className="muted">Rien à renouveler</span> : <div className="row">
          <select aria-label={`Activation pour ${label}`} value={plan} onChange={(event) => setPlan(event.target.value)}>
            {OFFERS.map((item) => <option key={item.plan} value={item.plan}>{item.label}{price(me, item.cost)}</option>)}
          </select>
          <button className="primary" disabled={busy || blocked || (me.role !== 'SUPER' && me.points < offer.cost)} onClick={() => {
            if (window.confirm(`Activer ${label}, ${offer.label.toLowerCase()}${price(me, offer.cost)} ?`)) {
              act(() => activate(device.mac, plan, null), 'Appareil activé. Le client doit choisir Refresh dans l’application.')
            }
          }}>{device.status === 'ACTIVE' ? 'Prolonger' : 'Activer'}</button>
        </div>}
      </td>
      <td>
        <div className="row">
          <button disabled={busy} onClick={() => {
            if (blocked || window.confirm(`Bloquer ${label} ? L’application s’arrêtera de fonctionner pour ce client.`)) update(!blocked, null, blocked ? 'Appareil débloqué.' : 'Appareil bloqué.')
          }}>{blocked ? 'Débloquer' : 'Bloquer'}</button>
          {me.role === 'SUPER' && <button className="danger" disabled={busy} onClick={() => {
            if (window.confirm(`Supprimer ${label}, son activation et ses playlists ? Cette action est définitive.`)) {
              act(() => supabase.rpc('admin_delete_device', { p_mac: device.mac }), 'Appareil supprimé.')
            }
          }}>Supprimer</button>}
        </div>
      </td>
    </tr>
  )
}
