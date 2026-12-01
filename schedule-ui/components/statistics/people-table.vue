<template>
  <DataTable :data="rows" :columns="columns" :data-people-table="id" />
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { PersonCount } from '~/types/statistics'

/** People with a count, highest first (as delivered by the backend). */
const props = defineProps<{
  id: string
  rows: PersonCount[]
  countLabel: string
}>()

const { t } = useI18n()
const { personName } = useStatistics()

const columns = computed<TableColumn<PersonCount>[]>(() => [
  { id: 'person', header: t('statistics.person'), cell: ({ row }) => personName(row.original.person), meta: { cardTitle: true } },
  { accessorKey: 'count', header: props.countLabel, meta: { class: { td: 'tabular-nums' } } }
])
</script>
