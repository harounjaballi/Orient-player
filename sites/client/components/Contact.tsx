import ContactForm from './ContactForm'
import { Lang, translate } from './lang'

export default function Contact({ lang }: { lang: Lang }) {
  const t = translate(lang)
  return (
    <main className="page login">
      <div>
        <h1>Contact</h1>
        <p className="lead">{t('Une activation, un problème, une question ? Écrivez-nous.', 'An activation, a problem, a question? Write to us.')}</p>
        <h2>{t('Pour une réponse plus rapide', 'For a faster reply')}</h2>
        <p>{t('Indiquez l’adresse MAC affichée en haut de l’accueil de l’application. Elle permet de retrouver votre appareil.', 'Include the MAC address shown at the top of the app’s home screen. It lets us find your device.')}</p>
        <p>{t('N’envoyez jamais le mot de passe de votre playlist.', 'Never send your playlist password.')}</p>
        <p>{t('Nous ne fournissons ni playlist, ni chaîne, ni abonnement IPTV : inutile de nous en demander.', 'We do not provide playlists, channels or IPTV subscriptions, so we cannot help you get one.')}</p>
      </div>
      <ContactForm lang={lang} />
    </main>
  )
}
