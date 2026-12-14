import { describe, expect, it } from 'vitest'
import { APP_NAME, APP_SHORT_NAME } from '~/app-name'

const sources = import.meta.glob<string>(
  ['../../{components,composables,help,i18n,layouts,pages,plugins,stores}/**/*.{vue,ts,md}', '../../{app.vue,nuxt.config.ts,app.config.ts}'],
  { query: '?raw', import: 'default', eager: true }
)

describe('name of the application', () => {
  it('is written in one place only and the former ones are gone', () => {
    expect(Object.keys(sources).length).toBeGreaterThan(150)
    for (const [path, source] of Object.entries(sources)) {
      expect(source, path).not.toMatch(/mitgliederbereich|member area|service ?schedule\b(?!s)|Langenselbold/i)
      expect(source.includes(APP_NAME) || source.includes(APP_SHORT_NAME), path).toBe(false)
    }
  })
})
