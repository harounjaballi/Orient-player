'use client'

import { FormEvent, useState } from 'react'
import { supabase } from './shared'

export default function Login() {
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
        <h1><img src="/logo.png" alt="" width={36} height={36} />Orient <em>Player</em></h1>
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
