# Orient Player

- `app/` : application Android (TV, box, téléphone)
- `supabase/schema.sql` : base de données sécurisée
- `supabase/revendeurs.sql` : comptes, revendeurs et points (à exécuter après `schema.sql`)
- `supabase/nettoyage.sql` : suppression automatique des essais abandonnés (à exécuter après `revendeurs.sql`)
- `supabase/functions/comptes` : création des comptes de connexion (Edge Function, `verify_jwt` activé)
- `sites/client/` : site public (accueil et démonstration, Playlist, Téléchargement, Contact) ; le client y gère ses playlists avec sa MAC et sa clé appareil
- `sites/admin/` : panneau du super admin, des revendeurs et des utilisateurs

## En ligne

| Élément | Adresse |
|---|---|
| Site client | https://orient-player-client.vercel.app |
| Dashboard admin | https://orient-player-admin.vercel.app |
| Base de données | projet Supabase `orient-player` |

Chaque fusion dans `main` met à jour les deux sites. L'adresse du serveur et la clé publique de l'app sont dans
`.github/workflows/build-apk.yml`. N'utilisez jamais la clé `service_role` dans l'app ou les sites.

### Ajouter un administrateur
1. Supabase > **Authentication > Users > Add user** : e-mail et mot de passe.
2. Supabase > **SQL Editor** :
   ```sql
   insert into public.op_admins select id from auth.users where email = 'vous@exemple.com';
   ```

### Mises à jour de l'APK
Le secret `ANDROID_KEYSTORE` contient la clé de signature en base64. Tant qu'il ne change pas, chaque nouvel APK
s'installe par-dessus l'ancien, sans perdre les playlists. Conservez une copie de cette clé hors de GitHub et ne la
publiez jamais : sans elle, les appareils devront désinstaller l'app avant toute mise à jour.

## Version téléchargeable

À chaque fusion dans `main`, GitHub Actions publie `OrientPlayer.apk` dans les Releases. Le menu Téléchargement du site et l'adresse courte `/apk` pointent toujours vers la dernière version. Le secret `ANDROID_KEYSTORE` doit rester en place : sans lui, rien n'est publié.
