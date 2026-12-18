import { appendFileSync, mkdirSync } from 'node:fs'
import { join, relative } from 'node:path'
import { test as base, expect, type Page } from '@playwright/test'
import { MockApi, sessionFor, type Role } from './mock-api'

type Fixtures = {
  api: MockApi
  /** Starts the page with a stored session for the given role. */
  loginAs: (role: Role) => Promise<void>
}

export const test = base.extend<Fixtures>({
  api: [async ({ page }, use, testInfo) => {
    const api = new MockApi()
    await api.install(page)
    const stopRecording = recordRoutes(page, `e2e/${relative(testInfo.config.rootDir, testInfo.file)}`)
    await use(api)
    stopRecording()
  }, { auto: true }],

  loginAs: async ({ page }, use) => {
    await use(async (role) => {
      // Seed only once per tab so a logout survives later navigations.
      await page.addInitScript((session) => {
        if (!sessionStorage.getItem('e2e-seeded')) {
          sessionStorage.setItem('e2e-seeded', '1')
          localStorage.setItem('user', JSON.stringify(session.user))
          localStorage.setItem('session', JSON.stringify(session.session))
        }
      }, sessionFor(role))
    })
  },
})

export { expect }

/**
 * While the complete run of scripts/e2e-select.mjs records (E2E_RECORD_ROUTES), every path a spec's
 * pages reach is noted, so later runs know which specs a changed page affects.
 */
function recordRoutes(page: Page, spec: string) {
  const dir = process.env.E2E_RECORD_ROUTES
  if (!dir) return () => {}
  const paths = new Set<string>()
  const note = (url: string) => {
    if (url.startsWith('http')) paths.add(new URL(url).pathname)
  }
  const watch = (p: Page) => p.on('framenavigated', frame => frame === p.mainFrame() && note(frame.url()))
  watch(page)
  page.context().on('page', watch)
  return () => {
    for (const p of page.context().pages()) note(p.url())
    if (paths.size === 0) return
    mkdirSync(dir, { recursive: true })
    appendFileSync(join(dir, `${process.pid}.jsonl`), [...paths].map(path => JSON.stringify({ spec, path })).join('\n') + '\n')
  }
}

/** Fields keep their accessible name across layouts, whether it comes from a label or a placeholder. */
export const field = (page: Page, name: string) => page.getByRole('textbox', { name, exact: true })

/** A toast's visible title. Toasts also render a hidden copy for screen readers, which must not match. */
export const toast = (page: Page, text: string) => page.locator('[data-slot="title"]', { hasText: text })

export const isMobile = (page: Page) => (page.viewportSize()?.width ?? 1280) < 1280

/** Opens the slide-over navigation on small screens, the desktop header shows it inline. */
export const openNavigation = async (page: Page) => {
  if (isMobile(page)) {
    await page.getByRole('button', { name: 'Menü öffnen' }).click()
  }
}

/** The schedule entries open as a dropdown on desktop and are already expanded in the slide-over navigation. */
export const openSchedules = async (page: Page) => {
  if (!isMobile(page)) {
    await page.getByRole('navigation').getByRole('button', { name: 'Dienstpläne' }).click()
  }
}

/** The members menu ("Mitglieder") works like the schedule entries. */
export const openMembers = async (page: Page) => {
  if (!isMobile(page)) {
    await page.getByRole('navigation').getByRole('button', { name: 'Mitglieder' }).click()
  }
}

export const openAccountMenu = (page: Page) => page.getByRole('button', { name: 'Benutzerkonto' }).click()

/** Waits until a navigation triggered by the client-side router has settled on the given path. */
export const expectPath = (page: Page, path: string) => expect(page).toHaveURL(new RegExp(`${path.replace(/[/\[\]]/g, '\\$&')}$`))

/** The login page with the page to come back to; the home page is none. */
export const expectLogin = (page: Page, from = '/') => expect.poll(() => {
  const url = new URL(page.url())
  return [url.pathname, url.searchParams.get('redirect')]
}).toEqual(['/login', from === '/' ? null : from])
