// https://nuxt.com/docs/api/configuration/nuxt-config
import { execSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { ACHIEVEMENT_ICONS } from './achievement-icons'
import { APP_SHORT_NAME } from './app-name'

// Stamped when the app is built: the footer shows the year of the build and a build number
// "<ISO date, local time of the build machine>-<hash>" (short git commit, or a hash of the build time outside a git checkout).
const buildTime = new Date()
const buildHash = (() => {
  try {
    return execSync('git rev-parse --short=7 HEAD', { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim()
  } catch {
    return createHash('sha1').update(buildTime.toISOString()).digest('hex').slice(0, 7)
  }
})()

export default defineNuxtConfig({
  compatibilityDate: '2024-11-01',
  devtools: { enabled: true },
  modules: [
    '@nuxt/ui',
    '@nuxtjs/i18n',
    'nuxt-auth-utils',
    '@nuxt/icon',
    '@pinia/nuxt',
    '@nuxt/test-utils/module'
  ],
  // The app is light-only: without color mode there is no .dark class to activate.
  ui: {
    colorMode: false
  },
  // Ship the icons with the client, the static nginx deployment has no icon endpoint.
  icon: {
    clientBundle: {
      // the default leaves out .ts files, the areas of the kiosk name their icons there (composables/useKiosk.ts)
      scan: { globInclude: ['**/*.{vue,ts,tsx,jsx,md}'] },
      // named only in the backend (trophy catalog), the scan cannot find them
      icons: ACHIEVEMENT_ICONS.map(icon => icon.replace('i-fluent-emoji-flat-', 'fluent-emoji-flat:')),
      sizeLimitKb: 1024
    }
  },
  app: {
    head: {
      // until the application runs, then the page and the club come in front (composables/useClubBranding.ts)
      title: APP_SHORT_NAME,
      meta: [
        { name: 'color-scheme', content: 'light only' },
        { name: 'theme-color', content: '#ffffff' }
      ]
    }
  },
  i18n: {
    locales: [
      {
        code: 'en',
        file: 'en-US.ts'
      },
      {
        code: 'de',
        file: 'de-DE.ts'
      }
    ],
    strategy: 'no_prefix',
    defaultLocale: 'de',
    detectBrowserLanguage: {
      useCookie: true,
      alwaysRedirect: true
    }
  },
  css: ['~/assets/css/main.css'],
  ssr: false,
  runtimeConfig: {
      public: {
          API_URL: process.env.API_URL ?? 'http://localhost:8080/api/v1/',
          buildYear: buildTime.getFullYear(),
          buildNumber: `${buildTime.toLocaleDateString('sv-SE')}-${buildHash}`
      }
  },
  experimental: {
    granularCachedData: false,
    purgeCachedData: false,
  }
})
