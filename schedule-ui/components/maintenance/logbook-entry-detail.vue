<template>
  <UModal v-model:open="open" :title="entry ? logbookTitle(entry) : ''" :description="entry ? entry.aircraftLabel ?? $t('maintenance.logbook.noAircraft') : undefined" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="maintenance/logbook#change" dialog />
    </template>
    <template #body>
      <div v-if="!entry" class="flex justify-center py-8">
        <UIcon name="i-lucide-loader-circle" class="size-6 animate-spin text-muted" />
      </div>
      <div v-else class="space-y-5" data-logbook-detail>
        <div class="flex flex-wrap items-center gap-2">
          <UBadge :color="logbookKindColor(entry.kind)" variant="subtle" :icon="logbookKindIcon(entry.kind)">
            {{ $t(`maintenance.logbook.kinds.${entry.kind}`) }}
          </UBadge>
          <span class="text-sm font-medium text-highlighted">{{ formatDay(entry.date) }}</span>
          <div class="ml-auto flex gap-1">
            <UButton v-if="entry.editable" color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="$t('maintenance.logbook.edit')" data-edit-entry @click="emit('edit', entry)" />
            <ConfirmationDialog
              v-if="entry.deletable"
              variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
              :tooltip="$t('maintenance.logbook.delete')" :modal-title="$t('maintenance.logbook.deleteConfirm')"
              :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="remove"
            />
          </div>
        </div>

        <!-- a day of the winch book is changed in the winch book, the entry follows it -->
        <div v-if="entry.winchBook" class="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-elevated p-3" data-winch-entry>
          <p class="text-sm text-muted">{{ $t('maintenance.logbook.winchBookHint') }}</p>
          <UButton v-if="winchDayReachable" :to="winchDayPath(entry.date)" icon="i-lucide-truck" :label="$t('maintenance.logbook.openWinchDay')" data-open-winch-day />
        </div>

        <!-- a day of the flight operations: its events are the entry, they are only ever added to -->
        <FlightOpsLogbookDay v-if="entry.flightOpsDate" :date="entry.flightOpsDate" />

        <!-- a record of a change is written by the application and kept as it is -->
        <p v-if="entry.change" class="rounded-lg bg-elevated p-3 text-sm text-muted" data-change-entry>{{ $t('maintenance.logbook.changes.hint') }}</p>
        <MaintenanceLogbookChange v-if="entry.change" :change="entry.change" />

        <UAlert
          v-if="entry.incompatibleMaterial" color="warning" variant="subtle" icon="i-lucide-triangle-alert"
          :title="$t('maintenance.logbook.incompatibleMaterial')" :description="$t('maintenance.logbook.incompatibleMaterialHint')" data-incompatible-material
        />

        <p v-if="entry.details" class="whitespace-pre-line text-default [overflow-wrap:anywhere]" data-entry-details>{{ entry.details }}</p>

        <dl class="grid gap-3 sm:grid-cols-2">
          <div class="rounded-lg border border-default p-3">
            <dt class="text-xs text-muted">{{ $t('maintenance.logbook.performers') }}</dt>
            <dd class="font-medium text-highlighted" data-entry-performers>{{ names(entry.performers) }}</dd>
          </div>
          <div class="rounded-lg border border-default p-3">
            <dt class="text-xs text-muted">{{ $t('maintenance.logbook.aircraft') }}</dt>
            <dd class="flex items-center justify-between gap-2">
              <span class="truncate font-medium text-highlighted">{{ entry.aircraftLabel ?? $t('maintenance.logbook.noAircraft') }}</span>
              <UButton v-if="uses('MAINTENANCE') && entry.aircraftId" :to="`/maintenance/${entry.aircraftId}`" color="neutral" variant="link" size="xs" trailing-icon="i-lucide-arrow-right" :label="$t('maintenance.defect.openBoard')" class="shrink-0" />
            </dd>
          </div>
        </dl>

        <section v-if="entry.materials.length" class="space-y-2">
          <h3 class="text-sm font-semibold text-highlighted">{{ $t('maintenance.logbook.materials') }}</h3>
          <ul class="divide-y divide-default rounded-lg border border-default" data-entry-materials>
            <li v-for="line in entry.materials" :key="line.id" class="flex items-center justify-between gap-3 px-3 py-2 text-sm">
              <span class="min-w-0 truncate text-highlighted">{{ line.name }}</span>
              <span class="shrink-0 text-muted">{{ line.quantity ? [line.quantity, line.unit].filter(Boolean).join(' ') : $t('maintenance.logbook.used') }}</span>
            </li>
          </ul>
        </section>

        <section v-if="entry.defects.length && uses('DEFECTS')" class="space-y-2">
          <h3 class="text-sm font-semibold text-highlighted">{{ $t('maintenance.logbook.defects') }}</h3>
          <ul class="space-y-2" data-entry-defects>
            <li v-for="defect in entry.defects" :key="defect.id">
              <NuxtLink
                :to="`/maintenance/defects?defect=${defect.id}`"
                class="flex items-center gap-3 rounded-lg border border-default bg-muted p-3 hover:border-primary"
              >
                <UIcon name="i-lucide-triangle-alert" class="size-5 shrink-0 text-primary" />
                <span class="min-w-0 flex-1 truncate font-medium text-highlighted">{{ defect.title }}</span>
                <UBadge :color="defectStatusColor({ status: defect.status, signedAt: defect.signed ? 'signed' : null })" variant="subtle">
                  {{ defectStatusLabel({ status: defect.status, signedAt: defect.signed ? 'signed' : null }) }}
                </UBadge>
              </NuxtLink>
            </li>
          </ul>
        </section>

        <section v-if="!entry.winchBook && !entry.change && !entry.flightOpsDate" class="space-y-2">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <h3 class="text-sm font-semibold text-highlighted">{{ $t('maintenance.logbook.photos') }}</h3>
            <PhotoPicker v-if="entry.editable" :loading="uploading" data-add-photo @files="upload" />
          </div>
          <div v-if="entry.photos.length" class="grid grid-cols-3 gap-2 sm:grid-cols-4" data-entry-photos>
            <MaintenanceWinchPhoto
              v-for="photo in entry.photos" :key="photo.id" :photo="photo" :src="`/maintenance/logbook/photos/${photo.id}`" with-date
              @delete="removePhoto"
            />
          </div>
          <p v-else class="text-sm text-muted">{{ $t('winch.photos.none') }}</p>
        </section>

        <p class="text-xs text-muted" data-entry-meta>
          {{ $t('maintenance.logbook.createdBy', { name: personName(entry.createdBy), date: formatWhen(entry.createdAt) }) }}
          <template v-if="entry.updatedAt"> · {{ $t('maintenance.logbook.updatedBy', { name: personName(entry.updatedBy), date: formatWhen(entry.updatedAt) }) }}</template>
        </p>
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { LogbookEntry, LogbookPhoto, Person } from '~/types/maintenance'

/** A logbook entry with everything that belongs to it; who may change it is decided by the server (editable/deletable). */
const props = defineProps<{ entryId: string | null }>()
const emit = defineEmits<{ changed: [entry: LogbookEntry], deleted: [], edit: [entry: LogbookEntry] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { formatDay, formatWhen, defectStatusLabel, defectStatusColor, logbookKindColor, logbookKindIcon, logbookTitle } = useMaintenance()
const { uploadPhotos } = useLogbookPhotos()

const entry = ref<LogbookEntry | null>(null)

// the day of the winch book opens for winch drivers and winch book administrators, on a kiosk tablet only in the
// operation that has the winch book
const { canUseWinch, isKiosk } = storeToRefs(useUserStore())
const { uses } = useClubsStore()
const kioskOperation = useKioskOperation()
const winchDayReachable = computed(() => canUseWinch.value && (!isKiosk.value || isKioskPath('/maintenance/winch', kioskOperation.value)))
const uploading = ref(false)

const personName = (person: Person | null) => person?.name ?? t('common.unknownUser')
const names = (people: Person[]) => people.map(personName).join(', ')

const load = async () => {
  if (!props.entryId) {
    return
  }
  const { data, error } = await useAPI<LogbookEntry>(`/maintenance/logbook/${props.entryId}`, { method: 'GET' })
  if (error.value) {
    toast.add({ title: t(error.value.statusCode === 404 ? 'maintenance.logbook.notFound' : 'maintenance.loadError'), icon: 'i-lucide-bomb', color: 'error' })
    open.value = false
    return
  }
  entry.value = data.value as LogbookEntry
}

watch([open, () => props.entryId], ([isOpen]) => {
  if (isOpen) {
    entry.value = null
    load()
  }
}, { immediate: true })

const changed = (updated: LogbookEntry) => {
  entry.value = updated
  emit('changed', updated)
}

const upload = async (files: File[]) => {
  if (!entry.value || !files.length) {
    return
  }
  uploading.value = true
  await uploadPhotos(entry.value.id, files, changed)
  uploading.value = false
}

const removePhoto = async (photo: LogbookPhoto) => {
  const { data, error } = await useAPI<LogbookEntry>(`/maintenance/logbook/photos/${photo.id}`, { method: 'DELETE' })
  if (error.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  changed(data.value as LogbookEntry)
}

const remove = async () => {
  if (!entry.value) {
    return
  }
  const { error } = await useAPI(`/maintenance/logbook/${entry.value.id}`, { method: 'DELETE' })
  if (error.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('maintenance.deleted'), icon: 'i-lucide-circle-check', color: 'primary' })
  open.value = false
  emit('deleted')
}
</script>
