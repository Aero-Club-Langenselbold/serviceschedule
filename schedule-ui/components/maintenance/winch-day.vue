<template>
  <div class="space-y-6">
    <div class="rounded-xl border border-default bg-default p-4" data-winch-header>
      <div class="flex flex-wrap items-center gap-2">
        <UBadge v-if="detail.today" color="primary" variant="subtle" :label="$t('winch.today')" />
        <span class="font-medium text-highlighted">{{ formatDay(detail.date) }}</span>
      </div>
      <p class="mt-2 text-sm" data-drivers>
        <span class="text-muted">{{ $t('winch.drivers') }}:</span>
        <span class="ml-1 font-medium text-highlighted">{{ detail.drivers.length ? detail.drivers.map(driver => driver.name ?? $t('common.unknownUser')).join(', ') : $t('winch.noDrivers') }}</span>
      </p>
      <p v-if="detail.editable" class="mt-1 text-xs text-muted">{{ $t('winch.recordHint') }}</p>
    </div>

    <!-- the operating direction: the ropes follow the one of the winch driver, without it the one of the flight director -->
    <section v-if="detail.direction.options.length || detail.direction.name" class="rounded-xl border border-default bg-default p-4" data-winch-direction>
      <h2 class="text-sm font-medium text-muted">{{ $t('winch.direction.label') }}</h2>
      <p class="mt-1 text-xl font-semibold text-highlighted" data-winch-direction-value>{{ detail.direction.name ?? detail.direction.flightDirector ?? $t('winch.direction.none') }}</p>
      <p v-if="detail.direction.name && detail.direction.setAt" class="mt-1 text-sm text-muted" data-winch-direction-source>
        {{ $t('winch.direction.setBy', { name: detail.direction.setBy?.name ?? $t('winch.unknownUser'), when: formatWhen(detail.direction.setAt) }) }}
      </p>
      <p v-else-if="detail.direction.flightDirector" class="mt-1 text-sm text-muted" data-winch-direction-source>{{ $t('winch.direction.fromFlightDirector') }}</p>
      <p v-if="directionDiffers" class="mt-1 text-sm text-warning" data-winch-direction-differs>
        {{ $t('winch.direction.differs', { direction: detail.direction.flightDirector }) }}
      </p>
      <div v-if="detail.editable" class="mt-3 flex flex-wrap gap-2">
        <UButton
          v-for="option in detail.direction.options.filter(item => item.id !== detail.direction.id)" :key="option.id" color="neutral" variant="outline"
          icon="i-lucide-compass" :label="$t('winch.direction.set', { direction: option.name })" :loading="busy" :data-set-winch-direction="option.name"
          @click="setDirection(option.id)"
        />
        <UButton
          v-if="detail.direction.id" color="neutral" variant="ghost" icon="i-lucide-undo-2" :label="$t('winch.direction.clear')" :loading="busy"
          data-clear-winch-direction @click="setDirection(null)"
        />
      </div>
    </section>

    <p v-if="!detail.ropes.length" class="text-sm text-muted" data-no-ropes>{{ detail.editable ? $t('winch.noRopesConfigured') : $t('winch.noRopeEntries') }}</p>

    <!-- one card per rope, side by side from tablet width on -->
    <div v-if="detail.ropes.length" class="grid gap-4 md:grid-cols-2" :class="{ 'xl:grid-cols-3': detail.ropes.length > 2 }" data-ropes>
      <section
        v-for="entry in detail.ropes" :key="entry.rope.id" class="flex min-w-0 flex-col rounded-xl border border-default bg-default p-4"
        :data-rope="entry.rope.id"
      >
        <div class="flex flex-wrap items-center justify-between gap-2">
          <h2 class="flex items-center gap-2 text-lg font-semibold text-highlighted">
            <UIcon name="i-lucide-cable" class="size-5 text-primary" />
            <span data-rope-label>{{ ropeLabel(entry) }}</span>
            <UBadge
              v-if="entry.retiredOn" color="neutral" variant="subtle" size="sm" icon="i-lucide-archive"
              :label="$t('winch.retire.retiredOn', { date: formatDay(entry.retiredOn) })" data-retired
            />
            <UBadge v-else-if="!entry.rope.active" color="neutral" variant="subtle" size="sm" :label="$t('winch.inactive')" />
          </h2>
          <div v-if="countsOf(entry).length" class="flex flex-wrap gap-1" data-incident-counts>
            <UBadge v-for="count in countsOf(entry)" :key="count.name" color="warning" variant="subtle" :label="`${count.name} × ${count.count}`" />
          </div>
        </div>
  
        <!-- launches of the day and the total of the rope; "+" counts one more for today -->
        <div class="mt-4 rounded-lg bg-elevated p-3" data-launches>
          <div class="flex items-end justify-between gap-3">
            <div class="min-w-0">
              <p class="text-sm text-muted">{{ detail.today ? $t('winch.launches.today') : $t('winch.launches.day') }}</p>
              <form v-if="launchesEditable(entry)" class="mt-1 flex items-center gap-2" data-launches-form @submit.prevent="saveLaunches(entry)">
                <UInput
                  v-model="launchInputs[entry.rope.id]" type="number" inputmode="numeric" min="0" :max="MAX_LAUNCHES" step="1" class="w-24"
                  :aria-label="$t('winch.launches.input', { rope: entry.rope.name })" data-launches-input
                />
                <UButton
                  v-if="launchesChanged(entry)" type="submit" icon="i-lucide-save" size="sm" :label="$t('common.save')" :loading="busy"
                  :disabled="parsedLaunches(entry) === null" data-save-launches
                />
              </form>
              <p v-else class="text-2xl font-semibold tabular-nums text-highlighted" data-launches-value>{{ entry.launches }}</p>
            </div>
            <UButton
              v-if="detail.editable && entry.rope.active" icon="i-lucide-plus" size="xl" :label="$t('winch.launches.count')"
              :aria-label="$t('winch.launches.countOf', { rope: entry.rope.name })" :loading="counting === entry.rope.id" :disabled="!!counting"
              data-count-launch @click="countLaunch(entry)"
            />
          </div>
          <p v-if="launchesChanged(entry) && parsedLaunches(entry) === null" class="mt-1 text-xs text-error" data-launches-invalid>{{ $t('winch.launches.invalid') }}</p>
          <div class="mt-2 flex flex-wrap items-center justify-between gap-2">
            <p class="text-sm text-muted" data-launch-total>
              {{ $t('winch.launches.total') }}: <span class="font-medium tabular-nums text-highlighted">{{ entry.launchTotal }}</span>
            </p>
            <!-- winch book administrators take a worn out rope out of service today; a new one with its name takes its place -->
            <UButton
              v-if="canManageWinch && detail.today && !entry.retiredOn" icon="i-lucide-archive" color="neutral" variant="ghost" size="sm"
              :label="$t('winch.retire.action')" :aria-label="$t('winch.retire.titleOf', { name: entry.rope.name })" data-retire-rope
              @click="retireOf = { id: entry.rope.id, name: ropeLabel(entry), launchTotal: entry.launchTotal }; retireOpen = true"
            />
          </div>
          <p v-if="entry.launches && entry.launchesUpdatedAt" class="mt-1 text-xs text-muted" data-launches-meta>
            {{ $t('winch.launches.countedBy', { name: entry.launchesUpdatedBy?.name ?? $t('winch.unknownUser'), when: formatWhen(entry.launchesUpdatedAt) }) }}
          </p>
        </div>

        <!-- record an incident: one button per kind -->
        <div v-if="detail.editable && entry.rope.active && detail.incidentTypes.length" class="mt-4">
          <p class="mb-2 text-sm text-muted">{{ $t('winch.addIncident') }}</p>
          <div class="grid grid-cols-2 gap-2 sm:grid-cols-3 md:grid-cols-2 lg:grid-cols-3">
            <UButton
              v-for="type in detail.incidentTypes" :key="type.id" icon="i-lucide-plus" color="neutral" variant="outline" block
              class="justify-start" :label="type.name" :disabled="busy" :data-add-incident="type.id" @click="openIncident(entry, type)"
            />
          </div>
        </div>
  
        <ul v-if="entry.incidents.length" class="mt-4 divide-y divide-default rounded-lg border border-default" data-incidents>
          <li v-for="incident in entry.incidents" :key="incident.id" class="flex items-start gap-3 px-3 py-2" :data-incident="incident.id">
            <span class="w-12 shrink-0 pt-0.5 text-sm tabular-nums text-muted">{{ formatTime(incident.createdAt) }}</span>
            <div class="min-w-0 flex-1">
              <p class="font-medium text-highlighted">{{ incident.type.name }}</p>
              <p v-if="incident.ropePosition" class="text-xs text-muted" data-incident-position>{{ $t('winch.incidentPosition', { position: incident.ropePosition }) }}</p>
              <p class="text-xs text-muted">{{ $t('winch.driver', { name: incident.driver?.name ?? $t('winch.unknownUser') }) }}</p>
              <p v-if="incident.comment" class="mt-1 text-sm text-default">{{ incident.comment }}</p>
              <dl v-if="incident.answers.length" class="mt-1 space-y-0.5 text-sm" data-incident-answers>
                <div v-for="(answer, index) in incident.answers" :key="index" class="flex flex-wrap gap-x-1">
                  <dt class="text-muted">{{ answer.question }}</dt>
                  <dd class="font-medium text-highlighted">{{ answerText(answer) }}</dd>
                </div>
              </dl>
              <p v-if="incident.materials.length" class="mt-1 flex items-start gap-1 text-sm text-default" data-incident-materials>
                <UIcon name="i-lucide-package" class="mt-0.5 size-3.5 shrink-0 text-muted" />
                {{ incident.materials.map(materialLabel).join(', ') }}
              </p>
              <p
                v-if="incident.materials.some(material => material.incompatible)" class="mt-1 flex items-start gap-1 text-sm font-medium text-warning"
                data-incident-incompatible
              >
                <UIcon name="i-lucide-triangle-alert" class="mt-0.5 size-3.5 shrink-0" />
                {{ $t('winch.materials.incompatibleRecorded', { names: incident.materials.filter(material => material.incompatible).map(material => material.name).join(', ') }) }}
              </p>
            </div>
            <ConfirmationDialog
              v-if="incident.deletable" variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
              :tooltip="$t('winch.deleteIncident')" :modal-title="$t('winch.deleteIncidentConfirm')"
              :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => removeIncident(incident)"
            />
          </li>
        </ul>
        <p v-else class="mt-4 text-sm text-muted">{{ $t('winch.noIncidents') }}</p>
  
        <!-- photos -->
        <div v-if="entry.photos.length || (detail.editable && entry.rope.active)" class="mt-4">
          <div class="mb-2 flex items-center justify-between gap-2">
            <h3 class="text-sm font-medium text-highlighted">{{ $t('winch.photos.title') }}</h3>
            <PhotoPicker
              v-if="detail.editable && entry.rope.active" :loading="uploading === entry.rope.id" :disabled="!!uploading && uploading !== entry.rope.id"
              data-add-photo @files="upload(entry, $event)"
            />
          </div>
          <div v-if="entry.photos.length" class="grid grid-cols-3 gap-2 sm:grid-cols-4 md:grid-cols-3 lg:grid-cols-4">
            <MaintenanceWinchPhoto v-for="photo in entry.photos" :key="photo.id" :photo="photo" @delete="removePhoto" />
          </div>
          <p v-else class="text-sm text-muted">{{ $t('winch.photos.none') }}</p>
        </div>
  
        <!-- remark of the rope, at the bottom of every card so they line up -->
        <div class="mt-auto pt-4">
          <h3 class="text-sm font-medium text-highlighted">{{ $t('winch.ropeRemark') }}</h3>
          <template v-if="detail.remarksEditable">
            <UTextarea
              v-model="ropeRemarks[entry.rope.id]" :rows="2" autoresize class="mt-2 w-full" :placeholder="$t('winch.ropeRemarkPlaceholder')"
              :aria-label="$t('winch.ropeRemarkOf', { rope: entry.rope.name })" data-rope-remark-input
            />
            <div class="mt-2 flex flex-wrap items-center justify-between gap-2">
              <RemarkMeta :remark="entry.remark" />
              <UButton
                icon="i-lucide-save" :label="$t('common.save')" size="sm" class="ml-auto" :loading="busy"
                :disabled="(ropeRemarks[entry.rope.id] ?? '').trim() === (entry.remark.text ?? '')" data-save-rope-remark
                @click="saveRemark(`/maintenance/winch/days/${detail.date}/ropes/${entry.rope.id}/remark`, ropeRemarks[entry.rope.id] ?? '', entry.remark.version)"
              />
            </div>
          </template>
          <template v-else>
            <p v-if="entry.remark.text" class="mt-1 whitespace-pre-line text-sm text-default" data-rope-remark-text>{{ entry.remark.text }}</p>
            <p v-else class="mt-1 text-sm text-muted">{{ $t('winch.noRemark') }}</p>
            <RemarkMeta :remark="entry.remark" class="mt-1" />
          </template>
        </div>
      </section>
    </div>

    <!-- general remark of the day, below the ropes -->
    <section class="rounded-xl border border-default bg-default p-4" data-day-remark>
      <h2 class="font-semibold text-highlighted">{{ $t('winch.dayRemark') }}</h2>
      <template v-if="detail.remarksEditable">
        <UTextarea
          v-model="dayRemark" :rows="3" autoresize class="mt-3 w-full" :placeholder="$t('winch.dayRemarkPlaceholder')"
          :aria-label="$t('winch.dayRemark')" data-day-remark-input
        />
        <div class="mt-2 flex flex-wrap items-center justify-between gap-2">
          <RemarkMeta :remark="detail.remark" />
          <UButton
            icon="i-lucide-save" :label="$t('common.save')" :disabled="dayRemark.trim() === (detail.remark.text ?? '')" :loading="busy"
            class="ml-auto" data-save-day-remark @click="saveRemark(`/maintenance/winch/days/${detail.date}/remark`, dayRemark, detail.remark.version)"
          />
        </div>
      </template>
      <template v-else>
        <p v-if="detail.remark.text" class="mt-2 whitespace-pre-line text-sm text-default" data-day-remark-text>{{ detail.remark.text }}</p>
        <p v-else class="mt-2 text-sm text-muted">{{ $t('winch.noRemark') }}</p>
        <RemarkMeta :remark="detail.remark" class="mt-1" />
      </template>
    </section>

    <!-- winch students at the side of the instructors -->
    <MaintenanceWinchTraining :detail="detail" @update="emit('update', $event)" @failed="failed" />

    <MaintenanceWinchRopeRetire v-model:open="retireOpen" :rope="retireOf" @retired="emit('reload')" />

    <MaintenanceWinchIncidentForm
      v-model:open="incidentOpen" :rope="incidentRope" :type="incidentType" :winch="detail.winch"
      @recorded="emit('update', $event)" @failed="failed"
    />
  </div>
</template>

<script lang="ts" setup>
import type { PropType } from 'vue'
import type { WinchAnswer, WinchDay, WinchIncident, WinchIncidentType, WinchMaterial, WinchPhoto, WinchRemark, WinchRopeEntries } from '~/types/winch'

/**
 * The page of a day in the winch book: incidents, photos and remarks per rope plus the remark of the day. What can be
 * changed comes from the flags of the response; the backend enforces the rules.
 */
const props = defineProps<{ detail: WinchDay }>()
const emit = defineEmits<{ update: [detail: WinchDay], reload: [] }>()

const { t, locale } = useI18n()
const toast = useToast()
const { formatDay, formatWhen } = useMaintenance()
const { canManageWinch } = storeToRefs(useUserStore())
// the rope to retire
const retireOf = ref<{ id: string, name: string, launchTotal: number } | null>(null)
const retireOpen = ref(false)

const busy = ref(false)
const uploading = ref<string | null>(null)
const dayRemark = ref('')
const ropeRemarks = reactive<Record<string, string>>({})
const incidentOpen = ref(false)
const incidentRope = ref<WinchRopeEntries | null>(null)
const incidentType = ref<WinchIncidentType | null>(null)
const launchInputs = reactive<Record<string, string | number>>({})
const counting = ref<string | null>(null)

/** Largest number of launches of a rope on one day, as the backend accepts it. */
const MAX_LAUNCHES = 9999

// the inputs follow the saved remarks, e.g. after somebody else changed them
watch(() => props.detail, (detail) => {
  dayRemark.value = detail.remark.text ?? ''
  detail.ropes.forEach((entry) => {
    ropeRemarks[entry.rope.id] = entry.remark.text ?? ''
    launchInputs[entry.rope.id] = String(entry.launches)
  })
}, { immediate: true })

const formatTime = (timestamp: string) => new Date(timestamp).toLocaleTimeString(locale.value, { hour: '2-digit', minute: '2-digit' })

/** "Seil links (Stoffseil)"; the name may follow the operating direction, what is counted belongs to the position. */
const ropeLabel = (entry: WinchRopeEntries) => entry.position ? t('winch.ropeAt', { position: entry.position, name: entry.rope.name }) : entry.rope.name

/** Incidents of a rope by kind, in the order they were recorded first. */
const countsOf = (entry: WinchRopeEntries) => {
  const counts = new Map<string, number>()
  entry.incidents.forEach(incident => counts.set(incident.type.name, (counts.get(incident.type.name) ?? 0) + 1))
  return [...counts].map(([name, count]) => ({ name, count }))
}

/** Yes/no answers are stored as YES/NO and shown in the language of the page. */
const answerText = (answer: WinchAnswer) => answer.answerType === 'YES_NO'
  ? t(answer.answer === 'YES' ? 'winch.questions.yes' : 'winch.questions.no')
  : answer.answer
const materialLabel = (material: WinchMaterial) => [material.quantity, material.unit, material.name].filter(part => part !== null && part !== '').join(' ')

const failed = (error: any) => {
  if (error?.statusCode === 409) {
    toast.add({ title: t('winch.conflict'), icon: 'i-lucide-refresh-cw', color: 'warning' })
    emit('reload')
    return
  }
  toast.add({ title: error?.statusCode === 413 ? t('winch.photos.tooLarge') : t('winch.saveError'), icon: 'i-lucide-bomb', color: 'error' })
}

const send = async (url: string, options: Record<string, unknown>) => {
  busy.value = true
  const { data, error } = await useAPI<WinchDay>(url, options)
  busy.value = false
  if (error.value) {
    failed(error.value)
    return false
  }
  emit('update', data.value as WinchDay)
  return true
}

const directionDiffers = computed(() => {
  const { name, flightDirector } = props.detail.direction
  return !!name && !!flightDirector && name !== flightDirector
})
/** null: the direction of the flight director counts again. */
const setDirection = (directionId: string | null) => send('/maintenance/winch/direction', { method: 'PUT', body: { directionId } })

const openIncident = (entry: WinchRopeEntries, type: WinchIncidentType) => {
  incidentRope.value = entry
  incidentType.value = type
  incidentOpen.value = true
}

/** A rope no longer in use can only be corrected if it already has launches on that day (the backend refuses new ones). */
const launchesEditable = (entry: WinchRopeEntries) => props.detail.remarksEditable && (entry.rope.active || entry.launches > 0)

/** The launches typed in, null unless a whole number from 0 to MAX_LAUNCHES. */
const parsedLaunches = (entry: WinchRopeEntries) => {
  const text = String(launchInputs[entry.rope.id] ?? '').trim()
  if (!/^\d+$/.test(text)) {
    return null
  }
  const value = Number(text)
  return value <= MAX_LAUNCHES ? value : null
}

const launchesChanged = (entry: WinchRopeEntries) => String(launchInputs[entry.rope.id] ?? '').trim() !== String(entry.launches)

const saveLaunches = (entry: WinchRopeEntries) => {
  const launches = parsedLaunches(entry)
  if (launches === null || !launchesChanged(entry)) {
    return
  }
  return send(`/maintenance/winch/days/${props.detail.date}/ropes/${entry.rope.id}/launches`, { method: 'PUT', body: { launches } })
}

/** "+": one more launch today, counted on the server so taps on several devices add up. */
const countLaunch = async (entry: WinchRopeEntries) => {
  counting.value = entry.rope.id
  const { data, error } = await useAPI<WinchDay>(`/maintenance/winch/ropes/${entry.rope.id}/launches`, { method: 'POST' })
  counting.value = null
  if (error.value) {
    failed(error.value)
    return
  }
  emit('update', data.value as WinchDay)
}

const removeIncident = (incident: WinchIncident) => send(`/maintenance/winch/incidents/${incident.id}`, { method: 'DELETE' })
const removePhoto = (photo: WinchPhoto) => send(`/maintenance/winch/photos/${photo.id}`, { method: 'DELETE' })

// no toast: the line "last changed by" below the remark tells it was saved (toasts would cover the inputs on phones)
const saveRemark = (url: string, text: string, version: number | null) => send(url, { method: 'PUT', body: { text: text.trim() || null, version } })

const upload = async (entry: WinchRopeEntries, files: File[]) => {
  const ropeId = entry.rope.id
  if (!files.length) {
    return
  }
  uploading.value = ropeId
  for (const original of files) {
    const file = await scalePhoto(original)
    if (!isAcceptedPhoto(file)) {
      toast.add({ title: t('winch.photos.notAccepted', { name: original.name }), icon: 'i-lucide-bomb', color: 'error' })
      continue
    }
    const body = new FormData()
    body.append('file', file, file.name)
    const { data, error } = await useAPI<WinchDay>(`/maintenance/winch/ropes/${ropeId}/photos`, { method: 'POST', body })
    if (error.value) {
      failed(error.value)
      break
    }
    emit('update', data.value as WinchDay)
  }
  uploading.value = null
}

/** Who changed a remark last and when. */
const RemarkMeta = defineComponent({
  props: { remark: { type: Object as PropType<WinchRemark>, required: true } },
  setup(componentProps) {
    return () => componentProps.remark.text && componentProps.remark.updatedAt
      ? h('p', { class: 'text-xs text-muted' }, t('winch.remarkBy', {
          name: componentProps.remark.updatedBy?.name ?? t('winch.unknownUser'),
          when: formatWhen(componentProps.remark.updatedAt)
        }))
      : h('span')
  }
})
</script>
