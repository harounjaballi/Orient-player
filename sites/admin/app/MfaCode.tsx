'use client'

import { FormEvent, useState } from 'react'
import { supabase } from './shared'

export const codeError = (code?: string) => code === 'mfa_verification_failed'
  ? 'Code incorrect ou expiré. Tapez le code affiché maintenant, et vérifiez que l’heure de votre téléphone est automatique.'
  : 'Vérification impossible pour le moment. Réessayez dans quelques minutes.'

export function CodeField() {
  return <label>Code à 6 chiffres de votre application
    <input className="mono" name="code" inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} required autoFocus />
  </label>
}

/** Deuxième étape de la connexion, après le mot de passe. */
export default function MfaCode({ onDone }: { onDone: () => Promise<void> }) {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const code = String(new FormData(event.currentTarget).get('code'))
    setBusy(true)
    setError('')
    const { data } = await supabase.auth.mfa.listFactors()
    const factor = data?.totp[0]
    const result = factor ? await supabase.auth.mfa.challengeAndVerify({ factorId: factor.id, code }) : null
    if (result && !result.error) await onDone()
    else setError(codeError(result?.error?.code))
    setBusy(false)
  }

  return (
    <main>
      <section className="panel narrow">
        <h1>Orient <em>Player</em></h1>
        <p className="muted">Double authentification</p>
        {error && <p role="alert" className="notice bad">{error}</p>}
        <form onSubmit={submit}>
          <CodeField />
          <button className="primary" disabled={busy}>{busy ? 'Vérification…' : 'Vérifier'}</button>
          <button type="button" onClick={() => supabase.auth.signOut()}>Se déconnecter</button>
        </form>
      </section>
    </main>
  )
}
