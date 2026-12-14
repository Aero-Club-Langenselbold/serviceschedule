<template>
  <UHeader to="/" mode="slideover" class="print:hidden" :ui="{ root: 'bg-default/95', center: 'lg:hidden xl:flex', toggle: 'lg:inline-flex xl:hidden', content: 'lg:flex xl:hidden', overlay: 'lg:block xl:hidden' }">
    <template #title>
      <!-- club logo, leads home -->
      <ClubLogo class="h-10 w-auto sm:h-12" />
    </template>

    <UNavigationMenu v-if="menu.length" :items="barMenu" orientation="horizontal" content-orientation="vertical" :ui="{ linkLeadingIcon: 'size-4' }" />

    <template #right>
      <UButton v-if="isImpersonating" color="warning" icon="i-lucide-user-round-x" :aria-label="$t('nav.stopImpersonation')" @click="leaveImpersonation">
        <span class="hidden whitespace-nowrap xl:inline">{{ $t('nav.stopImpersonation') }}</span>
      </UButton>

      <UDropdownMenu :items="languages">
        <UButton color="neutral" variant="ghost" :aria-label="$t('nav.language')" :icon="locale === 'en' ? 'circle-flags:us' : 'circle-flags:de'" />
      </UDropdownMenu>

      <HelpButton />
      <NotificationBell v-if="isLoggedIn" />
      <UDropdownMenu v-if="isLoggedIn" :items="account" :content="{ align: 'end' }">
        <UButton color="neutral" variant="ghost" icon="i-lucide-circle-user" :aria-label="$t('nav.account')">
          <span class="hidden max-w-44 truncate 2xl:inline">{{ user?.username }}</span>
        </UButton>
      </UDropdownMenu>
      <UButton v-else-if="route.path !== '/login'" to="/login" icon="i-lucide-log-in" color="neutral" variant="ghost" :label="$t('nav.login')" />
    </template>

    <template #body>
      <UNavigationMenu :items="menu" orientation="vertical" class="-mx-2" />
    </template>

    <template v-if="!menu.length" #toggle>
      <span />
    </template>
  </UHeader>
</template>

<script lang="ts" setup>
import type { OwnClub } from '~/stores/clubs'

const route = useRoute()
const { t, setLocale, locale } = useI18n()
const localeStore = useLocaleStore()
const switchLocalePath = useSwitchLocalePath()
const { setUserLocale } = localeStore
const userStore = useUserStore()
const { logout, hasRole, stopImpersonation, switchClub } = userStore
const { isLoggedIn, isImpersonating, canManageSchedule, canManageMembers, canManageAlarm, canManageMaintenance, canManageOperations, canSeeSettings, canSeeStatistics, canManageWinchTraining, canUseWinch, isSuperAdmin, isPlatformOnly, user, session } = storeToRefs(userStore)
const toast = useToast()

const leaveImpersonation = async () => {
  try {
    await stopImpersonation()
    await navigateTo('/users/list')
  } catch {
    // Without a valid session to return to, the administrator has to log in again.
    toast.add({ title: t('users.stopImpersonationError'), icon: 'i-lucide-bomb', color: 'error' })
    await logout()
    await navigateTo('/login')
  }
}

const menu = computed(() => {
  if (!isLoggedIn.value) {
    return []
  }
  const bugs = { label: t('nav.requests'), icon: 'i-lucide-bug', to: '/request/list', iconOnly: true }
  const platform = { label: t('nav.platform'), icon: 'i-lucide-server-cog', to: '/platform', iconOnly: true }
  // signed in without a club: none of its pages
  if (isPlatformOnly.value) {
    return [{ ...platform, iconOnly: false }, { ...bugs, iconOnly: false }]
  }
  // no entry for the home page: the club logo at the top left leads there
  const items: any[] = []
  const schedules: any[] = []
  if (canManageSchedule.value) {
    schedules.push(
      { label: t('nav.service.list'), icon: 'i-lucide-briefcase', to: '/service/list' },
      { label: t('nav.plan.list'), icon: 'i-lucide-calendar-days', to: '/plan/list' }
    )
  } else if (hasRole('ROLE_USER')) {
    schedules.push({ label: t('nav.plan.list'), icon: 'i-lucide-calendar-days', to: '/plan/list' })
  }
  if (schedules.length) {
    schedules.push({ label: t('nav.plan.mine'), icon: 'i-lucide-calendar-check', to: '/plan/mine' })
  }
  if (schedules.length) {
    items.push({
      label: t('nav.schedules'),
      icon: 'i-lucide-calendar-days',
      defaultOpen: true,
      children: schedules
    })
  }
  // the members of the club (schedule and member administrators); adding and importing are reached through the buttons
  // of the list
  if (canManageMembers.value) {
    items.push({
      label: t('nav.members.menu'),
      icon: 'i-lucide-users',
      defaultOpen: true,
      children: [
        { label: t('nav.members.list'), icon: 'i-lucide-contact', to: '/members/list' },
        // member administrators also grant the roles of the winch training (schedule administrators do not)
        ...(canManageWinchTraining.value ? [{ label: t('nav.members.training'), icon: 'i-lucide-graduation-cap', to: '/winch-training' }] : [])
      ]
    })
  }
  // Every signed in user works on maintenance tasks and defects, writes the logbook and counts the inventory; the templates are for
  // maintenance administrators.
  items.push({
    label: t('nav.maintenance.menu'),
    icon: 'i-lucide-wrench',
    defaultOpen: true,
    children: [
      { label: t('nav.maintenance.overview'), icon: 'i-lucide-plane', to: '/maintenance' },
      { label: t('nav.maintenance.defects'), icon: 'i-lucide-triangle-alert', to: '/maintenance/defects' },
      { label: t('nav.maintenance.logbook'), icon: 'i-lucide-notebook-pen', to: '/maintenance/logbook' },
      { label: t('nav.maintenance.schedule'), icon: 'i-lucide-chart-gantt', to: '/maintenance/schedule' },
      { label: t('nav.maintenance.inventory'), icon: 'i-lucide-package', to: '/maintenance/inventory' },
      ...(canManageMaintenance.value ? [{ label: t('nav.maintenance.templates'), icon: 'i-lucide-copy', to: '/maintenance/templates' }] : [])
    ]
  })
  // Every signed in user fills in the start/end of operations checklists; winch drivers and winch book administrators
  // write the winch book; operations administrators search the archive. The winch book is set up in a tab of the settings.
  items.push({
    label: t('nav.operations.menu'),
    icon: 'i-lucide-clipboard-check',
    defaultOpen: true,
    children: [
      { label: t('nav.operations.checklists'), icon: 'i-lucide-clipboard-list', to: '/operations' },
      ...(canManageOperations.value ? [{ label: t('nav.operations.archive'), icon: 'i-lucide-archive', to: '/operations/archive' }] : []),
      ...(canUseWinch.value ? [{ label: t('nav.operations.winch'), icon: 'i-lucide-truck', to: '/maintenance/winch' }] : []),
      // operations administrators do not necessarily see the members menu, so the training is listed here too
      ...(canManageWinchTraining.value && !canManageMembers.value
        ? [{ label: t('nav.operations.training'), icon: 'i-lucide-graduation-cap', to: '/winch-training' }]
        : [])
    ]
  })
  if (canManageAlarm.value) {
    items.push({
      label: t('nav.alarms.menu'),
      icon: 'i-lucide-bell',
      defaultOpen: true,
      children: [
        { label: t('nav.alarms.list'), icon: 'i-lucide-list', to: '/alarm/list' }
      ]
    })
  }
  // evaluations of the areas the user administers
  if (canSeeStatistics.value) {
    items.push({ label: t('nav.statistics'), icon: 'i-lucide-chart-column', to: '/statistics', iconOnly: true })
  }
  if (hasRole('ROLE_ADMIN')) {
    items.push({ label: t('nav.users'), icon: 'i-lucide-user-cog', to: '/users/list', iconOnly: true })
  }
  items.push(bugs)
  // platform (administrators), service plans (schedule administrators) and winch book (maintenance and operations
  // administrators)
  if (canSeeSettings.value) {
    items.push({ label: t('nav.settings'), icon: 'i-lucide-settings', to: '/settings', iconOnly: true })
  }
  if (isSuperAdmin.value) {
    items.push(platform)
  }
  return items
})

// In the header bar some entries show only their icon; the label stays for screen readers and as hover title.
// The slideover menu on small screens keeps all labels.
const barMenu = computed(() => menu.value.map(({ iconOnly, ...item }) => iconOnly
  ? { ...item, title: item.label, ui: { linkLabel: 'sr-only' } }
  : item))

const clubsStore = useClubsStore()
const { own } = storeToRefs(clubsStore)
// asked anew with every session (sign in, sign out, working as another user)
watch(() => session.value?.token, () => clubsStore.fetchOwn(), { immediate: true })

const changeClub = async (club: OwnClub) => {
  if (!club.open) {
    // the club has its own sign in (Vereinsflieger)
    await logout()
    await navigateTo({ path: '/login', query: { club: club.id } })
    return
  }
  try {
    await switchClub(club.id)
  } catch {
    toast.add({ title: t('nav.clubError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  // a full start, so that no page or store keeps anything of the former club
  reloadNuxtApp({ path: '/', force: true })
}

const { achievementsEnabled } = useAchievements()

// The username opens the personal settings (kiosk PIN); the trophies follow while the feature is switched on.
// Super administrators see their role here, nobody else does.
const account = computed(() => [
  ...(isSuperAdmin.value ? [[{ label: t('platform.role.badge'), type: 'label', icon: 'i-lucide-shield-check', class: 'text-primary' }]] : []),
  [
    { label: user.value?.username, description: t('nav.profile'), icon: 'i-lucide-user-cog', to: '/profile', 'data-profile-link': true },
    ...(achievementsEnabled.value ? [{ label: t('nav.achievements'), icon: 'i-lucide-trophy', to: '/achievements', 'data-achievements-link': true }] : [])
  ],
  // only for members of several clubs
  ...(own.value.length > 1 ? [[
    { label: t('nav.club'), type: 'label' },
    ...own.value.map(club => ({
      label: club.name,
      icon: club.current ? 'i-lucide-check' : 'i-lucide-building-2',
      description: club.current || club.open ? undefined : t('nav.clubSignIn'),
      disabled: club.current,
      'data-own-club': club.id,
      onSelect: () => changeClub(club)
    }))
  ]] : []),
  [{
    label: t('nav.logout'),
    icon: 'i-lucide-log-out',
    onSelect: async () => {
      await logout()
      navigateTo('/login')
    }
  }]
])

const changeLocale = (code: 'de' | 'en') => {
  setUserLocale(code)
  setLocale(code)
  navigateTo(switchLocalePath(code))
}

const languages = computed(() => [[
  { label: 'Deutsch', icon: 'circle-flags:de', onSelect: () => changeLocale('de') },
  { label: 'English', icon: 'circle-flags:us', onSelect: () => changeLocale('en') }
]])
</script>
