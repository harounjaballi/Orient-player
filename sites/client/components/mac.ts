/** Met en forme une adresse MAC pendant la saisie : les « : » s'ajoutent tout seuls. */
export const formatMac = (value: string) =>
  value.toUpperCase().replace(/[^0-9A-F]/g, '').slice(0, 12).match(/.{1,2}/g)?.join(':') ?? ''
