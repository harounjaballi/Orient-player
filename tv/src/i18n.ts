import { read, write } from './store.ts'

export type Language = 'fr' | 'en' | 'ar'
export const LANGUAGES: { code: Language; label: string }[] = [{ code: 'fr', label: 'Français' }, { code: 'en', label: 'English' }, { code: 'ar', label: 'العربية' }]

const guess = (): Language => (/^ar/i.test(navigator.language) ? 'ar' : /^en/i.test(navigator.language) ? 'en' : 'fr')
export let language: Language = read<Language>('language', guess())
export function setLanguage(next: Language) { language = next; write('language', next) }

/** Texte français → anglais, arabe. test/essais.test.mjs vérifie qu'aucun texte n'est oublié. */
export const TEXTS: { [french: string]: [string, string] } = {
  'TV en direct': ['Live TV', 'البث المباشر'],
  'Réglages': ['Settings', 'الإعدادات'],
  'Toutes': ['All', 'الكل'],
  'Favoris': ['Favourites', 'المفضلة'],
  'Autres': ['Others', 'أخرى'],
  'Chargement…': ['Loading…', 'جاري التحميل…'],
  'Chargement des chaînes…': ['Loading channels…', 'جاري تحميل القنوات…'],
  'Bienvenue': ['Welcome', 'مرحبا'],
  'Activation nécessaire': ['Activation required', 'التفعيل مطلوب'],
  'Essai gratuit terminé': ['Free trial ended', 'انتهت التجربة المجانية'],
  'Abonnement terminé': ['Subscription ended', 'انتهى الاشتراك'],
  'Appareil bloqué': ['Device blocked', 'الجهاز محظور'],
  'Ajoutez votre playlist': ['Add your playlist', 'أضف قائمة التشغيل'],
  'Pour continuer, envoyez l’adresse MAC à votre revendeur. Après l’activation, choisissez Actualiser.': ['To continue, send the MAC address to your reseller. After activation, choose Refresh.', 'للاستمرار، أرسل عنوان MAC إلى الموزع. بعد التفعيل، اختر تحديث.'],
  'Scannez le code avec votre téléphone, ajoutez la playlist, puis choisissez Actualiser.': ['Scan the code with your phone, add the playlist, then choose Refresh.', 'امسح الرمز بهاتفك، أضف قائمة التشغيل، ثم اختر تحديث.'],
  'Contactez votre revendeur.': ['Contact your reseller.', 'اتصل بالموزع.'],
  'Scannez ce code pour renouveler par WhatsApp :': ['Scan this code to renew by WhatsApp:', 'امسح هذا الرمز للتجديد عبر واتساب:'],
  'Ajoutez votre playlist en scannant ce code ou sur :': ['Add your playlist by scanning this code or on:', 'أضف قائمة التشغيل بمسح هذا الرمز أو عبر:'],
  'Bonjour, je veux renouveler Orient Player. Adresse MAC : %1': ['Hello, I want to renew Orient Player. MAC address: %1', 'مرحبا، أريد تجديد اشتراك Orient Player. عنوان MAC: %1'],
  'Adresse MAC': ['MAC address', 'عنوان MAC'],
  'Code (clé appareil)': ['Code (device key)', 'الرمز (مفتاح الجهاز)'],
  'Statut': ['Status', 'الحالة'],
  'Fin': ['End date', 'تاريخ الانتهاء'],
  'Actif': ['Active', 'مفعل'],
  'En attente': ['Pending', 'قيد الانتظار'],
  'Expiré': ['Expired', 'منتهي'],
  'Bloqué': ['Blocked', 'محظور'],
  'À vie': ['Lifetime', 'مدى الحياة'],
  'Serveur': ['Server', 'الخادم'],
  'Serveur connecté': ['Server connected', 'الخادم متصل'],
  'Pas de connexion Internet, ou serveur injoignable': ['No Internet connection, or server unreachable', 'لا يوجد اتصال بالإنترنت أو الخادم غير متاح'],
  'Actualiser': ['Refresh', 'تحديث'],
  'Quitter': ['Exit', 'خروج'],
  'Réessayer': ['Try again', 'إعادة المحاولة'],
  'Fermer': ['Close', 'إغلاق'],
  'Voulez-vous quitter l’application ?': ['Do you want to exit the app?', 'هل تريد الخروج من التطبيق؟'],
  'Non, rester': ['No, stay', 'لا، البقاء'],
  'Oui, quitter': ['Yes, exit', 'نعم، الخروج'],
  'Aucune chaîne ici': ['No channel here', 'لا توجد قنوات هنا'],
  'Aucune chaîne à ce numéro': ['No channel with this number', 'لا توجد قناة بهذا الرقم'],
  'Flèche droite : ajouter ou retirer des favoris': ['Right arrow: add to or remove from favourites', 'السهم الأيمن: إضافة إلى المفضلة أو الإزالة منها'],
  'En ce moment': ['On now', 'يعرض الآن'],
  'Ensuite': ['Next', 'التالي'],
  'Pas de programme annoncé': ['No programme listed', 'لا يوجد برنامج معلن'],
  'La chaîne revient…': ['The channel is coming back…', 'القناة تعود…'],
  'Cette chaîne ne répond pas. OK pour réessayer.': ['This channel is not responding. Press OK to try again.', 'هذه القناة لا تستجيب. اضغط OK لإعادة المحاولة.'],
  'Playlist': ['Playlist', 'قائمة التشغيل'],
  'Langue': ['Language', 'اللغة'],
  'Appareil': ['Device', 'الجهاز'],
  'Version d’essai': ['Trial version', 'نسخة تجريبية'],
  'Réponse du serveur illisible': ['The server’s answer is unreadable', 'رد الخادم غير مقروء'],
  'Nom d’utilisateur ou mot de passe refusé par le serveur': ['Username or password refused by the server', 'رفض الخادم اسم المستخدم أو كلمة المرور'],
  'L’abonnement de cette playlist n’est plus actif': ['This playlist’s subscription is no longer active', 'اشتراك قائمة التشغيل هذه لم يعد نشطا'],
  'Les playlists Stalker ne sont pas encore lues sur cette télé': ['Stalker playlists are not supported yet on this TV', 'قوائم Stalker غير مدعومة بعد على هذا التلفاز'],
  'Le serveur de la playlist ne répond pas': ['The playlist server is not responding', 'خادم قائمة التشغيل لا يستجيب'],
  'Le serveur de la playlist a refusé la demande': ['The playlist server refused the request', 'رفض خادم قائمة التشغيل الطلب']
}

export function t(french: string, value?: string): string {
  const found = TEXTS[french]
  const text = language === 'fr' || !found ? french : found[language === 'en' ? 0 : 1]
  return value === undefined ? text : text.replace('%1', value)
}
