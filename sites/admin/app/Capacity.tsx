'use client'

import { useCallback, useEffect, useState } from 'react'
import { Act, supabase } from './shared'

type Usage = {
  plan: 'FREE' | 'PRO'; db_bytes: number; accounts: number; playlists: number
  devices: number; devices_month: number; devices_week_new: number; devices_online: number
}

const MB = 1024 * 1024
/**
 * Consommation d'un appareil, volontairement arrondie au-dessus :
 * - base : 1,4 Ko mesuré avec 20 000 appareils (fiche, playlist, historique), compté 2 Ko ;
 * - transfert : 2,5 Ko toutes les 15 minutes (statut, playlists) et 1 Ko toutes les 10 minutes (notifications),
 *   4 heures par jour, 30 jours.
 */
const DEVICE_DB = 2 * 1024
const DEVICE_TRANSFER = (2.5 * 4 + 1 * 6) * 1024 * 4 * 30

/** Limites publiées sur supabase.com/pricing le 24/12/2026. */
const OFFERS = {
  FREE: { label: 'Gratuite', price: '0 $', db: 500 * MB, transfer: 5 * 1024 * MB, accounts: 50_000, backup: 'Aucune', pause: 'Après 1 semaine sans activité' },
  PRO: { label: 'Pro', price: '25 $ par mois', db: 8 * 1024 * MB, transfer: 250 * 1024 * MB, accounts: 100_000, backup: 'Chaque jour, gardée 7 jours', pause: 'Jamais' },
}
type Offer = (typeof OFFERS)['FREE']

const number = (value: number) => value.toLocaleString('fr-FR')
const size = (bytes: number) => bytes >= 1024 * MB ? `${number(Math.round(bytes / 1024 / MB * 10) / 10)} Go` : `${number(Math.round(bytes / MB * 10) / 10)} Mo`
/** Arrondi à deux chiffres : ce sont des estimations. */
const rough = (value: number) => { const unit = 10 ** Math.max(0, Math.floor(Math.log10(value)) - 1); return Math.floor(value / unit) * unit }
const maxDevices = (offer: Offer) => rough(Math.min(offer.db / DEVICE_DB, offer.transfer / DEVICE_TRANSFER))

export default function Capacity({ busy, act }: { busy: boolean; act: Act }) {
  const [usage, setUsage] = useState<Usage | null>(null)
  const [failed, setFailed] = useState(false)

  const load = useCallback(async () => {
    const { data, error } = await supabase.rpc('admin_capacity')
    setFailed(!!error)
    if (!error) setUsage(data)
  }, [])
  useEffect(() => { load() }, [load])

  if (failed) return <p role="alert" className="notice bad">Capacité indisponible. Actualisez la page.</p>
  if (!usage) return <p className="muted">Chargement…</p>

  const offer = OFFERS[usage.plan]
  const capacity = maxDevices(offer)
  const gauges = [
    { label: 'Appareils utilisés ce mois-ci', used: usage.devices_month, max: capacity, show: number },
    { label: 'Espace de la base de données', used: usage.db_bytes, max: offer.db, show: size },
    { label: 'Transfert mensuel (estimé)', used: usage.devices_month * DEVICE_TRANSFER, max: offer.transfer, show: size },
    { label: 'Comptes revendeurs et utilisateurs', used: usage.accounts, max: offer.accounts, show: number },
  ]
  const highest = Math.max(...gauges.map((gauge) => gauge.used / gauge.max))
  const state = highest >= 0.9 ? 'bad' : highest >= 0.7 ? 'warn' : 'ok'
  const percent = `${highest < 0.01 ? 'moins de 1' : Math.round(highest * 100)} %`

  return <>
    <section className={`panel verdict ${state}`}>
      <h2>{state === 'ok' ? 'Votre serveur suffit pour le moment' : usage.plan === 'FREE' ? 'Passez à l’offre Pro de Supabase' : 'Votre serveur approche de sa limite'}</h2>
      <p>Vous utilisez {percent} de sa capacité. Vous pouvez encore ajouter environ <strong>{number(rough(Math.max(1, capacity - usage.devices_month)))} appareils</strong>.</p>
      {usage.plan === 'FREE' && <p className="muted" style={{ margin: 0 }}>L’offre gratuite ne fait aucune sauvegarde et se met en pause après une semaine sans activité. L’offre Pro est conseillée dès vos premiers clients payants.</p>}
    </section>

    <div className="stats">
      {[[usage.devices, 'Appareils enregistrés'], [usage.devices_online, 'Ouverts maintenant'], [usage.devices_week_new, 'Nouveaux cette semaine'], [usage.playlists, 'Playlists en ligne']].map(([value, label]) => (
        <div className="stat" key={label}><b>{number(Number(value))}</b>{label}</div>
      ))}
    </div>

    <section className="panel">
      <h3>Utilisation de l’offre {offer.label.toLowerCase()}</h3>
      {gauges.map(({ label, used, max, show }) => (
        <div className="gauge" key={label}>
          <div className="row between"><span>{label}</span><span className="muted">{show(used)} sur {show(max)}</span></div>
          <progress className={used / max >= 0.9 ? 'bad' : used / max >= 0.7 ? 'warn' : ''} max={max} value={used} aria-label={label} />
        </div>
      ))}
    </section>

    <h2>Quand changer d’offre</h2>
    <div className="scroll"><table>
      <thead><tr><th>Supabase</th><th>Gratuite</th><th>Pro</th></tr></thead>
      <tbody>
        <Row label="Prix" value={(item) => item.price} />
        <Row label="Appareils utilisés par mois (estimation)" value={(item) => `environ ${number(maxDevices(item))}`} />
        <Row label="Comptes revendeurs et utilisateurs" value={(item) => number(item.accounts)} />
        <Row label="Base de données" value={(item) => size(item.db)} />
        <Row label="Transfert par mois" value={(item) => size(item.transfer)} />
        <Row label="Sauvegarde automatique" value={(item) => item.backup} />
        <Row label="Mise en pause" value={(item) => item.pause} />
      </tbody>
    </table></div>

    <section className="panel" style={{ marginTop: 14 }}>
      <label style={{ maxWidth: 320 }}>Votre offre Supabase actuelle
        <select value={usage.plan} disabled={busy} onChange={async (event) => {
          const plan = event.target.value
          if (await act(() => supabase.rpc('admin_set_server_plan', { p_plan: plan }), 'Offre enregistrée.')) load()
        }}>
          <option value="FREE">Gratuite</option><option value="PRO">Pro</option>
        </select>
      </label>
      <p className="muted small" style={{ marginTop: 8 }}>Ce choix adapte seulement les calculs de cette page. L’abonnement se change sur supabase.com.</p>
      <ul className="muted small notes">
        <li>Les vidéos viennent du fournisseur de la playlist, pas de votre serveur : elles ne comptent pas ici.</li>
        <li>L’estimation suppose une application ouverte 4 heures par jour. Le transfert réel est visible sur supabase.com, menu Usage.</li>
        <li>Au-delà d’environ 5 000 appareils, ce panneau deviendra lent : il faudra afficher la liste par pages.</li>
        <li>Sites : l’offre gratuite de Vercel est réservée à un usage non commercial. Pour vendre, il faut son offre Pro, 20 $ par mois.</li>
        <li>Tarifs et limites relevés le 24/12/2026.</li>
      </ul>
    </section>
  </>
}

function Row({ label, value }: { label: string; value: (offer: Offer) => string }) {
  return <tr><td>{label}</td><td>{value(OFFERS.FREE)}</td><td>{value(OFFERS.PRO)}</td></tr>
}
