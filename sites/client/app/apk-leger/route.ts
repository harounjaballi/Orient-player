/** L'ancienne version légère n'existe plus : son adresse donne l'APK unique. */
export function GET() {
  return Response.redirect('https://github.com/harounjaballi/Orient-player/releases/latest/download/OrientPlayer.apk', 302)
}
