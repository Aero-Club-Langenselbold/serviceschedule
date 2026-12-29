<template>
  <UModal v-model:open="open" :title="$t('flightPrep.cup.title')" :description="$t('flightPrep.cup.hint')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions><HelpButton topic="operations/flight-planning#files" dialog /></template>
    <template #body>
      <div class="space-y-4" data-cup-import>
        <Messages v-if="errorMessage" :error-message="errorMessage" :success-message="null" />
        <input type="file" accept=".cup,text/csv,text/plain" class="block w-full text-sm" :aria-label="$t('flightPrep.cup.file')" data-cup-file @change="read">
        <template v-if="file">
          <p v-if="file.skipped" class="text-sm text-warning" data-cup-skipped>{{ $t('flightPrep.cup.skipped', { count: file.skipped }, file.skipped) }}</p>
          <section v-if="file.tasks.length" class="space-y-2">
            <h3 class="font-medium text-highlighted">{{ $t('flightPrep.cup.tasks') }}</h3>
            <p v-if="changed" class="text-sm text-muted">{{ $t('flightPrep.route.replaces') }}</p>
            <ul class="max-h-60 divide-y divide-default overflow-y-auto rounded-lg border border-default">
              <li v-for="(task, index) in file.tasks" :key="index" class="flex items-center gap-2 p-3">
                <p class="min-w-0 flex-1 text-sm wrap-anywhere"><span v-if="task.name" class="font-medium text-highlighted">{{ task.name }}: </span>{{ task.points.map(point => point.name).join(' – ') }}</p>
                <UButton size="sm" color="neutral" variant="outline" :label="$t('flightPrep.cup.use')" :disabled="isRouteTooLong(task.points.length)" data-use-task @click="emit('task', task)" />
              </li>
            </ul>
          </section>
          <section class="space-y-2">
            <h3 class="font-medium text-highlighted">{{ $t('flightPrep.cup.waypoints', { count: file.waypoints.length }, file.waypoints.length) }}</h3>
            <UInput v-model="search" type="search" icon="i-lucide-search" class="w-full" :placeholder="$t('flightPrep.cup.search')" :aria-label="$t('flightPrep.cup.search')" data-cup-search />
            <ul class="max-h-60 divide-y divide-default overflow-y-auto rounded-lg border border-default">
              <li v-for="(point, index) in shown" :key="index" class="flex items-center gap-2 px-3 py-1.5">
                <p class="min-w-0 flex-1 text-sm wrap-anywhere">{{ point.name }}</p>
                <UButton size="sm" color="neutral" variant="ghost" icon="i-lucide-plus" :label="$t('flightPrep.cup.add')" data-add-waypoint @click="add(point)" />
              </li>
            </ul>
            <p v-if="found.length > shown.length" class="text-sm text-muted">{{ $t('flightPrep.cup.more', { count: found.length - shown.length }) }}</p>
            <p v-if="added" class="text-sm text-success" role="status" data-added>{{ $t('flightPrep.cup.added', { name: added }) }}</p>
          </section>
        </template>
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { CupFile } from '~/composables/useRouteFiles'
import type { RoutePoint } from '~/types/flight-preparation'

/** Reads a CUP file on the device: a task replaces the route, single waypoints are added to it. */
const open = defineModel<boolean>('open', { required: true })
defineProps<{ changed: boolean }>()
const emit = defineEmits<{ task: [task: { name: string, points: RoutePoint[] }], point: [point: RoutePoint & { lon: number, lat: number }] }>()

const MAX_BYTES = 10 * 1024 * 1024
const SHOWN = 50

const { t } = useI18n()
const file = ref<CupFile | null>(null)
const errorMessage = ref<string | null>(null)
const search = ref('')
const added = ref<string | null>(null)

const found = computed(() => file.value?.waypoints.filter(point => point.name.toLowerCase().includes(search.value.trim().toLowerCase())) ?? [])
const shown = computed(() => found.value.slice(0, SHOWN))

const read = async (event: Event) => {
  const chosen = (event.target as HTMLInputElement).files?.[0]
  if (!chosen) return
  added.value = null
  search.value = ''
  file.value = chosen.size > MAX_BYTES ? null : readCup(decodeText(await chosen.arrayBuffer()))
  errorMessage.value = file.value?.waypoints.length ? null : t('flightPrep.cup.invalid')
  if (errorMessage.value) file.value = null
}
const add = (point: RoutePoint) => {
  if (!hasPosition(point)) return
  emit('point', { ...point })
  added.value = point.name
}
</script>
