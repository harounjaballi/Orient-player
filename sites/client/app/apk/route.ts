/** Adresse courte, facile à taper sur une télé : renvoie toujours vers le dernier APK publié par GitHub Actions. */
export function GET() {
  return Response.redirect('https://github.com/harounjaballi/Orient-player/releases/latest/download/OrientPlayer.apk', 302)
}
