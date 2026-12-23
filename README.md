# Orient Player

- `app/` : application Android (TV, box, téléphone)
- `supabase/schema.sql` : base de données sécurisée
- `sites/client/` : site où le client gère ses playlists avec sa MAC et sa clé appareil
- `sites/admin/` : dashboard d'activation des appareils

## Mise en service

### 1. Supabase
1. Créez un projet réservé à Orient Player.
2. Ouvrez **SQL Editor**, collez `supabase/schema.sql` et exécutez-le.
3. Dans **Authentication > Users > Add user**, créez votre compte administrateur.
4. Donnez-lui les droits, dans **SQL Editor** :
   ```sql
   insert into public.op_admins select id from auth.users where email = 'vous@exemple.com';
   ```
5. Dans **Authentication > Sign In / Providers**, désactivez les inscriptions publiques.
6. Notez l'URL du projet et la clé publique (anon). N'utilisez jamais la clé `service_role` dans l'app ou les sites.

### 2. Sites (Vercel)
Créez deux projets Vercel à partir de ce dépôt, avec **Root Directory** = `sites/client` puis `sites/admin`.
Dans chacun, ajoutez les variables `NEXT_PUBLIC_SUPABASE_URL` et `NEXT_PUBLIC_SUPABASE_ANON_KEY`.

### 3. APK
Dans GitHub, **Settings > Secrets and variables > Actions**, ajoutez `SUPABASE_URL`, `SUPABASE_ANON_KEY` et
`CLIENT_SITE_URL` (adresse https du site client). Lancez ensuite **Actions > Compiler l'APK > Run workflow** :
l'APK est dans la section **Artifacts** de l'exécution.

Sans ces secrets, l'APK fonctionne en mode local : aucun abonnement n'est contrôlé.

### Mises à jour de l'APK
Le secret `ANDROID_KEYSTORE` contient la clé de signature en base64. Tant qu'il ne change pas, chaque nouvel APK
s'installe par-dessus l'ancien, sans perdre les playlists. Conservez une copie de cette clé hors de GitHub et ne la
publiez jamais : sans elle, les appareils devront désinstaller l'app avant toute mise à jour.
