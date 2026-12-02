import type { AchievementCategory, LocalizedText, Rarity } from '~/types/achievement'

/** Feature flag of the trophies; while it is off nothing about them is shown (the backend answers 404). */
export const ACHIEVEMENTS_FEATURE = 'achievementsFeature'

/** Order of the groups on the trophy page. */
export const ACHIEVEMENT_CATEGORIES: AchievementCategory[] = ['GENERAL', 'SCHEDULE', 'MAINTENANCE', 'OPERATIONS']

/** From common to ultra rare; the colors are Nuxt UI semantic colors. */
export const RARITIES: Rarity[] = ['COMMON', 'UNCOMMON', 'RARE', 'ULTRA_RARE']

const RARITY_COLORS = {
  COMMON: 'neutral',
  UNCOMMON: 'success',
  RARE: 'info',
  ULTRA_RARE: 'warning'
} as const satisfies Record<Rarity, string>

// the round badge of a trophy, per rarity
const RARITY_MEDALS: Record<Rarity, string> = {
  COMMON: 'bg-elevated text-muted ring-default',
  UNCOMMON: 'bg-success/10 text-success ring-success/30',
  RARE: 'bg-info/10 text-info ring-info/30',
  ULTRA_RARE: 'bg-warning/15 text-warning ring-warning/40'
}

// a thin stripe in the rarity color (toast)
const RARITY_STRIPES: Record<Rarity, string> = {
  COMMON: 'bg-accented',
  UNCOMMON: 'bg-success',
  RARE: 'bg-info',
  ULTRA_RARE: 'bg-warning'
}

export function useAchievements() {
  const { t, locale } = useI18n()
  const featureStore = useFeatureStore()
  const { isLoggedIn } = storeToRefs(useUserStore())

  /** Trophies are shown to signed in users while the feature is switched on. */
  const achievementsEnabled = computed(() => isLoggedIn.value && featureStore.isActive(ACHIEVEMENTS_FEATURE))

  const text = (value: LocalizedText | null | undefined) => value ? (locale.value === 'en' ? value.en : value.de) : ''
  const rarityColor = (rarity: Rarity) => RARITY_COLORS[rarity]
  const rarityMedal = (rarity: Rarity) => RARITY_MEDALS[rarity]
  const rarityStripe = (rarity: Rarity) => RARITY_STRIPES[rarity]
  const rarityLabel = (rarity: Rarity) => t(`achievements.rarity.${rarity}`)
  const formatPercent = (percent: number) => new Intl.NumberFormat(locale.value === 'en' ? 'en-US' : 'de-DE', { maximumFractionDigits: 1 }).format(percent)
  const formatDate = (value: string | null) => value
    ? new Intl.DateTimeFormat(locale.value === 'en' ? 'en-US' : 'de-DE', { dateStyle: 'medium' }).format(new Date(value))
    : ''

  return { achievementsEnabled, text, rarityColor, rarityMedal, rarityStripe, rarityLabel, formatPercent, formatDate }
}

/**
 * Counts the successful write requests (see plugins/api.ts): the toaster looks for new trophies right after an action
 * that may have earned one, instead of waiting for its next round.
 */
export const useAchievementCheck = () => useState<number>('achievementCheck', () => 0)

/**
 * A short fanfare for a new trophy, synthesised with the Web Audio API (no audio file to ship). Rarer trophies get a
 * longer one. Browsers only play sound after the user interacted with the page, so the audio context is created (or
 * resumed) on the first pointer or key press; until then, and without Web Audio, the toast stays silent.
 */
type Note = { frequency: number, start: number, duration: number }

// C major arpeggio, the rarer the higher it climbs and the longer the final chord rings
const FANFARES: Record<Rarity, Note[]> = {
  COMMON: [
    { frequency: 523.25, start: 0, duration: 0.12 },
    { frequency: 783.99, start: 0.1, duration: 0.3 }
  ],
  UNCOMMON: [
    { frequency: 523.25, start: 0, duration: 0.12 },
    { frequency: 659.25, start: 0.1, duration: 0.12 },
    { frequency: 783.99, start: 0.2, duration: 0.4 }
  ],
  RARE: [
    { frequency: 523.25, start: 0, duration: 0.12 },
    { frequency: 659.25, start: 0.1, duration: 0.12 },
    { frequency: 783.99, start: 0.2, duration: 0.12 },
    { frequency: 1046.5, start: 0.3, duration: 0.55 }
  ],
  ULTRA_RARE: [
    { frequency: 523.25, start: 0, duration: 0.1 },
    { frequency: 659.25, start: 0.09, duration: 0.1 },
    { frequency: 783.99, start: 0.18, duration: 0.1 },
    { frequency: 1046.5, start: 0.27, duration: 0.14 },
    { frequency: 783.99, start: 0.42, duration: 0.1 },
    { frequency: 1046.5, start: 0.52, duration: 0.8 },
    { frequency: 1318.51, start: 0.52, duration: 0.8 },
    { frequency: 1567.98, start: 0.52, duration: 0.8 }
  ]
}

let audioContext: AudioContext | null = null
let unlockListening = false

function createContext(): AudioContext | null {
  if (audioContext) {
    return audioContext
  }
  const Context = import.meta.client ? (window.AudioContext ?? (window as any).webkitAudioContext) : undefined
  if (!Context) {
    return null
  }
  try {
    audioContext = new Context()
  } catch {
    audioContext = null
  }
  return audioContext
}

/** Prepares the audio context with the first interaction, so a later toast may play. */
export function unlockAchievementSound() {
  if (!import.meta.client || unlockListening) {
    return
  }
  unlockListening = true
  const unlock = () => {
    const context = createContext()
    context?.resume?.().catch(() => {})
    window.removeEventListener('pointerdown', unlock)
    window.removeEventListener('keydown', unlock)
  }
  window.addEventListener('pointerdown', unlock)
  window.addEventListener('keydown', unlock)
}

/** Plays the fanfare of the rarity; returns whether it was started (false without Web Audio or while blocked). */
export function playAchievementSound(rarity: Rarity): boolean {
  const context = createContext()
  if (!context) {
    return false
  }
  try {
    if (context.state === 'suspended') {
      context.resume().catch(() => {})
    }
    const now = context.currentTime + 0.02
    const master = context.createGain()
    master.gain.value = 0.18
    master.connect(context.destination)
    for (const note of FANFARES[rarity] ?? FANFARES.COMMON) {
      const oscillator = context.createOscillator()
      const gain = context.createGain()
      oscillator.type = 'triangle'
      oscillator.frequency.value = note.frequency
      // short attack, exponential fade: a bell-like chime instead of a click
      gain.gain.setValueAtTime(0.0001, now + note.start)
      gain.gain.exponentialRampToValueAtTime(1, now + note.start + 0.015)
      gain.gain.exponentialRampToValueAtTime(0.0001, now + note.start + note.duration)
      oscillator.connect(gain)
      gain.connect(master)
      oscillator.start(now + note.start)
      oscillator.stop(now + note.start + note.duration + 0.05)
    }
    return true
  } catch {
    return false
  }
}

/** For tests: forget the audio context. */
export function resetAchievementSound() {
  audioContext = null
  unlockListening = false
}
