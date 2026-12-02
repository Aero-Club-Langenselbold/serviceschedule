import type { Person } from '~/types/maintenance'

export type AchievementCategory = 'GENERAL' | 'SCHEDULE' | 'MAINTENANCE' | 'OPERATIONS'
export type Rarity = 'COMMON' | 'UNCOMMON' | 'RARE' | 'ULTRA_RARE'

/** Names and descriptions come from the backend in both languages (locked ones are never sent). */
export interface LocalizedText {
  de: string
  en: string
}

/** An achievement of the signed in user; key, icon, name, description and date are null while it is locked. */
export interface AchievementItem {
  position: number
  key: string | null
  category: AchievementCategory
  unlocked: boolean
  unlockedAt: string | null
  icon: string | null
  name: LocalizedText | null
  description: LocalizedText | null
  percent: number
  rarity: Rarity
  points: number
}

export interface AchievementOverview {
  userCount: number
  total: number
  unlocked: number
  points: number
  items: AchievementItem[]
}

export interface LeaderboardRow {
  rank: number
  points: number
  achievements: number
  me: boolean
}

export interface Leaderboard {
  userCount: number
  ownRank: number | null
  rows: LeaderboardRow[]
}

/** An achievement of a user as administrators see it (users page). */
export interface AdminAchievement {
  key: string
  category: AchievementCategory
  icon: string
  name: LocalizedText
  description: LocalizedText
  percent: number
  rarity: Rarity
  unlocked: boolean
  unlockedAt: string | null
  grantedBy: Person | null
}
