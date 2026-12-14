const UMLAUTS: Record<string, string> = { ä: 'ae', ö: 'oe', ü: 'ue', ß: 'ss' }

/** Suggestion for the short address of a club: "Flugverein Köln e.V." → "flugverein-koeln-e-v". */
export const slugOf = (name: string) => name.trim().toLowerCase()
  .replace(/[äöüß]/g, letter => UMLAUTS[letter]!)
  .normalize('NFD').replace(/[̀-ͯ]/g, '')
  .replace(/[^a-z0-9]+/g, '-').slice(0, 50).replace(/^-+|-+$/g, '')

export const isSlug = (slug: string) => /^[a-z0-9]+(-[a-z0-9]+)*$/.test(slug)
