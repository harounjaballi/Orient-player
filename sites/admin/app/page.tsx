'use client'

import { useCallback, useEffect, useState } from 'react'
import Accounts from './Accounts'
import Backup from './Backup'
import Capacity from './Capacity'
import Crashes from './Crashes'
import Devices from './Devices'
import Login from './Login'
import MfaCode from './MfaCode'
import MyAccount from './MyAccount'
import Notices from './Notices'
import Points from './Points'
import { Act, Admin, dateTime, errorText, Panel, PLANS, points, ROLES, supabase } from './shared'

const ACTIONS: Record<string, string> = {
  NOUVEL_APPAREIL: 'Nouvel appareil', ABONNEMENT: 'Activation', PLAYLIST: 'Playlist enregistrée',
  PLAYLIST_SUPPRIMEE: 'Playlist supprimée', BLOCAGE: 'Blocage', DEBLOCAGE: 'Déblocage', SUPPRESSION: 'Appareil supprimé', NETTOYAGE: 'Nettoyage automatique',
}
type Tab = 'devices' | 'accounts' | 'points' | 'notices' | 'messages' | 'logs' | 'crashes' | 'capacity' | 'backup' | 'settings' | 'me'

export default function Page() {
  const [userId, setUserId] = useState<string | null | undefined>(undefined)

  useEffect(() => {
    const { data } = supabase.auth.onAuthStateChange((_event, session) => setUserId(session?.user.id ?? null))
    return () => data.subscription.unsubscribe()
  }, [])

  if (userId === undefined) return <main><p className="muted">Chargement…</p></main>
  return userId ? <Dashboard key={userId} /> : <Login />
}

function Dashboard() {
  const [data, setData] = useState<Panel | null>(null)
  const [admin, setAdmin] = useState<Admin | null>(null)
  const [notice, setNotice] = useState<{ ok: boolean; text: string } | null>(null)
  const [busy, setBusy] = useState(false)
  const [codeNeeded, setCodeNeeded] = useState(false)
  const [tab, setTab] = useState<Tab>('devices')

  const load = useCallback(async () => {
    const { data: panel, error } = await supabase.rpc('panel_overview')
    // La base refuse un mot de passe seul quand la double authentification est activée.
    setCodeNeeded(error?.message === 'mfa_required')
    if (error?.message === 'mfa_required') return
    if (error) {
      setData(null)
      setNotice({ ok: false, text: error.code === '42501' ? 'Ce compte est suspendu ou n’a pas accès au panneau. Contactez votre revendeur.' : 'Données indisponibles. Réessayez plus tard.' })
      return
    }
    setData(panel)
    if (panel.me.role === 'SUPER') {
      const { data: overview } = await supabase.rpc('admin_overview')
      if (overview) setAdmin({ trial_days: overview.trial_days, logs: overview.logs, messages: overview.messages ?? [] })
    }
  }, [])

  useEffect(() => { load() }, [load])

  const act: Act = async (action, success) => {
    setBusy(true)
    setNotice(null)
    const { data: result, error } = await action()
    const ok = !error && result?.ok === true
    await load()
    setNotice({ ok, text: ok ? success : errorText(result?.error) })
    setBusy(false)
    window.scrollTo({ top: 0, behavior: 'smooth' })
    return ok
  }

  if (codeNeeded) return <MfaCode onDone={load} />

  const role = data?.me.role
  const tabs: [Tab, string, boolean][] = [
    ['devices', 'Appareils', true],
    ['accounts', 'Comptes', role !== 'USER'],
    ['points', 'Points', true],
    ['notices', 'Notifications', role === 'SUPER'],
    ['messages', `Messages${admin?.messages.length ? ` (${admin.messages.length})` : ''}`, role === 'SUPER'],
    ['logs', 'Historique', role === 'SUPER'],
    ['crashes', 'Plantages', role === 'SUPER'],
    ['capacity', 'Capacité', role === 'SUPER'],
    ['backup', 'Sauvegarde', role === 'SUPER'],
    ['settings', 'Réglages', role === 'SUPER'],
    ['me', 'Mon compte', true],
  ]

  return (
    <main className="wide">
      <header>
        <div>
          <h1><img src="/logo.png" alt="" width={36} height={36} />Orient <em>Player</em></h1>
          {data && <p className="muted small" style={{ margin: 0 }}>{data.me.role === 'SUPER' ? data.me.email : `${data.me.name}, ${ROLES[data.me.role].toLowerCase()}`}</p>}
        </div>
        <div className="row">
          {data && <span className="balance">{data.me.role === 'SUPER' ? 'Points illimités' : points(data.me.points)}</span>}
          <button onClick={() => { setNotice(null); load() }}>Actualiser</button>
          <button onClick={() => supabase.auth.signOut()}>Se déconnecter</button>
        </div>
      </header>
      {data && <nav className="row tabs" aria-label="Rubriques">
        {tabs.filter(([, , shown]) => shown).map(([id, label]) => (
          <button key={id} aria-pressed={tab === id} onClick={() => { setNotice(null); setTab(id) }}>{label}</button>
        ))}
      </nav>}
      {notice && <p role={notice.ok ? 'status' : 'alert'} className={`notice ${notice.ok ? 'ok' : 'bad'}`}>{notice.text}</p>}
      {!data && !notice && <p className="muted">Chargement…</p>}

      {data && tab === 'devices' && <Devices panel={data} busy={busy} act={act} />}
      {data && tab === 'accounts' && <Accounts panel={data} busy={busy} act={act} />}
      {data && tab === 'points' && <Points panel={data} />}
      {data && role === 'SUPER' && tab === 'crashes' && <Crashes busy={busy} act={act} />}
      {admin && tab === 'capacity' && <Capacity busy={busy} act={act} />}
      {data && role === 'SUPER' && tab === 'backup' && <Backup busy={busy} act={act} />}
      {data && role === 'SUPER' && tab === 'notices' && <Notices devices={data.devices} busy={busy} act={act} />}
      {data && tab === 'me' && <MyAccount me={data.me} busy={busy} act={act} />}

      {admin && tab === 'messages' && (admin.messages.length === 0
        ? <p className="muted">Aucun message. Ceux du formulaire de contact du site client arrivent ici.</p>
        : admin.messages.map((item) => (
          <section className="panel" key={item.id}>
            <div className="row between">
              <h3>{item.name}</h3>
              <button className="danger" disabled={busy} onClick={() => {
                if (window.confirm(`Supprimer le message de ${item.name} ?`)) act(() => supabase.rpc('admin_delete_message', { p_id: item.id }), 'Message supprimé.')
              }}>Supprimer</button>
            </div>
            <p className="muted small">{dateTime(item.created_at)}, répondre à : <strong>{item.contact}</strong>{item.mac && <>, appareil <span className="mono">{item.mac}</span></>}</p>
            <p style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', margin: 0 }}>{item.message}</p>
          </section>
        )))}

      {admin && tab === 'logs' && (admin.logs.length === 0 ? <p className="muted">Aucune activité.</p> : <div className="scroll"><table>
        <thead><tr><th>Date</th><th>Appareil</th><th>Action</th><th>Détail</th><th>Origine</th></tr></thead>
        <tbody>{admin.logs.map((log) => (
          <tr key={log.id}><td>{dateTime(log.created_at)}</td><td className="mono">{log.mac}</td><td>{ACTIONS[log.action] ?? log.action}</td>
            <td>{PLANS[log.detail] ?? log.detail}</td><td>{log.actor}</td></tr>
        ))}</tbody>
      </table></div>)}

      {admin && tab === 'settings' && (
        <form className="panel" style={{ maxWidth: 480 }} onSubmit={(event) => {
          event.preventDefault()
          const days = Number(new FormData(event.currentTarget).get('days'))
          act(() => supabase.rpc('admin_set_trial_days', { p_days: days }), 'Réglage enregistré.')
        }}>
          <label>Essai gratuit des nouveaux appareils, en jours
            <input key={admin.trial_days} name="days" type="number" min={0} max={365} required defaultValue={admin.trial_days} />
          </label>
          <p className="muted small">0 : chaque nouvel appareil attend une activation.</p>
          <div className="row"><button className="primary" disabled={busy}>Enregistrer</button></div>
        </form>
      )}
    </main>
  )
}
