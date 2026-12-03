import type { Person } from '~/types/maintenance'

export type AchievementCategory = 'GENERAL' | 'SCHEDULE' | 'MAINTENANCE' | 'OPERATIONS'
export type Rarity = 'COMMON' | 'UNCOMMON' | 'RARE' | 'ULTRA_RARE'

/**
 * An achievement of the signed in user; key, icon, name, description and date are null while it is locked. Name and
 * description come in the language of the UI (Accept-Language), English if the backend has no texts in it.
 */
export interface AchievementItem {
  position: number
  key: string | null
  category: AchievementCategory
  unlocked: boolean
  unlockedAt: string | null
  icon: string | null
  name: string | null
  description: string | null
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
  name: string
  description: string
  percent: number
  rarity: Rarity
  unlocked: boolean
  unlockedAt: string | null
  grantedBy: Person | null
}
