<template>
  <AppPage :title="$t('platform.title')" :description="$t('platform.description')" width="lg">
    <UTabs
      v-model="tab" :items="tabItems" :content="false" variant="link" class="mb-6"
      :ui="{ list: 'overflow-x-auto overflow-y-hidden', trigger: 'shrink-0 grow-0', label: 'whitespace-nowrap overflow-visible' }"
      data-platform-tabs
    />
    <PlatformClubs v-if="tab === 'clubs'" />
    <PlatformSuperAdmins v-else-if="tab === 'admins'" />
    <PlatformLog v-else />
  </AppPage>
</template>

<script lang="ts" setup>
/** The platform, for super administrators: the clubs, the super administrators and the log. No data of the clubs. */
type PlatformTab = 'clubs' | 'admins' | 'log'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()

const TAB_ICONS: Record<PlatformTab, string> = {
  clubs: 'i-lucide-building-2',
  admins: 'i-lucide-shield-check',
  log: 'i-lucide-scroll-text'
}
const tabs = Object.keys(TAB_ICONS) as PlatformTab[]
const tabItems = computed(() => tabs.map(value => ({ label: t(`platform.tabs.${value}`), value, icon: TAB_ICONS[value] })))

const wanted = route.query.tab as PlatformTab
const tab = ref<PlatformTab>(tabs.includes(wanted) ? wanted : 'clubs')

watch(tab, value => router.replace({ query: { ...route.query, tab: value } }))

definePageMeta({
  help: 'settings/super-admin',
  middleware: ['authenticated', 'super-admin']
})
</script>
