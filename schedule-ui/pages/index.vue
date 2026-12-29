<template>
  <AppPage :title="$t('app.welcome', { club: branding?.name ?? $t('app.name') })" document-title="" :description="`${userData?.firstname ?? ''} ${userData?.lastname ?? ''}`.trim() || undefined" width="md">
    <div class="mb-6 space-y-2">
      <ul class="flex flex-wrap gap-2" :aria-label="$t('app.roles.label')" data-own-roles>
        <li v-for="role in roles" :key="role"><UBadge color="neutral" variant="subtle" size="lg" :label="$t(`app.roles.${role}`)" :data-own-role="role" /></li>
      </ul>
      <p v-if="notLinked" class="text-muted" data-not-linked>{{ $t('app.notLinked') }}</p>
    </div>
    <ul class="grid gap-3 sm:grid-cols-2">
      <li v-for="tile in tiles" :key="tile.to">
        <NuxtLink :to="tile.to" class="flex items-center gap-4 rounded-xl border border-default bg-default p-4 transition-colors hover:border-primary focus-visible:outline-2 focus-visible:outline-primary">
          <span class="flex size-10 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
            <UIcon :name="tile.icon" class="size-5" />
          </span>
          <span class="font-medium text-highlighted">{{ tile.label }}</span>
          <UIcon name="i-lucide-chevron-right" class="ml-auto size-4 shrink-0 text-dimmed" />
        </NuxtLink>
      </li>
    </ul>
  </AppPage>
</template>

<script setup lang="ts">
import type { Participant } from '~/types/participant'

const userStore = useUserStore()
const { user, canManageSchedule, canManageServices, canManageMembers, canManageAlarm, canUseWinch, isSuperAdmin } = storeToRefs(userStore)
const { hasRole } = userStore
const { t } = useI18n()
// only what the club uses
const { uses } = useClubsStore()
const { branding } = storeToRefs(useClubsStore())
const { to: equipmentPage, label: equipmentLabel } = useEquipmentPage()
const userData = ref<Participant | null>({
  id: '',
  firstname: '',
  lastname: '',
  fullname: '',
  email: '',
  dateOfBirth: undefined,
  memberStatus: null,
  availabilityOverride: null,
  registrationKey: '',
  participantServices: []
})

definePageMeta({
    help: 'start/home',
    // without a club there is nothing here
    middleware: ['authenticated', () => useUserStore().isPlatformOnly ? navigateTo('/platform', { replace: true }) : undefined]
})

const tiles = computed(() => [
  // the winch book is written on every flying day, so it comes first (winch drivers and winch book administrators)
  ...(canUseWinch.value ? [{ label: t('nav.operations.winch'), icon: 'i-lucide-truck', to: '/maintenance/winch' }] : []),
  ...(canManageMembers.value ? [
    { label: t('nav.members.list'), icon: 'i-lucide-users', to: '/members/list' }
  ] : []),
  ...(canManageServices.value ? [
    { label: t('nav.service.list'), icon: 'i-lucide-briefcase', to: '/service/list' }
  ] : []),
  ...(uses('SCHEDULE') && (canManageSchedule.value || hasRole('ROLE_USER')) ? [
    { label: t('nav.plan.mine'), icon: 'i-lucide-calendar-check', to: '/plan/mine' },
    { label: t('nav.plan.usermenu'), icon: 'i-lucide-calendar-days', to: '/plan/list' }
  ] : []),
  ...(equipmentPage.value ? [{ label: equipmentLabel.value, icon: 'i-lucide-wrench', to: equipmentPage.value }] : []),
  // the boards of the maintenance lead to defects, logbook and inventory; without them these get tiles of their own
  ...(uses('MAINTENANCE') ? [] : [
    ...(uses('DEFECTS') ? [{ label: t('nav.maintenance.defects'), icon: 'i-lucide-triangle-alert', to: '/maintenance/defects' }] : []),
    ...(uses(...EQUIPMENT_MODULES) ? [{ label: t('nav.logbook'), icon: 'i-lucide-notebook-pen', to: '/maintenance/logbook' }] : []),
    ...(uses('INVENTORY') ? [{ label: t('nav.maintenance.inventory'), icon: 'i-lucide-package', to: '/maintenance/inventory' }] : [])
  ]),
  ...(uses('CHECKLISTS') ? [{ label: t('nav.operations.checklists'), icon: 'i-lucide-clipboard-check', to: '/operations' }] : []),
  ...(uses('FLIGHT_PREPARATION') ? [{ label: t('nav.operations.flightPreparation'), icon: 'i-lucide-map', to: '/flight-preparation' }] : []),
  ...(uses('EVENTS') ? [{ label: t('nav.events'), icon: 'i-lucide-vote', to: '/events' }] : []),
  ...(canManageAlarm.value ? [
    { label: t('nav.alarms.list'), icon: 'i-lucide-bell', to: '/alarm/list' }
  ] : []),
  { label: t('nav.requests'), icon: 'i-lucide-bug', to: '/request/list' },
  ...(hasRole('ROLE_ADMIN') ? [
    { label: t('nav.users'), icon: 'i-lucide-user-cog', to: '/users/list' }
  ] : []),
  ...(isSuperAdmin.value ? [
    { label: t('nav.platform'), icon: 'i-lucide-server-cog', to: '/platform' }
  ] : [])
])

const roles = useOwnRoles()

// members belong to an entry of the member list, administrators need none
const notLinked = ref(false)
if (!hasRole('ROLE_ADMIN')) {
    const { data, error } = await useAPI<Participant>('/participant/fetchByMail/' + user.value?.username, { method: 'GET' })

    userData.value = data.value
    notLinked.value = !!error.value || data.value === null
}
</script>
