'use client'

import { FormEvent } from 'react'
import Mfa from './Mfa'
import { Act, Me, ROLES, supabase } from './shared'

export default function MyAccount({ me, busy, act }: { me: Me; busy: boolean; act: Act }) {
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
    {me.role === 'SUPER' && <Mfa />}
  </>
}
