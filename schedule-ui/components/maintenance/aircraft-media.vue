<template>
  <div class="space-y-5" data-aircraft-media>
    <fieldset class="space-y-2">
      <legend class="text-sm font-medium text-highlighted">{{ $t('maintenance.media.photo') }}</legend>
      <p class="text-xs text-muted">{{ $t('maintenance.media.photoHint') }}</p>
      <MaintenanceAircraftPhoto
        v-if="current.photoId" :aircraft-id="current.id" :photo-id="current.photoId" :alt="$t('maintenance.media.photoAlt', { name: current.registration })"
        class="max-w-sm"
      />
      <div class="flex flex-wrap items-center gap-2">
        <PhotoPicker
          :multiple="false" :loading="photoBusy" :label="current.photoId ? $t('maintenance.media.replacePhoto') : $t('maintenance.media.uploadPhoto')"
          data-upload-aircraft-photo @files="uploadPhoto"
        />
        <UButton
          v-if="current.photoId" color="error" variant="ghost" size="sm" icon="i-lucide-trash-2" :label="$t('maintenance.media.deletePhoto')"
          :disabled="photoBusy" data-delete-aircraft-photo @click="deletePhoto"
        />
      </div>
    </fieldset>

    <fieldset class="space-y-2">
      <legend class="text-sm font-medium text-highlighted">{{ manualLabel(category) }}</legend>
      <p class="text-xs text-muted">{{ $t('maintenance.media.manualHint') }}</p>
      <div class="flex flex-wrap items-center gap-2 text-sm" data-manual-state>
        <template v-if="current.manual?.url">
          <UIcon name="i-lucide-link" class="size-4 shrink-0 text-muted" />
          <a :href="current.manual.url" target="_blank" rel="noopener noreferrer" class="truncate text-primary hover:underline">{{ $t('maintenance.media.linked', { url: current.manual.url }) }}</a>
        </template>
        <template v-else-if="current.manual">
          <UIcon name="i-lucide-file-text" class="size-4 shrink-0 text-muted" />
          <button type="button" class="truncate text-primary hover:underline" @click="openManual(current.id, current.manual.fileName)">
            {{ $t('maintenance.media.uploaded', { name: current.manual.fileName ?? manualLabel(category), size: formatSize(current.manual.sizeBytes) }) }}
          </button>
        </template>
        <span v-else class="text-muted">{{ $t('maintenance.media.noManual') }}</span>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <UButton
          color="neutral" variant="outline" size="sm" icon="i-lucide-file-up" :loading="manualBusy"
          :label="current.manual && !current.manual.url ? $t('maintenance.media.replaceManual') : $t('maintenance.media.uploadManual')"
          data-upload-manual @click="manualInput?.click()"
        />
        <input ref="manualInput" type="file" accept="application/pdf,.pdf" class="hidden" data-manual-input @change="uploadManual">
        <UButton
          v-if="current.manual" color="error" variant="ghost" size="sm" icon="i-lucide-trash-2" :label="$t('maintenance.media.deleteManual')"
          :disabled="manualBusy" data-delete-manual @click="deleteManual"
        />
      </div>
      <form class="flex flex-col gap-2 sm:flex-row sm:items-start" @submit.prevent="saveLink">
        <UFormField :label="$t('maintenance.media.manualLink')" :error="linkError ?? undefined" class="flex-1">
          <UInput v-model="link" type="url" :placeholder="$t('maintenance.media.manualLinkPlaceholder')" class="w-full" data-manual-link-input />
        </UFormField>
        <UButton
          type="submit" color="neutral" variant="outline" icon="i-lucide-link" :label="$t('maintenance.media.saveLink')" :loading="manualBusy"
          :disabled="!link.trim()" class="sm:mt-6" data-save-manual-link
        />
      </form>
    </fieldset>
  </div>
</template>

<script lang="ts" setup>
import type { Aircraft, EquipmentCategory } from '~/types/maintenance'

/**
 * Photo and manual of a saved aircraft. Every change is stored at once (not with the form around it) and reported with
 * the aircraft as the server answers it.
 */
const props = defineProps<{ aircraft: Aircraft, category: EquipmentCategory }>()
const emit = defineEmits<{ changed: [aircraft: Aircraft] }>()

const { t } = useI18n()
const toast = useToast()
const { manualLabel, formatSize, openManual } = useAircraftMedia()

const current = ref<Aircraft>(props.aircraft)
watch(() => props.aircraft, (aircraft) => {
  current.value = aircraft
})
const link = ref(props.aircraft.manual?.url ?? '')
const linkError = ref<string | null>(null)
const photoBusy = ref(false)
const manualBusy = ref(false)
const manualInput = useTemplateRef<HTMLInputElement>('manualInput')

const changed = (aircraft: Aircraft) => {
  current.value = aircraft
  toast.add({ title: t('maintenance.media.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  emit('changed', aircraft)
}

const uploadPhoto = async (files: File[]) => {
  const original = files[0]
  if (!original) {
    return
  }
  const file = await scalePhoto(original)
  if (!isAcceptedPhoto(file)) {
    toast.add({ title: t('winch.photos.notAccepted', { name: original.name }), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  const body = new FormData()
  body.append('file', file, file.name)
  photoBusy.value = true
  const { data, error } = await useAPI<Aircraft>(`/maintenance/aircraft/${current.value.id}/photo`, { method: 'PUT', body })
  photoBusy.value = false
  if (error.value) {
    toast.add({ title: t(error.value.statusCode === 413 ? 'winch.photos.tooLarge' : 'maintenance.media.photoError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  changed(data.value as Aircraft)
}

const deletePhoto = async () => {
  photoBusy.value = true
  const { data, error } = await useAPI<Aircraft>(`/maintenance/aircraft/${current.value.id}/photo`, { method: 'DELETE' })
  photoBusy.value = false
  if (error.value) {
    toast.add({ title: t('maintenance.media.photoError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  changed(data.value as Aircraft)
}

const uploadManual = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) {
    return
  }
  if (file.type !== 'application/pdf') {
    toast.add({ title: t('maintenance.media.manualNotPdf'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  if (file.size > MANUAL_MAX_BYTES) {
    toast.add({ title: t('maintenance.media.manualTooLarge'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  const body = new FormData()
  body.append('file', file, file.name)
  manualBusy.value = true
  const { data, error } = await useAPI<Aircraft>(`/maintenance/aircraft/${current.value.id}/manual`, { method: 'PUT', body })
  manualBusy.value = false
  if (error.value) {
    const status = error.value.statusCode
    toast.add({ title: t(status === 413 ? 'maintenance.media.manualTooLarge' : status === 400 ? 'maintenance.media.manualNotPdf' : 'maintenance.media.manualError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  link.value = ''
  changed(data.value as Aircraft)
}

const saveLink = async () => {
  const url = link.value.trim()
  linkError.value = null
  if (!isWebsite(url)) {
    linkError.value = t('maintenance.media.invalidLink')
    return
  }
  manualBusy.value = true
  const { data, error } = await useAPI<Aircraft>(`/maintenance/aircraft/${current.value.id}/manual/link`, { method: 'PUT', body: { url } })
  manualBusy.value = false
  if (error.value) {
    if (error.value.statusCode === 400) {
      linkError.value = t('maintenance.media.invalidLink')
    } else {
      toast.add({ title: t('maintenance.media.manualError'), icon: 'i-lucide-bomb', color: 'error' })
    }
    return
  }
  const saved = data.value as Aircraft
  link.value = saved.manual?.url ?? ''
  changed(saved)
}

const deleteManual = async () => {
  manualBusy.value = true
  const { data, error } = await useAPI<Aircraft>(`/maintenance/aircraft/${current.value.id}/manual`, { method: 'DELETE' })
  manualBusy.value = false
  if (error.value) {
    toast.add({ title: t('maintenance.media.manualError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  link.value = ''
  changed(data.value as Aircraft)
}
</script>
