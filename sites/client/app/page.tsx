import Link from 'next/link'
import Demo from './Demo'
import QrRedirect from './QrRedirect'

export default function Home() {
  return (
    <main>
      <QrRedirect />
      <section className="room">
        <div className="wrap intro">
          <h1>Toute votre télé, bien rangée.</h1>
          <div>
            <p>Orient Player réunit vos chaînes, films, séries et radios, sur téléphone comme sur la télé.</p>
            <div className="row">
              <Link className="button primary" href="/telechargement">Télécharger l’application</Link>
              <Link className="button" href="/playlist">Ajouter ma playlist</Link>
            </div>
          </div>
        </div>
        <Demo />
      </section>

      <section className="wrap phone">
        <div className="handset"><img src="/captures/telephone.webp" width={1600} height={720} loading="lazy" alt="L’écran TV en direct d’Orient Player sur un téléphone" /></div>
        <div>
          <h2>Le même écran dans la poche</h2>
          <p>Sur téléphone, vous gardez la liste des chaînes, l’image et le programme sous les yeux. Touchez l’image pour passer en plein écran.</p>
        </div>
      </section>

      <section className="wrap details">
        <figure>
          <div className="crop guide"><img src="/captures/live.webp" alt="Le programme en cours, son avancement et le programme suivant" loading="lazy" /></div>
          <figcaption><h2>Ce qui passe, et ce qui suit</h2><p>Quand votre fournisseur propose un guide TV, chaque chaîne affiche l’émission en cours, le temps restant et la suivante.</p></figcaption>
        </figure>
        <figure>
          <div className="crop episodes"><img src="/captures/series.webp" alt="La fiche d’une série avec ses épisodes" loading="lazy" /></div>
          <figcaption><h2>Les séries, saison par saison</h2><p>Choisissez une série, puis un épisode. Les favoris et les vidéos commencées se retrouvent au même endroit.</p></figcaption>
        </figure>
      </section>

      <section className="start">
        <div className="wrap">
          <h2>Prêt en trois étapes</h2>
          <ol>
            <li><h3>Installez l’application</h3><p>Sur votre téléphone, votre box Android TV ou votre Fire TV.</p><Link href="/telechargement">Voir les téléchargements</Link></li>
            <li><h3>Notez l’adresse MAC et la clé</h3><p>Elles s’affichent dans l’application. Le QR code évite de les recopier.</p></li>
            <li><h3>Ajoutez votre playlist ici</h3><p>Xtream Codes, lien M3U ou portail Stalker. Elle arrive dans l’application dès que l’appareil est activé.</p><Link href="/playlist">Ouvrir Ma playlist</Link></li>
          </ol>
        </div>
      </section>
    </main>
  )
}
