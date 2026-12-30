/** Ce qui change d'une marque à l'autre : identifiant de la télé, touches à demander, fermeture, écran de veille. */
declare const webapis: any
declare const tizen: any

export type PlatformName = 'tizen' | 'webos' | 'vidaa' | 'web'
const w = window as any

export const platform: PlatformName =
  typeof tizen !== 'undefined' ? 'tizen'
    : w.webOSSystem || w.PalmSystem ? 'webos'
      : typeof w.Hisense_GetDeviceID === 'function' || /vidaa|hisense/i.test(navigator.userAgent) ? 'vidaa'
        : 'web'

export const platformLabel = { tizen: 'Samsung TV', webos: 'LG TV', vidaa: 'Hisense VIDAA', web: 'Navigateur' }[platform]

const quietly = <T>(action: () => T): T | null => { try { return action() } catch { return null } }

/** Identifiant propre à la télé, qui survit à une réinstallation. Null quand la télé ne le donne pas. */
export function hardwareId(): Promise<string | null> {
  if (platform === 'tizen') return Promise.resolve(quietly(() => webapis.productinfo.getDuid()) || null)
  if (platform === 'vidaa') return Promise.resolve(quietly(() => w.Hisense_GetDeviceID()) || null)
  if (platform !== 'webos') return Promise.resolve(null)
  return new Promise((resolve) => {
    const timer = setTimeout(() => resolve(null), 3000)
    quietly(() => {
      const bridge = new w.PalmServiceBridge()
      bridge.onservicecallback = (text: string) => {
        clearTimeout(timer)
        resolve(quietly(() => JSON.parse(text).idList[0].idValue) || null)
      }
      bridge.call('luna://com.webos.service.sm/deviceid/getIDs', '{"idType":["LGUDID"]}')
    })
  })
}

export function modelName(): string {
  const model = platform === 'tizen' ? quietly(() => webapis.productinfo.getRealModel() as string)
    : platform === 'webos' ? quietly(() => JSON.parse((w.webOSSystem || w.PalmSystem).deviceInfo).modelName as string)
      : platform === 'vidaa' ? quietly(() => String(w.Hisense_GetModelName())) : null
  return model ? `${platformLabel} ${model}` : platformLabel
}

/** Samsung n'envoie que les flèches, OK et Retour ; les autres touches se demandent. */
export function askForKeys() {
  if (platform !== 'tizen') return
  const keys = ['ChannelUp', 'ChannelDown', 'MediaPlay', 'MediaPause', 'MediaPlayPause', 'MediaStop', 'MediaFastForward', 'MediaRewind']
  for (let digit = 0; digit <= 9; digit++) keys.push(String(digit))
  for (const key of keys) quietly(() => tizen.tvinputdevice.registerKey(key))
}

export function keepScreenOn(on: boolean) {
  if (platform === 'tizen') quietly(() => webapis.appcommon.setScreenSaver(on ? webapis.appcommon.AppCommonScreenSaverState.SCREEN_SAVER_OFF : webapis.appcommon.AppCommonScreenSaverState.SCREEN_SAVER_ON))
}

/** Volume de la télé : seules les télés Samsung laissent une application le changer. */
export const volume = {
  read(): { fixed: boolean; level: number; max: number } {
    try { return { fixed: false, level: tizen.tvaudiocontrol.isMute() ? 0 : tizen.tvaudiocontrol.getVolume(), max: 100 } } catch { return { fixed: true, level: 0, max: 100 } }
  },
  change(action: string): boolean {
    try {
      const audio = tizen.tvaudiocontrol
      if (action === 'mute') audio.setMute(!audio.isMute()); else if (action === 'volume_up') audio.setVolumeUp(); else audio.setVolumeDown()
      return true
    } catch { return false }
  }
}

export function exitApp() {
  if (platform === 'tizen') quietly(() => tizen.application.getCurrentApplication().exit())
  else window.close()
}
