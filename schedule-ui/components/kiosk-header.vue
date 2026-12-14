<template>
  <header class="sticky top-0 z-50 border-b border-default bg-default/95 backdrop-blur print:hidden" data-kiosk-header>
    <!-- wraps on phones instead of letting the controls overlap -->
    <div class="mx-auto flex max-w-6xl flex-wrap items-center gap-3 px-4 pt-3 sm:px-6" :class="{ 'pb-3': !areaMenu }">
      <NuxtLink :to="homePath" class="shrink-0" :aria-label="$t('kiosk.home')" data-kiosk-home>
        <img :src="logo" :alt="$t('app.logoAlt')" class="h-12 w-auto" data-club-logo>
      </NuxtLink>
      <UBadge color="primary" variant="subtle" size="lg" icon="i-lucide-tablet-smartphone" :label="$t('kiosk.badge')" class="max-sm:hidden" />
      <!-- the operation of this device (cookie): changing it opens its start page -->
      <UDropdownMenu :items="operationItems">
        <UButton
          size="xl" color="neutral" variant="outline" trailing-icon="i-lucide-chevron-down"
          :icon="current?.icon ?? 'i-lucide-list-checks'"
          :label="current ? $t(current.label) : $t('kiosk.operations.choose')"
          :aria-label="$t('kiosk.operations.change')" :title="$t('kiosk.operations.change')"
          data-kiosk-operation-menu
        />
      </UDropdownMenu>

      <div class="ml-auto flex min-w-0 items-center gap-2">
        <span class="hidden min-w-0 truncate text-sm text-muted md:inline" data-kiosk-user>{{ user?.username }}</span>
        <UButton
          v-if="achievementsEnabled" to="/achievements" size="xl" icon="i-lucide-trophy"
          :color="route.path === '/achievements' ? 'primary' : 'neutral'" :variant="route.path === '/achievements' ? 'solid' : 'ghost'"
          :aria-label="$t('nav.achievements')" :title="$t('nav.achievements')" data-kiosk-achievements
        />
        <HelpButton size="xl" />
        <UDropdownMenu :items="languages">
          <UButton color="neutral" variant="ghost" size="xl" :aria-label="$t('nav.language')" :icon="locale === 'en' ? 'circle-flags:us' : 'circle-flags:de'" />
        </UDropdownMenu>
        <!-- only the icon on phones; the label stays for screen readers -->
        <UButton
          color="neutral" variant="outline" size="xl" icon="i-lucide-log-out" :label="$t('kiosk.logout')" :ui="{ label: 'max-sm:sr-only' }"
          data-kiosk-logout @click="signOut"
        />
      </div>
    </div>

    <!-- large touch targets, wrap on narrow tablets so every area stays visible -->
    <nav v-if="areaMenu" class="mx-auto max-w-6xl px-4 py-3 sm:px-6" :aria-label="$t('kiosk.navigation')">
      <ul class="flex flex-wrap gap-2">
        <li v-for="item in destinations" :key="item.to" class="shrink-0">
          <UButton
            :to="item.to"
            size="xl"
            :icon="item.icon"
            :label="$t(item.label)"
            :color="active === item.to ? 'primary' : 'neutral'"
            :variant="active === item.to ? 'solid' : 'soft'"
            :aria-current="active === item.to ? 'page' : undefined"
            class="whitespace-nowrap"
          />
        </li>
      </ul>
    </nav>
  </header>
</template>

<script lang="ts" setup>
import logo from '~/assets/logo.png'

// Header of the kiosk mode (shared tablet): the operation of the device, the areas of it and a prominent sign out.
// No bug list, notifications or personal settings.
const route = useRoute()
const { setLocale, locale, t } = useI18n()
const { setUserLocale } = useLocaleStore()
const userStore = useUserStore()
const { logout } = userStore
const { user, canUseWinch } = storeToRefs(userStore)

// the operations of the modules the club uses
const clubsStore = useClubsStore()
const { modules } = storeToRefs(clubsStore)
onMounted(() => clubsStore.fetchModules())

const operation = useKioskOperation()
const current = computed(() => operation.value ? kioskOperation(operation.value) : null)
const destinations = computed(() => kioskDestinations(operation.value, canUseWinch.value))
// no bar of areas in the winch operation: the logo leads back to its start page (the winch book) instead of the tiles
const areaMenu = computed(() => !current.value || current.value.areaMenu)
const homePath = computed(() => areaMenu.value ? KIOSK_HOME : kioskStartPath(operation.value, canUseWinch.value))

const chooseOperation = async (value: KioskOperation) => {
  operation.value = value
  await navigateTo(kioskStartPath(value, canUseWinch.value))
}

const operationItems = computed(() => [availableKioskOperations(modules.value).map(item => ({
  label: t(item.label),
  icon: item.icon,
  type: 'checkbox' as const,
  checked: operation.value === item.value,
  onSelect: () => chooseOperation(item.value)
}))])

const active = computed(() => activeKioskDestination(route.path))
// the own trophies of the signed in member (while the feature is switched on)
const { achievementsEnabled } = useAchievements()

const signOut = async () => {
  await logout()
  await navigateTo('/login')
}

const changeLocale = (code: 'de' | 'en') => {
  setUserLocale(code)
  setLocale(code)
}

const languages = computed(() => [[
  { label: 'Deutsch', icon: 'circle-flags:de', onSelect: () => changeLocale('de') },
  { label: 'English', icon: 'circle-flags:us', onSelect: () => changeLocale('en') }
]])
</script>
