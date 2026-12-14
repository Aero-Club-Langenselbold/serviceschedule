<template>
  <div data-platform-log>
    <Messages :error-message="errorMessage" :success-message="null" class="mb-4" />
    <p class="mb-4 text-sm text-muted">{{ $t('platform.log.description') }}</p>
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

/** What super administrators did, latest first. */
const PAGE_SIZE = 20

const { t, locale } = useI18n()
const page = ref(1)
const log = ref<Page<PlatformLogEntry> | null>(null)
const errorMessage = ref<string | null>(null)

const columns = computed<TableColumn<PlatformLogEntry>[]>(() => [
  { accessorKey: 'createdAt', header: t('platform.log.date'), cell: ({ row }) => new Date(row.original.createdAt).toLocaleString(locale.value, { dateStyle: 'medium', timeStyle: 'short' }) },
  { accessorKey: 'action', header: t('platform.log.action'), meta: { cardTitle: true, class: { td: 'font-medium text-highlighted' } }, cell: ({ row }) => t(`platform.log.actions.${row.original.action}`) },
  { accessorKey: 'clubName', header: t('nav.club'), cell: ({ row }) => row.original.clubName ?? '–' },
  { accessorKey: 'details', header: t('platform.log.details'), meta: { class: { td: 'whitespace-normal break-words' } }, cell: ({ row }) => row.original.details ?? '–' },
  { accessorKey: 'actor', header: t('platform.log.actor'), meta: { class: { td: 'break-all' } } }
])

const load = async () => {
  const { data, error } = await useAPI<Page<PlatformLogEntry>>(`/platform/audit-log?page=${page.value - 1}&size=${PAGE_SIZE}`, { method: 'GET' })
  errorMessage.value = error.value ? t('platform.log.loadError') : null
  log.value = data.value ?? null
}

onMounted(load)
</script>
