import Link from 'next/link'
import Demo from './Demo'
import QrRedirect from './QrRedirect'
import { Lang, PATHS, translate } from './lang'

export default function Home({ lang }: { lang: Lang }) {
  const t = translate(lang)
  return (
    <main>
      <QrRedirect to={PATHS.playlist[lang]} />
      <section className="room">
        <div className="wrap intro">
          <h1>{t('Toute votre télé, bien rangée.', 'All your TV, neatly arranged.')}</h1>
          <div>
            <p>{t('Orient Player est un lecteur : il affiche les chaînes, films et séries de votre propre playlist, sur téléphone comme sur la télé.',
              'Orient Player is a player: it shows the channels, movies and series from your own playlist, on your phone and on your TV.')}</p>
            <div className="row">
              <Link className="button primary" href={PATHS.download[lang]}>{t('Télécharger l’application', 'Download the app')}</Link>
              <Link className="button" href={PATHS.playlist[lang]}>{t('Ajouter ma playlist', 'Add my playlist')}</Link>
            </div>
          </div>
        </div>
        <Demo lang={lang} />
      </section>

      <section className="only-player">
        <div className="wrap">
          <h2>{t('Un lecteur, et rien d’autre', 'A player, and nothing else')}</h2>
          <div>
            <p>{t('Orient Player ne fournit, n’héberge et ne vend aucun contenu : ni chaîne, ni film, ni série, ni playlist, ni abonnement IPTV. L’application est livrée vide.',
              'Orient Player does not provide, host or sell any content: no channels, movies, series, playlists or IPTV subscriptions. The app comes empty.')}</p>
            <p>{t('Vous ajoutez la playlist de votre choix et vous devez avoir le droit d’utiliser ce qu’elle contient. Les radios viennent de l’annuaire public Radio Browser.',
              'You add the playlist of your choice, and you must have the right to use what it contains. Radio stations come from the public Radio Browser directory.')}</p>
          </div>
        </div>
      </section>

      <section className="wrap phone">
        <div className="handset"><img src="/captures/telephone.webp" width={1600} height={720} loading="lazy" alt={t('L’écran TV en direct d’Orient Player sur un téléphone', 'The Orient Player live TV screen on a phone')} /></div>
        <div>
          <h2>{t('Le même écran dans la poche', 'The same screen in your pocket')}</h2>
          <p>{t('Sur téléphone, vous gardez la liste des chaînes, l’image et le programme sous les yeux. Touchez l’image pour passer en plein écran.',
            'On your phone, the channel list, the picture and the programme stay in view. Tap the picture to go full screen.')}</p>
        </div>
      </section>

      <section className="wrap details">
        <figure>
          <div className="crop guide"><img src="/captures/live.webp" alt={t('Le programme en cours, son avancement et le programme suivant', 'The current programme, its progress and the next one')} loading="lazy" /></div>
          <figcaption><h2>{t('Ce qui passe, et ce qui suit', 'What’s on, and what’s next')}</h2><p>{t('Quand votre playlist contient un guide TV, chaque chaîne affiche l’émission en cours, le temps restant et la suivante.',
            'When your playlist includes a TV guide, each channel shows the current programme, the time left and the next one.')}</p></figcaption>
        </figure>
        <figure>
          <div className="crop episodes"><img src="/captures/series.webp" alt={t('La fiche d’une série avec ses épisodes', 'A series page with its episodes')} loading="lazy" /></div>
          <figcaption><h2>{t('Les séries, saison par saison', 'Series, season by season')}</h2><p>{t('Choisissez une série, puis un épisode. Les favoris et les vidéos commencées se retrouvent au même endroit.',
            'Pick a series, then an episode. Favourites and videos you have started are kept in one place.')}</p></figcaption>
        </figure>
      </section>

      <section className="start">
        <div className="wrap">
          <h2>{t('Prêt en trois étapes', 'Ready in three steps')}</h2>
          <ol>
            <li><h3>{t('Installez l’application', 'Install the app')}</h3><p>{t('Sur votre téléphone, votre box Android TV ou votre Fire TV.', 'On your phone, Android TV box or Fire TV.')}</p><Link href={PATHS.download[lang]}>{t('Voir les téléchargements', 'See downloads')}</Link></li>
            <li><h3>{t('Notez l’adresse MAC et la clé', 'Note the MAC address and key')}</h3><p>{t('Elles s’affichent dans l’application. Le QR code évite de les recopier.', 'The app displays both. Scan the QR code to avoid typing them.')}</p></li>
            <li><h3>{t('Ajoutez votre playlist ici', 'Add your playlist here')}</h3><p>{t('Xtream Codes, lien M3U ou portail Stalker. Elle arrive dans l’application dès que l’appareil est activé.', 'Xtream Codes, M3U link or Stalker portal. It reaches the app once the device is activated.')}</p><Link href={PATHS.playlist[lang]}>{t('Ouvrir Ma playlist', 'Open My playlist')}</Link></li>
          </ol>
        </div>
      </section>
    </main>
  )
}
