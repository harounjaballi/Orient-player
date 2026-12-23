import type { Metadata } from 'next'
import ContactForm from './ContactForm'

export const metadata: Metadata = { title: 'Contact' }

export default function Page() {
  return (
    <main className="page login">
      <div>
        <h1>Contact</h1>
        <p className="lead">Une activation, un problème, une question ? Écrivez-nous.</p>
        <h2>Pour une réponse plus rapide</h2>
        <p>Indiquez l’adresse MAC affichée en haut de l’accueil de l’application. Elle permet de retrouver votre appareil.</p>
        <p>N’envoyez jamais le mot de passe de votre playlist.</p>
      </div>
      <ContactForm />
    </main>
  )
}
