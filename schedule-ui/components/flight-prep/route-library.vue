<template>
  <UModal v-model:open="open" :title="$t('flightPrep.route.library')" :description="$t('flightPrep.route.libraryHint')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions><HelpButton topic="operations/flight-planning#save" dialog /></template>
    <template #body>
      <div class="space-y-4" data-route-library>
        <Messages v-if="errorMessage" :error-message="errorMessage" :success-message="null" />
        <UAlert v-if="changed" color="warning" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('flightPrep.route.replaces')" data-replaces />
        <p v-if="routes && !routes.length" class="text-muted" data-no-routes>{{ $t('flightPrep.route.none') }}</p>
        <section v-for="group in groups" :key="group.title" class="space-y-2">
          <h3 class="font-medium text-highlighted">{{ $t(group.title) }}</h3>
          <ul class="divide-y divide-default rounded-lg border border-default">
            <li v-for="route in group.routes" :key="route.id" class="flex items-center gap-2 p-3" :data-route="route.id">
              <div class="min-w-0 flex-1">
                <p class="font-medium text-highlighted wrap-anywhere">{{ route.name }} <UBadge v-if="route.mine && route.shared" color="neutral" variant="subtle" size="sm" :label="$t('flightPrep.route.sharedBadge')" /></p>
                <p class="text-sm text-muted wrap-anywhere">{{ route.points.map((name, index) => name || `WP ${index + 1}`).join(' – ') }}</p>
                <p class="text-xs text-muted">{{ [route.mine ? null : route.owner ?? $t('common.unknownUser'), new Date(route.updatedAt).toLocaleDateString($t('app.dateLocale'), { dateStyle: 'medium' })].filter(Boolean).join(' · ') }}</p>
              </div>
              <UButton size="sm" color="neutral" variant="outline" :label="$t('flightPrep.route.open')" :loading="busy === route.id" :disabled="!!busy" data-choose-route @click="choose(route)" />
              <ConfirmationDialog
                v-if="route.deletable" variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class="" :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :tooltip="$t('flightPrep.route.delete')"
                :modal-title="$t('flightPrep.route.deleteConfirm', { name: route.name })" :on-confirm="() => remove(route)"
              />
            </li>
          </ul>
        </section>
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { RouteDetail, RouteSummary } from '~/types/flight-preparation'

/** The own routes and the ones others shared. `changed`: opening one replaces what is not stored yet. */
const open = defineModel<boolean>('open', { required: true })
defineProps<{ changed: boolean }>()
const emit = defineEmits<{ chosen: [route: RouteDetail], deleted: [id: string] }>()

const { t } = useI18n()
const routes = ref<RouteSummary[] | null>(null)
const errorMessage = ref<string | null>(null)
const busy = ref<string | null>(null)

const groups = computed(() => [
  { title: 'flightPrep.route.own', routes: routes.value?.filter(route => route.mine) ?? [] },
  { title: 'flightPrep.route.ofOthers', routes: routes.value?.filter(route => !route.mine) ?? [] }
].filter(group => group.routes.length))

const load = async () => {
  const { data, error } = await useAPI<RouteSummary[]>('/flight-preparation/routes', { method: 'GET' })
  if (error.value || !data.value) errorMessage.value = t('flightPrep.route.loadError')
  else routes.value = data.value
}
watch(open, value => {
  if (!value) return
  errorMessage.value = null
  load()
}, { immediate: true })

const choose = async (route: RouteSummary) => {
  busy.value = route.id
  const { data, error } = await useAPI<RouteDetail>(`/flight-preparation/routes/${route.id}`, { method: 'GET' })
  busy.value = null
  if (error.value || !data.value) {
    errorMessage.value = t(error.value?.statusCode === 404 ? 'flightPrep.route.gone' : 'flightPrep.route.loadError')
    load()
  } else emit('chosen', data.value)
}

const remove = async (route: RouteSummary) => {
  const { error } = await useAPI(`/flight-preparation/routes/${route.id}`, { method: 'DELETE' })
  if (error.value && error.value.statusCode !== 404) {
    errorMessage.value = t('flightPrep.route.deleteError')
    return
  }
  emit('deleted', route.id)
  await load()
}
</script>
