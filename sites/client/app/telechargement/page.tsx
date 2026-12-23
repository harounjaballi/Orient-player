import type { Metadata } from 'next'
import Link from 'next/link'

export const metadata: Metadata = { title: 'Téléchargement' }
export const revalidate = 600

const ADDRESS = 'orient-player-client.vercel.app/apk'

type Release = { version?: string; date?: string; size?: string }

/** null : aucune version publiée. Objet vide : GitHub ne répond pas, mais le lien reste valable. */
async function latestRelease(): Promise<Release | null> {
  try {
    const response = await fetch('https://api.github.com/repos/harounjaballi/Orient-player/releases/latest', { next: { revalidate } })
    if (response.status === 404) return null
    if (!response.ok) return {}
    const release = await response.json()
    const apk = release.assets.find((asset: { name: string }) => asset.name === 'OrientPlayer.apk')
    if (!apk) return null
    return {
      version: release.tag_name.replace(/^v/, ''),
      date: new Date(release.published_at).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Paris' }),
      size: `${Math.round(apk.size / 1_000_000)} Mo`,
    }
  } catch {
    return {}
  }
}

export default async function Page() {
  const release = await latestRelease()
  return (
    <main className="page">
      <h1>Téléchargement</h1>
      <section className="download">
        <div>
          <h2>Orient Player pour Android</h2>
          <p>Un seul fichier pour téléphone, tablette, Android TV et Fire TV. Android 7 ou plus récent.</p>
          {release ? <>
            <a className="button primary" href="/apk">Télécharger l’APK</a>
            {release.version && <p className="small">Version {release.version} du {release.date}, {release.size}</p>}
          </> : <p className="notice">La première version sera disponible ici très bientôt. <Link href="/contact">Écrivez-nous</Link> pour être prévenu.</p>}
        </div>
        {release && <figure><img src="/qr-telechargement.svg" width={164} height={164} alt="QR code de téléchargement" /><figcaption>Scannez avec le téléphone</figcaption></figure>}
      </section>

      <div className="guides">
        <section>
          <h2>Sur téléphone ou tablette</h2>
          <ol>
            <li>Touchez « Télécharger l’APK », puis ouvrez le fichier.</li>
            <li>Android demande une autorisation pour ce navigateur : acceptez-la, puis revenez en arrière.</li>
            <li>Touchez « Installer ».</li>
          </ol>
        </section>
        <section>
          <h2>Sur Android TV ou box Android</h2>
          <ol>
            <li>Installez l’application Downloader depuis le Play Store de la télé.</li>
            <li>Tapez cette adresse : <strong className="address">{ADDRESS}</strong></li>
            <li>Autorisez Downloader à installer des applications, puis choisissez « Installer ».</li>
          </ol>
        </section>
        <section>
          <h2>Sur Fire TV</h2>
          <ol>
            <li>Installez l’application Downloader depuis l’Appstore Amazon.</li>
            <li>Dans les paramètres de la Fire TV, autorisez Downloader à installer des applications inconnues.</li>
            <li>Dans Downloader, tapez <strong className="address">{ADDRESS}</strong>, puis installez.</li>
          </ol>
        </section>
      </div>
      <p>Pour une mise à jour, installez le nouveau fichier par-dessus l’ancien. Vos playlists sont conservées.</p>
      <p>Application installée ? <Link href="/playlist">Ajoutez maintenant votre playlist</Link>.</p>
    </main>
  )
}
