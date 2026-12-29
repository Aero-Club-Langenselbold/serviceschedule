<template>
  <AppPage :title="$t('settings.title')" width="lg">
    <!-- scrolls sideways on phones instead of cutting the labels -->
    <UTabs
      v-model="tab" :items="tabItems" :content="false" variant="link" class="mb-6"
      :ui="{ list: 'overflow-x-auto overflow-y-hidden', trigger: 'shrink-0 grow-0', label: 'whitespace-nowrap overflow-visible' }"
      data-settings-tabs
    />
    <div class="flex flex-col gap-6 lg:flex-row lg:items-start lg:gap-8">
      <nav class="flex flex-wrap gap-1 lg:sticky lg:top-4 lg:w-56 lg:shrink-0 lg:flex-col" :aria-label="$t('settings.sectionsLabel')" data-settings-sections>
        <UButton
          v-for="item in sections" :key="item" :label="$t(`settings.sections.${item}`)" :icon="SECTION_ICONS[item]" color="neutral"
          class="lg:justify-start" :variant="item === section ? 'soft' : 'ghost'" :aria-current="item === section ? 'true' : undefined" :data-settings-section="item"
          @click="openSection(item)"
        />
      </nav>
      <!-- only hidden, so what was typed into another section stays -->
      <div class="w-full min-w-0 max-w-3xl">
        <template v-if="tab === 'club'">
          <SettingsClub v-show="section === 'general'" />
          <SettingsVfApiKey v-show="section === 'signIn'" />
          <SettingsWhatsapp v-show="section === 'whatsapp'" />
          <SettingsAdminAccesses v-show="section === 'admins'" />
          <SettingsAdmin v-if="sections.includes('alarm')" v-show="section === 'alarm'" />
          <!-- belongs to the members; without service plans there is no tab for it -->
          <SettingsMemberStatuses v-if="sections.includes('statuses')" v-show="section === 'statuses'" />
          <SettingsClubExport v-show="section === 'export'" />
          <SettingsClubLog v-show="section === 'log'" />
        </template>
        <template v-else-if="tab === 'schedule'">
          <SettingsSchedule v-show="section === 'plans'" />
          <SettingsMemberStatuses v-show="section === 'statuses'" />
        </template>
        <template v-else-if="tab === 'events'">
          <SettingsEvents v-show="section !== 'eventTypes'" :section="section" />
          <SettingsEventTypes v-show="section === 'eventTypes'" />
        </template>
        <SettingsFlightPreparation v-else-if="tab === 'flightPreparation'" :section="section as FlightPreparationSettingsSection" />
        <SettingsWinch v-else-if="tab === 'winch'" :section="section" />
        <SettingsOperations v-else-if="tab === 'operations'" :section="section as OperationsSettingsSection" />
      </div>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { EventSettingsSection } from '~/types/event'
import type { FlightPreparationSettingsSection } from '~/types/flight-preparation'
import type { OperationsSettingsSection } from '~/types/flight-operations'
import type { WinchSettingsSection } from '~/types/winch'

/**
 * Settings, one tab per area the user administers (the backend checks the same rights): the club for its
 * administrators, the service plans for schedule administrators, the winch book for maintenance and operations
 * administrators, the events for event administrators, the interfaces of the flight preparation for its administrators. Every tab is divided into sections, one is shown at a time. Both live in the URL (?tab=&section=, the
 * first section without).
 */
type SettingsTab = 'club' | 'schedule' | 'winch' | 'operations' | 'events' | 'flightPreparation'
type SettingsSection = 'general' | 'signIn' | 'whatsapp' | 'admins' | 'alarm' | 'statuses' | 'export' | 'log' | 'plans' | WinchSettingsSection | OperationsSettingsSection | EventSettingsSection | FlightPreparationSettingsSection

const { t } = useI18n()
const { uses } = useClubsStore()
const route = useRoute()
const router = useRouter()
const { isAdmin, canManageSchedule, canManageWinch, canManageOperations, canManageEvents, canManageFlightPreparation } = storeToRefs(useUserStore())

const tabs = computed<SettingsTab[]>(() => [
  ...(isAdmin.value ? ['club' as const] : []),
  ...(canManageSchedule.value ? ['schedule' as const] : []),
  ...(canManageWinch.value ? ['winch' as const] : []),
  ...(canManageOperations.value ? ['operations' as const] : []),
  ...(canManageEvents.value ? ['events' as const] : []),
  ...(canManageFlightPreparation.value ? ['flightPreparation' as const] : [])
])

const TAB_ICONS: Record<SettingsTab, string> = {
  club: 'i-lucide-building-2',
  schedule: 'i-lucide-calendar-days',
  winch: 'i-lucide-truck',
  operations: 'i-lucide-plane-takeoff',
  events: 'i-lucide-vote',
  flightPreparation: 'i-lucide-map'
}
const tabItems = computed(() => tabs.value.map(value => ({ label: t(`settings.tabs.${value}`), value, icon: TAB_ICONS[value] })))

// "admin" is the former name of the tab of the club
const wanted = (route.query.tab === 'admin' ? 'club' : route.query.tab) as SettingsTab
const tab = ref<SettingsTab | undefined>(tabs.value.includes(wanted) ? wanted : tabs.value[0])

const SECTION_ICONS: Record<SettingsSection, string> = {
  general: 'i-lucide-building-2',
  signIn: 'i-lucide-log-in',
  whatsapp: 'i-lucide-message-circle',
  admins: 'i-lucide-key-round',
  alarm: 'i-lucide-siren',
  statuses: 'i-lucide-users',
  export: 'i-lucide-download',
  log: 'i-lucide-history',
  plans: 'i-lucide-calendar-days',
  links: 'i-lucide-link',
  ropes: 'i-lucide-cable',
  incidentTypes: 'i-lucide-triangle-alert',
  texts: 'i-lucide-notebook-pen',
  roles: 'i-lucide-id-card',
  directions: 'i-lucide-compass',
  contacts: 'i-lucide-phone',
  documents: 'i-lucide-file-text',
  ropePositions: 'i-lucide-cable',
  voting: 'i-lucide-vote',
  eventTypes: 'i-lucide-tent',
  eventData: 'i-lucide-shield',
  aviationData: 'i-lucide-tower-control',
  aircraft: 'i-lucide-plane',
  weather: 'i-lucide-cloud-sun',
  maps: 'i-lucide-map'
}
const sections = computed<SettingsSection[]>(() => {
  switch (tab.value) {
    case 'club':
      return ['general', 'signIn', 'whatsapp', 'admins', ...(uses('ALARM') ? ['alarm' as const] : []), ...(canManageSchedule.value ? [] : ['statuses' as const]), 'export', 'log']
    case 'schedule':
      return ['plans', 'statuses']
    case 'winch':
      return ['links', 'ropes', 'incidentTypes', 'texts']
    case 'operations':
      return ['roles', 'directions', 'contacts', 'documents', 'ropePositions']
    case 'events':
      return ['voting', 'eventTypes', 'eventData']
    case 'flightPreparation':
      return ['aviationData', 'aircraft', 'weather', 'maps']
    default:
      return []
  }
})
const chosen = ref(route.query.section as SettingsSection | undefined)
const section = computed(() => chosen.value && sections.value.includes(chosen.value) ? chosen.value : sections.value[0])

const openSection = (value: SettingsSection) => {
  chosen.value = value
  router.replace({ query: { ...route.query, tab: tab.value, section: value } })
}

watch(tab, (value) => {
  chosen.value = undefined
  router.replace({ query: { ...route.query, tab: value, section: undefined } })
})

// the help of the tab shown
useHelpTopic(() => tab.value === 'winch' ? 'operations/winch-settings' : tab.value === 'operations' ? 'operations/operations-settings' : tab.value === 'events' ? 'events/settings' : tab.value === 'flightPreparation' ? 'operations/flight-preparation-settings' : tab.value === 'schedule' ? 'settings/schedule' : 'settings/administration')

definePageMeta({
  help: 'settings/administration',
  middleware: ['authenticated', 'settings']
})
</script>
