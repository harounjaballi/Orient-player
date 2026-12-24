import { dateTime, Move, Panel, PLANS } from './shared'

function describe(move: Move, myId: string) {
  if (move.kind === 'ACTIVATION') return <>Activation {PLANS[move.plan]?.toLowerCase()} de <span className="mono">{move.mac}</span>{move.from_id !== myId && ` par ${move.from_name}`}</>
  if (move.kind === 'REPRISE') return `Points repris à ${move.from_id === myId ? 'votre compte' : move.from_name} par ${move.to_id === myId ? 'vous' : move.to_name}`
  if (move.from_id === myId) return `Versement à ${move.to_name}`
  return move.to_id === myId ? `Versement reçu de ${move.from_name}` : `Versement de ${move.from_name} à ${move.to_name}`
}

export default function Points({ panel }: { panel: Panel }) {
  const { me, moves } = panel
  return <>
    <section className="panel">
      <h2 style={{ marginTop: 0 }}>Prix des activations</h2>
      <p style={{ margin: 0 }}>1 an : <strong>1 point</strong>. À vie : <strong>2 points</strong>.{me.role === 'SUPER' && ' Vos propres activations sont gratuites.'}</p>
    </section>
    <h2>Mouvements</h2>
    {moves.length === 0 ? <p className="muted">Aucun mouvement de points.</p> : <div className="scroll"><table>
      <thead><tr><th>Date</th><th>Mouvement</th><th>Points</th></tr></thead>
      <tbody>{moves.map((move) => {
        // Le signe suit le compte connecté ; pour le super admin, dont les points sont illimités, on montre la quantité.
        const sign = me.role === 'SUPER' || move.amount === 0 ? '' : move.to_id === me.id ? '+' : '−'
        return <tr key={move.id}><td>{dateTime(move.created_at)}</td><td>{describe(move, me.id)}</td><td><b>{sign}{move.amount.toLocaleString('fr-FR')}</b></td></tr>
      })}</tbody>
    </table></div>}
  </>
}
