<template>
  <footer class="border-t border-default bg-default px-4 py-5 text-center text-xs text-muted print:hidden">
    <nav class="mb-2 flex flex-wrap justify-center gap-x-2" :aria-label="$t('footer.legal')" data-legal-links>
      <a
        v-for="link in LEGAL_LINKS" :key="link.key" :href="link.url" :target="isKiosk ? undefined : '_blank'" rel="noopener noreferrer"
        class="inline-flex min-h-11 items-center px-2 underline-offset-2 hover:text-primary hover:underline lg:min-h-8" @click="opened(link.key)"
      >{{ $t(`footer.${link.key}`) }}</a>
    </nav>
    <p>&copy; {{ build.buildYear }} {{ branding?.name ?? $t('app.name') }}</p>
    <p class="mt-1 font-mono text-[0.7rem] text-dimmed" data-testid="build-number">{{ $t('footer.build', { number: build.buildNumber }) }}</p>
  </footer>
</template>

<script setup lang="ts">
import { LEGAL_LINKS } from '~/legal-links'

// buildYear/buildNumber are set in nuxt.config.ts when the app is built
const build = useRuntimeConfig().public
const { branding } = storeToRefs(useClubsStore())
// a kiosk tablet keeps a single tab, a second one would stay signed in
const { isKiosk } = storeToRefs(useUserStore())

// the privacy policy earns a trophy; keepalive: in kiosk sessions the click leaves the application
const { achievementsEnabled } = useAchievements()
const achievementCheck = useAchievementCheck()
const opened = async (key: typeof LEGAL_LINKS[number]['key']) => {
  if (key !== 'privacy' || !achievementsEnabled.value) {
    return
  }
  const { error } = await useAPI('/achievements/privacy-policy', { method: 'POST', keepalive: true })
  if (!error.value) {
    achievementCheck.value++
  }
}
</script>
