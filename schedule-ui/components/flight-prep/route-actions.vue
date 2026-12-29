<template>
  <div class="flex flex-wrap items-center gap-2" data-route-actions>
    <UButton icon="i-lucide-save" :label="$t('flightPrep.route.save')" :disabled="content.points.length < 2" data-save-route @click="openSave" />
    <UButton color="neutral" variant="outline" icon="i-lucide-folder-open" :label="$t('flightPrep.route.library')" data-open-library @click="libraryOpen = true" />
    <UDropdownMenu :items="files">
      <UButton color="neutral" variant="outline" icon="i-lucide-file-down" trailing-icon="i-lucide-chevron-down" :label="$t('flightPrep.route.files')" data-route-files />
    </UDropdownMenu>
    <ConfirmationDialog
      v-if="content.points.length" variant="ghost" color="neutral" icon="i-lucide-eraser" :loading="false" :button-label="$t('flightPrep.route.clear')" :confirm-label="$t('flightPrep.route.clear')" :abort-label="$t('common.cancel')"
      :tooltip="$t('flightPrep.route.clear')" button-class="" :modal-title="$t('flightPrep.route.clearConfirm')" :on-confirm="clear"
    />
    <p v-if="message" class="text-sm text-success" role="status" data-route-message>{{ message }}</p>

    <UModal v-model:open="saveOpen" :title="$t('flightPrep.route.save')" :description="$t('flightPrep.route.saveHint')">
      <template #body>
        <form id="save-route" class="space-y-4" @submit.prevent="save(false)">
          <Messages v-if="errorMessage" :error-message="errorMessage" :success-message="null" />
          <UFormField :label="$t('flightPrep.route.name')" required><UInput v-model="name" maxlength="100" autofocus class="w-full" data-route-name /></UFormField>
          <USwitch v-model="shared" :label="$t('flightPrep.route.shared')" :description="$t('flightPrep.route.sharedHint')" data-route-shared />
        </form>
      </template>
      <template #footer>
        <UButton type="submit" form="save-route" :label="$t('common.save')" :loading="busy" :disabled="busy || !name.trim()" data-confirm-save />
        <UButton v-if="plan.id" color="neutral" variant="outline" :label="$t('flightPrep.route.saveCopy')" :disabled="busy || !name.trim()" data-save-copy @click="save(true)" />
        <UButton color="neutral" variant="ghost" :label="$t('common.cancel')" @click="saveOpen = false" />
      </template>
    </UModal>
    <FlightPrepRouteLibrary v-model:open="libraryOpen" :changed="changed" @chosen="chosen" @deleted="id => { if (plan.id === id) detach() }" />
    <FlightPrepCupImport v-model:open="importOpen" :changed="changed && !blank" @task="task => { setPoints(task.points); if (!plan.name) plan.name = task.name; importOpen = false }" @point="placeNext" />
  </div>
</template>

<script lang="ts" setup>
import type { RouteDetail } from '~/types/flight-preparation'

/** Storing, opening, importing and exporting the route being planned. */
const { t } = useI18n()
const { plan, content, changed, blank, clear, open, setPoints, placeNext } = useRoutePlan()

const libraryOpen = ref(false)
const importOpen = ref(false)
const saveOpen = ref(false)
const name = ref('')
const shared = ref(false)
const busy = ref(false)
const errorMessage = ref<string | null>(null)
const message = ref<string | null>(null)

const openSave = () => {
  name.value = plan.value.name || content.value.points.map(pointLabel).filter((_, index, all) => index === 0 || index === all.length - 1).join(' – ').slice(0, 100)
  shared.value = plan.value.shared
  errorMessage.value = message.value = null
  saveOpen.value = true
}

const save = async (copy: boolean) => {
  if (busy.value) return
  busy.value = true
  errorMessage.value = null
  const id = copy ? null : plan.value.id
  const { data, error } = await useAPI<RouteDetail>(id ? `/flight-preparation/routes/${id}` : '/flight-preparation/routes', {
    method: id ? 'PUT' : 'POST', body: { name: name.value.trim(), shared: shared.value, version: id ? plan.value.version : null, content: content.value }
  })
  busy.value = false
  if (error.value || !data.value) {
    const code = error.value?.statusCode
    errorMessage.value = t(code === 400 ? 'flightPrep.route.invalid' : code === 403 ? 'flightPrep.route.notNow' : code === 404 ? 'flightPrep.route.gone' : code === 409 ? (id ? 'flightPrep.route.conflict' : 'flightPrep.route.tooMany') : 'flightPrep.route.saveError')
    return
  }
  open(data.value)
  saveOpen.value = false
  message.value = t('flightPrep.route.saved')
}

const chosen = (route: RouteDetail) => {
  open(route)
  libraryOpen.value = false
  message.value = route.route.mine ? null : t('flightPrep.route.openedCopy')
}
// deleted meanwhile: what is on the screen can be stored anew
const detach = () => {
  plan.value.id = plan.value.version = null
}

const placed = computed(() => content.value.points.length > 1 && content.value.points.every(hasPosition))
const download = (type: 'cup' | 'gpx') => {
  const title = plan.value.name || t('flightPrep.route.title')
  const points = content.value.points.map((point, index) => ({ ...point, name: pointLabel(point, index) })).filter(hasPosition)
  const text = type === 'cup' ? writeCup(title, points) : writeGpx(title, points)
  const url = URL.createObjectURL(new Blob([text], { type: type === 'cup' ? 'text/csv;charset=utf-8' : 'application/gpx+xml' }))
  const link = Object.assign(document.createElement('a'), { href: url, download: `${title.replace(/[^\p{L}\p{N}_]+/gu, '-').replace(/^-|-$/g, '') || 'route'}.${type}` })
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
const files = computed(() => [
  [{ label: t('flightPrep.route.importCup'), icon: 'i-lucide-file-up', onSelect: () => { importOpen.value = true } }],
  [
    { label: t('flightPrep.route.exportCup'), icon: 'i-lucide-file-down', disabled: !placed.value, onSelect: () => download('cup') },
    { label: t('flightPrep.route.exportGpx'), icon: 'i-lucide-file-down', disabled: !placed.value, onSelect: () => download('gpx') }
  ]
])
defineExpose({ download })
</script>
