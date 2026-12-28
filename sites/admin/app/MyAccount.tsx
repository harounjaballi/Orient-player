'use client'

import { FormEvent, useEffect, useState } from 'react'
import Mfa from './Mfa'
import { Act, Me, ROLES, supabase } from './shared'

export default function MyAccount({ me, busy, act }: { me: Me; busy: boolean; act: Act }) {
  const [whatsapp, setWhatsapp] = useState<string | null>(null)
  useEffect(() => { supabase.rpc('panel_whatsapp').then(({ data }) => setWhatsapp(data ? `+${data}` : '')) }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const password = String(new FormData(form).get('password'))
    const changed = await act(async () => {
      const { error } = await supabase.auth.updateUser({ password })
      return { data: error ? { ok: false, error: error.code } : { ok: true }, error: null }
    }, 'Mot de passe changé.')
    if (changed) form.reset()
  }

  return <>
    <form className="panel" style={{ maxWidth: 480 }} onSubmit={submit}>
      <div><h3>{me.name}</h3><p className="muted" style={{ margin: 0 }}>{me.email}, {ROLES[me.role].toLowerCase()}</p></div>
      <label>Nouveau mot de passe, 8 caractères au moins<input name="password" type="password" required minLength={8} maxLength={72} autoComplete="new-password" /></label>
      <div className="row"><button className="primary" disabled={busy}>Changer le mot de passe</button></div>
    </form>
    {whatsapp !== null && <form className="panel" style={{ maxWidth: 480 }} onSubmit={(event) => {
      event.preventDefault()
      act(() => supabase.rpc('panel_set_whatsapp', { p_number: whatsapp }), 'Numéro enregistré.')
    }}>
      <h3>WhatsApp pour les renouvellements</h3>
      <label>Numéro, avec l’indicatif du pays<input type="tel" value={whatsapp} placeholder="+216 20 123 456" maxLength={24} onChange={(event) => setWhatsapp(event.target.value)} /></label>
      <p className="muted small" style={{ margin: 0 }}>
        {me.role === 'SUPER' ? 'Affiché aux clients 7, 3 et 1 jours avant la fin. Les clients d’un revendeur voient le numéro de ce revendeur, s’il en a mis un.'
          : 'Affiché à vos clients 7, 3 et 1 jours avant la fin de leur abonnement.'} Laissez vide pour ne rien afficher.</p>
      <div className="row"><button className="primary" disabled={busy}>Enregistrer</button></div>
    </form>}
    {me.role === 'SUPER' && <Mfa />}
  </>
}
