<template>
  <div>
    <Messages :error-message="errorMessage" :success-message="null" class="mb-4" />
    <DataTable :data="log?.content" :columns="columns" />
    <div v-if="(log?.totalElements ?? 0) > PAGE_SIZE" class="mt-4 flex justify-center">
      <UPagination v-model:page="page" :sibling-count="1" :items-per-page="PAGE_SIZE" :total="log?.totalElements" @update:page="load" />
    </div>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { Page } from '~/types/page'
import type { PlatformLogEntry } from '~/types/platform'

/** What super administrators did, latest first: on the platform (with the club) or with and in one club. */
const props = defineProps<{ url: string, club?: boolean }>()

const PAGE_SIZE = 20

const { t, locale } = useI18n()
const page = ref(1)
const log = ref<Page<PlatformLogEntry> | null>(null)
const errorMessage = ref<string | null>(null)

/** The backend keeps names of modules and rights, accounts and paths as they are; here they become readable. */
const describe = ({ action, details, method, path }: PlatformLogEntry) => {
  if (action === 'MODULES_CHANGED') {
    const tokens = (details ?? '').split(' ')
    const names = (sign: string) => tokens.filter(token => token.startsWith(sign)).map(token => t(`settings.club.moduleNames.${token.slice(1)}`)).join(', ')
    return [names('+') && t('platform.log.modulesOn', { modules: names('+') }), names('-') && t('platform.log.modulesOff', { modules: names('-') })].filter(Boolean).join(' · ')
  }
  if (action === 'RIGHT_REVOKED' && details) {
    const split = details.lastIndexOf(' ')
    return `${details.slice(0, split)}: ${t(`users.permissionNames.${details.slice(split + 1)}`)}`
  }
  if (action === 'CLUB_REQUEST') {
    return [`${method} ${path}`, details && t('platform.log.asMember', { name: details })].filter(Boolean).join(' · ')
  }
  return details ?? '–'
}

const columns = computed<TableColumn<PlatformLogEntry>[]>(() => [
  { accessorKey: 'createdAt', header: t('platform.log.date'), cell: ({ row }) => new Date(row.original.createdAt).toLocaleString(locale.value, { dateStyle: 'medium', timeStyle: 'short' }) },
  { accessorKey: 'action', header: t('platform.log.action'), meta: { cardTitle: true, class: { td: 'font-medium text-highlighted' } }, cell: ({ row }) => t(`platform.log.actions.${row.original.action}`) },
  ...(props.club ? [{ accessorKey: 'clubName', header: t('nav.club'), cell: ({ row }: { row: { original: PlatformLogEntry } }) => row.original.clubName ?? '–' }] : []),
  { accessorKey: 'details', header: t('platform.log.details'), meta: { class: { td: 'whitespace-normal [overflow-wrap:anywhere]' } }, cell: ({ row }) => describe(row.original) },
  { accessorKey: 'actor', header: t('platform.log.actor'), meta: { class: { td: 'break-all' } } }
])

const load = async () => {
  const separator = props.url.includes('?') ? '&' : '?'
  const { data, error } = await useAPI<Page<PlatformLogEntry>>(`${props.url}${separator}page=${page.value - 1}&size=${PAGE_SIZE}`, { method: 'GET' })
  errorMessage.value = error.value ? t('platform.log.loadError') : null
  log.value = data.value ?? null
}

watch(() => props.url, () => {
  page.value = 1
  load()
})
onMounted(load)
</script>
