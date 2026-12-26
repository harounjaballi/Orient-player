'use client'

import { FormEvent, useCallback, useEffect, useState } from 'react'
import { Act, dateTime, Device, supabase } from './shared'

type Notice = {
  id: number; title: string; body: string; audience: keyof typeof AUDIENCES; mac: string | null; client_name: string | null
  created_at: string; expires_at: string; read_count: number
}
const AUDIENCES = { ALL: 'Tous les clients', TRIAL: 'Clients en essai gratuit', EXPIRED: 'Clients expirés', ONE: 'Un seul client' }

/** Combien de clients recevront l'envoi, d'après la liste des appareils déjà chargée. */
function count(devices: Device[], audience: string) {
  if (audience === 'TRIAL') return devices.filter((device) => device.plan === 'TRIAL' && device.status === 'ACTIVE').length
  if (audience === 'EXPIRED') return devices.filter((device) => device.status === 'EXPIRED').length
  return audience === 'ONE' ? 1 : devices.length
}

export default function Notices({ devices, busy, act }: { devices: Device[]; busy: boolean; act: Act }) {
  const [sent, setSent] = useState<Notice[] | null>(null)
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [audience, setAudience] = useState<keyof typeof AUDIENCES>('ALL')
  const [mac, setMac] = useState('')
  const [days, setDays] = useState(7)

  const load = useCallback(async () => {
    const { data } = await supabase.rpc('admin_notices')
    if (data) setSent(data)
  }, [])
  useEffect(() => { load() }, [load])

  async function send(event: FormEvent) {
    event.preventDefault()
    const client = devices.find((device) => device.mac === mac)
    const target = audience === 'ONE' ? client?.client_name || mac : `${AUDIENCES[audience].toLowerCase()} (${count(devices, audience)})`
    if (!window.confirm(`Envoyer « ${title.trim()} » à : ${target} ?`)) return
    const done = await act(() => supabase.rpc('admin_send_notice', { p_title: title, p_body: body, p_audience: audience, p_mac: mac, p_days: days }),
      'Notification envoyée. Elle s’affiche dans les 10 minutes si l’application est ouverte, sinon à la prochaine ouverture.')
    if (done) { setTitle(''); setBody(''); setMac('') }
    load()
  }

  return <>
    <form className="panel" style={{ maxWidth: 620 }} onSubmit={send}>
      <h2 style={{ margin: 0 }}>Envoyer une notification</h2>
      <label>Destinataires
        <select value={audience} onChange={(event) => setAudience(event.target.value as keyof typeof AUDIENCES)}>
          {Object.entries(AUDIENCES).map(([id, label]) => <option key={id} value={id}>{label}{id !== 'ONE' && ` (${count(devices, id)})`}</option>)}
        </select>
      </label>
      {audience === 'ONE' && <label>Client
        <select required value={mac} onChange={(event) => setMac(event.target.value)}>
          <option value="">Choisir un client</option>
          {devices.map((device) => <option key={device.mac} value={device.mac}>{device.client_name ? `${device.client_name}, ${device.mac}` : device.mac}</option>)}
        </select>
      </label>}
      <label>Titre<input required maxLength={80} value={title} onChange={(event) => setTitle(event.target.value)} /></label>
      <label>Message
        <textarea required maxLength={500} rows={4} value={body} onChange={(event) => setBody(event.target.value)} />
        <span className="small">{body.length} / 500</span>
      </label>
      <label>À afficher pendant
        <select value={days} onChange={(event) => setDays(Number(event.target.value))}>
          <option value={1}>1 jour</option><option value={7}>7 jours</option><option value={30}>30 jours</option>
        </select>
      </label>
      <p className="muted small" style={{ margin: 0 }}>Chaque client la voit une seule fois, à l’ouverture de l’application pendant cette durée.</p>
      <div className="row"><button className="primary" disabled={busy}>Envoyer</button></div>
    </form>

    <h2>Notifications envoyées</h2>
    {!sent ? <p className="muted">Chargement…</p> : sent.length === 0 ? <p className="muted">Aucune notification envoyée.</p> : sent.map((notice) => (
      <section className="panel" key={notice.id}>
        <div className="row between">
          <h3>{notice.title}</h3>
          <button className="danger" disabled={busy} onClick={async () => {
            if (!window.confirm(`Retirer « ${notice.title} » ? Les clients qui ne l’ont pas encore vue ne la verront pas.`)) return
            await act(() => supabase.rpc('admin_delete_notice', { p_id: notice.id }), 'Notification retirée.')
            load()
          }}>Retirer</button>
        </div>
        <p className="muted small">{dateTime(notice.created_at)}, {notice.audience === 'ONE' ? notice.client_name || notice.mac : AUDIENCES[notice.audience].toLowerCase()}, vue par {notice.read_count} client{notice.read_count > 1 ? 's' : ''}, {
          new Date(notice.expires_at) > new Date() ? `jusqu’au ${dateTime(notice.expires_at)}` : 'terminée'}</p>
        <p style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', margin: 0 }}>{notice.body}</p>
      </section>
    ))}
  </>
}
