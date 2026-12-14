<template>
  <AppPage :title="$t('settings.title')" width="lg">
    <!-- scrolls sideways on phones instead of cutting the labels -->
    <UTabs
      v-model="tab" :items="tabItems" :content="false" variant="link" class="mb-6"
      :ui="{ list: 'overflow-x-auto overflow-y-hidden', trigger: 'shrink-0 grow-0', label: 'whitespace-nowrap overflow-visible' }"
      data-settings-tabs
    />
    <div v-if="tab === 'club'" class="space-y-6">
      <SettingsClub />
      <SettingsVfApiKey />
      <SettingsAdminAccesses />
      <SettingsAdmin />
      <!-- belongs to the members; without service plans there is no tab for it -->
      <SettingsMemberStatuses v-if="!canManageSchedule" />
      <SettingsClubExport />
      <SettingsClubLog />
    </div>
    <div v-else-if="tab === 'schedule'" class="space-y-6">
      <SettingsSchedule />
      <SettingsMemberStatuses />
    </div>
    <SettingsWinch v-else-if="tab === 'winch'" />
  </AppPage>
</template>

<script lang="ts" setup>
/**
 * Settings, one tab per area the user administers (the backend checks the same rights): the club for its
 * administrators, the service plans for schedule administrators and the winch book for maintenance and operations
 * administrators. The tab lives in the URL (?tab=).
 */
type SettingsTab = 'club' | 'schedule' | 'winch'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const { isAdmin, canManageSchedule, canManageWinch } = storeToRefs(useUserStore())

const tabs = computed<SettingsTab[]>(() => [
  ...(isAdmin.value ? ['club' as const] : []),
  ...(canManageSchedule.value ? ['schedule' as const] : []),
  ...(canManageWinch.value ? ['winch' as const] : [])
])

const TAB_ICONS: Record<SettingsTab, string> = {
  club: 'i-lucide-building-2',
  schedule: 'i-lucide-calendar-days',
  winch: 'i-lucide-truck'
}
const tabItems = computed(() => tabs.value.map(value => ({ label: t(`settings.tabs.${value}`), value, icon: TAB_ICONS[value] })))

// "admin" is the former name of the tab of the club
const wanted = (route.query.tab === 'admin' ? 'club' : route.query.tab) as SettingsTab
const tab = ref<SettingsTab | undefined>(tabs.value.includes(wanted) ? wanted : tabs.value[0])

watch(tab, value => router.replace({ query: { ...route.query, tab: value } }))

// the help of the tab shown
useHelpTopic(() => tab.value === 'winch' ? 'operations/winch-settings' : tab.value === 'schedule' ? 'settings/schedule' : 'settings/administration')

definePageMeta({
  help: 'settings/administration',
  middleware: ['authenticated', 'settings']
})
</script>
