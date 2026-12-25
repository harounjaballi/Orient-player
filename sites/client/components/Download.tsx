import Link from 'next/link'
import { Lang, PATHS, translate } from './lang'

const ADDRESS = 'orient-player-client.vercel.app/apk'

const LIGHT_ADDRESS = 'orient-player-client.vercel.app/apk-leger'

type Release = { version?: string; date?: string; size?: string; lightSize?: string }

/** null : aucune version publiée. Objet vide : GitHub ne répond pas, mais le lien reste valable. */
async function latestRelease(lang: Lang): Promise<Release | null> {
  try {
    const response = await fetch('https://api.github.com/repos/harounjaballi/Orient-player/releases/latest', { next: { revalidate: 600 } })
    if (response.status === 404) return null
    if (!response.ok) return {}
    const release = await response.json()
    const apk = release.assets.find((asset: { name: string }) => asset.name === 'OrientPlayer.apk')
    if (!apk) return null
    const light = release.assets.find((asset: { name: string }) => asset.name === 'OrientPlayer-leger.apk')
    const megabytes = (bytes: number) => `${Math.round(bytes / 1_000_000)} ${lang === 'en' ? 'MB' : 'Mo'}`
    return {
      version: release.tag_name.replace(/^v/, ''),
      date: new Date(release.published_at).toLocaleDateString(lang === 'en' ? 'en-GB' : 'fr-FR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Paris' }),
      size: megabytes(apk.size),
      lightSize: light && megabytes(light.size),
    }
  } catch {
    return {}
  }
}

export default async function Download({ lang }: { lang: Lang }) {
  const t = translate(lang)
  const release = await latestRelease(lang)
  const address = <strong className="address">{ADDRESS}</strong>
  return (
    <main className="page">
      <h1>{t('Téléchargement', 'Download')}</h1>
      <section className="download">
        <div>
          <h2>{t('Orient Player pour Android', 'Orient Player for Android')}</h2>
          <p>{t('Un seul fichier pour téléphone, tablette, Android TV et Fire TV. Android 5 ou plus récent.', 'One file for phones, tablets, Android TV and Fire TV. Android 5 or later.')}</p>
          {release ? <>
            <a className="button primary" href="/apk">{t('Télécharger l’APK', 'Download the APK')}</a>
            {release.version && <p className="small">{t(`Version ${release.version} du ${release.date}, ${release.size}`, `Version ${release.version}, ${release.date}, ${release.size}`)}</p>}
          </> : <p className="notice">{t('La première version sera disponible ici très bientôt.', 'The first version will be available here very soon.')} <Link href={PATHS.contact[lang]}>{t('Écrivez-nous pour être prévenu', 'Write to us to be notified')}</Link>.</p>}
        </div>
        {release && <figure><img src="/qr-telechargement.svg" width={164} height={164} alt={t('QR code de téléchargement', 'Download QR code')} /><figcaption>{t('Scannez avec le téléphone', 'Scan with your phone')}</figcaption></figure>}
      </section>

      <p className="notice">{t('L’application est un simple lecteur, livré vide. Elle ne contient aucune chaîne ni playlist : préparez la vôtre.', 'The app is just a player and comes empty. It includes no channels or playlists, so have your own ready.')}</p>

      <div className="guides">
        <section>
          <h2>{t('Sur téléphone ou tablette', 'On a phone or tablet')}</h2>
          <ol>
            <li>{t('Touchez « Télécharger l’APK », puis ouvrez le fichier.', 'Tap “Download the APK”, then open the file.')}</li>
            <li>{t('Android demande une autorisation pour ce navigateur : acceptez-la, puis revenez en arrière.', 'Android asks for permission for this browser: allow it, then go back.')}</li>
            <li>{t('Touchez « Installer ».', 'Tap “Install”.')}</li>
          </ol>
        </section>
        <section>
          <h2>{t('Sur Android TV ou box Android', 'On Android TV or an Android box')}</h2>
          <ol>
            <li>{t('Installez l’application Downloader depuis le Play Store de la télé.', 'Install the Downloader app from the TV’s Play Store.')}</li>
            <li>{t('Tapez cette adresse :', 'Type this address:')} {address}</li>
            <li>{t('Autorisez Downloader à installer des applications, puis choisissez « Installer ».', 'Allow Downloader to install apps, then choose “Install”.')}</li>
          </ol>
        </section>
        <section>
          <h2>{t('Sur Fire TV', 'On Fire TV')}</h2>
          <ol>
            <li>{t('Installez l’application Downloader depuis l’Appstore Amazon.', 'Install the Downloader app from the Amazon Appstore.')}</li>
            <li>{t('Dans les paramètres de la Fire TV, autorisez Downloader à installer des applications inconnues.', 'In the Fire TV settings, allow Downloader to install unknown apps.')}</li>
            <li>{t('Dans Downloader, tapez', 'In Downloader, type')} {address}{t(', puis installez.', ', then install.')}</li>
          </ol>
        </section>
      </div>
      {release?.lightSize && <section>
        <h2>{t('Ancienne box ou télé, ou peu de place', 'Older box or TV, or little storage')}</h2>
        <p>{t(`Si l’installation est refusée ou si la mémoire est presque pleine, prenez la version légère (${release.lightSize}). Elle a les mêmes fonctions.`, `If the install fails or storage is almost full, use the light version (${release.lightSize}). It has the same features.`)}</p>
        <p><a className="button" href="/apk-leger">{t('Télécharger la version légère', 'Download the light version')}</a></p>
        <p className="small">{t('Adresse à taper dans Downloader :', 'Address to type in Downloader:')} <strong className="address">{LIGHT_ADDRESS}</strong></p>
        <p className="small">{t('Certains appareils très récents n’acceptent que la version complète.', 'Some very recent devices only accept the full version.')}</p>
      </section>}
      <p>{t('Pour une mise à jour, installez le nouveau fichier par-dessus l’ancien. Vos playlists sont conservées.', 'To update, install the new file over the old one. Your playlists are kept.')}</p>
      <p>{t('Application installée ?', 'App installed?')} <Link href={PATHS.playlist[lang]}>{t('Ajoutez maintenant votre playlist', 'Add your playlist now')}</Link>.</p>
    </main>
  )
}
