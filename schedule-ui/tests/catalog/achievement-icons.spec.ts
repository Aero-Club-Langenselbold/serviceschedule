import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import icons from '@iconify-json/fluent-emoji-flat/icons.json'
import { ACHIEVEMENT_ICONS } from '~/achievement-icons'

// The catalog lives in the backend; its icons must be shipped with the client bundle (no icon endpoint in production).
const catalog = readFileSync(resolve(__dirname, '../../../schedule-api/src/main/java/de/ct/manager/schedule/achievement/Achievements.java'), 'utf8')
const backendIcons = [...catalog.matchAll(/AchievementCategory\.[A-Z]+, "([a-z0-9-]+)"/g)].map(match => `i-fluent-emoji-flat-${match[1]}`)

describe('trophy icons', () => {
  it('finds the icons of the backend catalog', () => {
    expect(backendIcons).toHaveLength(21)
  })

  it('ships every icon of the backend catalog with the client', () => {
    expect([...ACHIEVEMENT_ICONS].sort()).toEqual([...new Set(backendIcons)].sort())
  })

  it('only names icons that exist in Fluent Emoji Flat', () => {
    const names = new Set([...Object.keys(icons.icons), ...Object.keys((icons as any).aliases ?? {})])
    ACHIEVEMENT_ICONS.forEach(icon => expect(names.has(icon.replace('i-fluent-emoji-flat-', '')), icon).toBe(true))
  })
})
