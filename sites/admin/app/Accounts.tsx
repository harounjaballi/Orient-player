'use client'

import { FormEvent, useState } from 'react'
import { Account, accountsFunction, Act, Me, Panel, points, ROLES, supabase } from './shared'

export default function Accounts({ panel, busy, act }: { panel: Panel; busy: boolean; act: Act }) {
  const { me, accounts } = panel
  const [adding, setAdding] = useState(false)

  return <>
    <div className="row between" style={{ marginBottom: 14 }}>
      <h2 style={{ margin: 0 }}>Comptes</h2>
      {!adding && <button className="primary" onClick={() => setAdding(true)}>Ajouter un compte</button>}
    </div>
    {adding && <NewAccount busy={busy} act={act} onClose={() => setAdding(false)} />}
    {accounts.length === 0
      ? <p className="muted">Aucun compte. Ajoutez un revendeur ou un utilisateur, puis versez-lui des points.</p>
      : <div className="scroll"><table>
        <thead><tr><th>Compte</th><th>Type</th><th>Points</th><th>Clients</th><th>Verser des points</th><th>Actions</th></tr></thead>
        <tbody>{accounts.map((account) => <AccountRow key={account.id} me={me} account={account} busy={busy} act={act} />)}</tbody>
      </table></div>}
  </>
}

function NewAccount({ busy, act, onClose }: { busy: boolean; act: Act; onClose: () => void }) {
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const { name, email, password, role } = Object.fromEntries(new FormData(event.currentTarget)) as Record<string, string>
    const created = await act(() => accountsFunction({ action: 'create', name, email, password, role }),
      `Compte créé pour ${email.trim()}. Envoyez-lui l’adresse de ce panneau et son mot de passe.`)
    if (created) onClose()
  }

  return (
    <form className="panel" style={{ maxWidth: 520 }} onSubmit={submit}>
      <fieldset>
        <legend>Type de compte</legend>
        <label className="choice"><input type="radio" name="role" value="RESELLER" defaultChecked /><span><strong>Revendeur</strong><br />Active des clients et crée des comptes sous lui.</span></label>
        <label className="choice"><input type="radio" name="role" value="USER" /><span><strong>Utilisateur</strong><br />Active des clients, sans créer de comptes.</span></label>
      </fieldset>
      <label>Nom<input name="name" required maxLength={80} autoComplete="off" /></label>
      <label>E-mail de connexion<input name="email" type="email" required autoComplete="off" /></label>
      <label>Mot de passe, 8 caractères au moins<input name="password" type="text" required minLength={8} maxLength={72} autoComplete="off" /></label>
      <p className="muted small" style={{ margin: 0 }}>Il pourra le changer dans Mon compte.</p>
      <div className="row"><button className="primary" disabled={busy}>{busy ? 'Création…' : 'Créer le compte'}</button><button type="button" onClick={onClose}>Annuler</button></div>
    </form>
  )
}

function AccountRow({ me, account, busy, act }: { me: Me; account: Account; busy: boolean; act: Act }) {
  const [amount, setAmount] = useState('')
  // Un revendeur gère les comptes qu'il a créés ; ceux créés plus bas dépendent de leur propre revendeur.
  const managed = me.role === 'SUPER' || account.parent_id === me.id
  const count = Number(amount)
  const valid = Number.isInteger(count) && count > 0

  async function transfer(sign: 1 | -1) {
    const question = sign > 0 ? `Verser ${points(count)} à ${account.name} ?` : `Reprendre ${points(count)} à ${account.name} ?`
    if (!window.confirm(question)) return
    const done = await act(() => supabase.rpc('panel_transfer', { p_to: account.id, p_amount: sign * count }),
      sign > 0 ? `${points(count)} versé${count > 1 ? 's' : ''} à ${account.name}.` : `${points(count)} repris à ${account.name}.`)
    if (done) setAmount('')
  }

  return (
    <tr>
      <td><strong>{account.name}</strong>{!account.active && <span className="status BLOCKED"> Suspendu</span>}<br />
        <span className="muted">{account.email}{account.parent_id !== me.id && account.parent_name && <><br />Sous {account.parent_name}</>}</span></td>
      <td>{ROLES[account.role]}</td>
      <td><b>{account.points.toLocaleString('fr-FR')}</b></td>
      <td>{account.device_count}</td>
      <td>{managed ? <div className="row">
        <input className="amount" type="number" min={1} max={100000} step={1} aria-label={`Points pour ${account.name}`} value={amount} onChange={(event) => setAmount(event.target.value)} />
        <button className="primary" disabled={busy || !valid || !account.active} onClick={() => transfer(1)}>Verser</button>
        {me.role === 'SUPER' && <button disabled={busy || !valid} onClick={() => transfer(-1)}>Reprendre</button>}
      </div> : <span className="muted">Par {account.parent_name}</span>}</td>
      <td>{managed && <div className="row">
        <button disabled={busy} onClick={() => {
          const password = window.prompt(`Nouveau mot de passe pour ${account.name}, 8 caractères au moins`)
          if (password) act(() => accountsFunction({ action: 'password', id: account.id, password }), `Mot de passe de ${account.name} changé.`)
        }}>Mot de passe</button>
        <button className={account.active ? 'danger' : ''} disabled={busy} onClick={() => {
          if (!account.active || window.confirm(`Suspendre ${account.name} ? Il ne pourra plus utiliser le panneau. Ses clients restent actifs.`)) {
            act(() => supabase.rpc('panel_update_account', { p_id: account.id, p_active: !account.active, p_name: null }), account.active ? 'Compte suspendu.' : 'Compte réactivé.')
          }
        }}>{account.active ? 'Suspendre' : 'Réactiver'}</button>
      </div>}</td>
    </tr>
  )
}
