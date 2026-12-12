<template>
  <AppPage :title="$t('settings.title')" width="lg">
    <!-- scrolls sideways on phones instead of cutting the labels -->
    <UTabs
      v-model="tab" :items="tabItems" :content="false" variant="link" class="mb-6"
      :ui="{ list: 'overflow-x-auto overflow-y-hidden', trigger: 'shrink-0 grow-0', label: 'whitespace-nowrap overflow-visible' }"
      data-settings-tabs
    />
    <div v-if="tab === 'admin'" class="space-y-6">
      <SettingsAdmin />
      <SettingsVfApiKey />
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
 * Settings, one tab per area the user administers (the backend checks the same rights): the platform settings for
 * administrators, the service plans for schedule administrators and the winch book for maintenance and operations
 * administrators. The tab lives in the URL (?tab=).
 */
type SettingsTab = 'admin' | 'schedule' | 'winch'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const { isAdmin, canManageSchedule, canManageWinch } = storeToRefs(useUserStore())

const tabs = computed<SettingsTab[]>(() => [
  ...(isAdmin.value ? ['admin' as const] : []),
  ...(canManageSchedule.value ? ['schedule' as const] : []),
  ...(canManageWinch.value ? ['winch' as const] : [])
])

const TAB_ICONS: Record<SettingsTab, string> = {
  admin: 'i-lucide-shield',
  schedule: 'i-lucide-calendar-days',
  winch: 'i-lucide-truck'
}
const tabItems = computed(() => tabs.value.map(value => ({ label: t(`settings.tabs.${value}`), value, icon: TAB_ICONS[value] })))

const tab = ref<SettingsTab | undefined>(tabs.value.includes(route.query.tab as SettingsTab) ? route.query.tab as SettingsTab : tabs.value[0])

watch(tab, value => router.replace({ query: { ...route.query, tab: value } }))

// the help of the tab shown
useHelpTopic(() => tab.value === 'winch' ? 'operations/winch-settings' : tab.value === 'schedule' ? 'settings/schedule' : 'settings/administration')

definePageMeta({
  help: 'settings/administration',
  middleware: ['authenticated', 'settings']
})
</script>
