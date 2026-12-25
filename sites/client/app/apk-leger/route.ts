/** APK sans les bibliothèques 64 bits : deux fois plus petit, pour les anciennes box et télés. */
export function GET() {
  return Response.redirect('https://github.com/harounjaballi/Orient-player/releases/latest/download/OrientPlayer-leger.apk', 302)
}
