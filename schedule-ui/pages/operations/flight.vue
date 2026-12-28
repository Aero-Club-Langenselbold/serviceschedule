<template>
  <AppPage :title="$t('flightOps.title')" :description="description" :error-message="errorMessage">
    <template #actions>
      <UBadge v-if="day" :color="day.running ? 'success' : 'neutral'" variant="subtle" size="lg" data-flight-status>
        {{ $t(day.running ? 'flightOps.status.running' : day.exists ? 'flightOps.status.ended' : 'flightOps.status.notStarted') }}
      </UBadge>
      <UButton
        v-if="day?.exists" color="neutral" variant="outline" icon="i-lucide-file-down" :label="$t('flightOps.protocol')" :loading="downloading"
        data-flight-protocol @click="downloadProtocol"
      />
      <UButton v-if="day && !day.today" color="neutral" variant="outline" icon="i-lucide-calendar-check" :label="$t('flightOps.toToday')" to="/operations/flight" />
    </template>

    <div v-if="day" class="space-y-6">
      <!-- not started: who runs the operations starts them -->
      <section v-if="day.operable && !day.running" class="rounded-xl border border-default bg-default p-4" data-flight-start>
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('flightOps.start.title') }}</h2>
        <p class="mt-1 text-sm text-muted">{{ $t(day.exists ? 'flightOps.start.again' : 'flightOps.start.hint') }}</p>
        <div class="mt-4 flex flex-col gap-3 sm:flex-row sm:items-end">
          <UFormField :label="$t('flightOps.direction.label')" class="sm:w-48">
            <USelect v-model="startDirection" :items="directionItems" class="w-full" data-start-direction />
          </UFormField>
          <UFormField v-if="day.instructors.length" :label="$t('flightOps.instructor.label')" class="sm:w-64">
            <USelect v-model="startInstructor" :items="instructorItems" class="w-full" data-start-instructor />
          </UFormField>
          <UButton icon="i-lucide-plane-takeoff" :label="$t('flightOps.start.button')" :loading="busy" data-flight-start-button @click="start" />
        </div>
      </section>
      <p v-else-if="day.today && !day.running && !day.operable" class="text-sm text-muted" data-flight-not-running>{{ $t('flightOps.notRunning') }}</p>

      <div v-if="day.running || day.exists" class="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
        <!-- the responsible flight director -->
        <section class="rounded-xl border border-default bg-default p-4" data-flight-director>
          <h2 class="text-sm font-medium text-muted">{{ $t('flightOps.director.label') }}</h2>
          <p class="mt-1 text-xl font-semibold text-highlighted">{{ day.director?.name ?? $t('flightOps.none') }}</p>
          <p v-if="day.isDirector && day.running" class="mt-1 text-sm text-success">{{ $t('flightOps.director.you') }}</p>
          <UButton
            v-else-if="day.operable && day.running" class="mt-3" color="neutral" variant="outline" icon="i-lucide-user-check" :label="$t('flightOps.director.takeOver')"
            :loading="busy" data-flight-take-over @click="takeOver"
          />
        </section>

        <!-- the flight instructors: the one checklists are assigned to and a second one -->
        <section class="rounded-xl border border-default bg-default p-4" data-flight-instructor>
          <h2 class="text-sm font-medium text-muted">{{ $t('flightOps.instructor.label') }}</h2>
          <p class="mt-1 text-xl font-semibold text-highlighted" data-flight-instructor-value>{{ day.instructor?.name ?? $t('flightOps.none') }}</p>
          <p v-if="day.secondInstructor" class="mt-1 text-sm" data-flight-second-instructor>
            <span class="text-muted">{{ $t('flightOps.instructor.second') }}:</span> {{ day.secondInstructor.name }}
          </p>
          <template v-if="day.isDirector && day.running">
            <UButton
              v-if="day.instructors.length || day.instructor" class="mt-3" color="neutral" variant="outline" icon="i-lucide-graduation-cap"
              :label="$t(day.instructor ? 'flightOps.instructor.change' : 'flightOps.instructor.set')" data-flight-instructor-edit @click="instructorsOpen = true"
            />
            <p v-else class="mt-2 text-sm text-muted">{{ $t('flightOps.instructor.noneToChoose') }}</p>
          </template>
        </section>

        <!-- the operating direction -->
        <section class="rounded-xl border border-default bg-default p-4" data-flight-direction>
          <h2 class="text-sm font-medium text-muted">{{ $t('flightOps.direction.label') }}</h2>
          <p class="mt-1 text-xl font-semibold text-highlighted" data-flight-direction-value>{{ day.direction ?? $t('flightOps.none') }}</p>
          <p v-if="day.winchDirection" class="mt-1 text-sm text-muted" data-flight-winch-direction>
            {{ $t('flightOps.direction.winch', { direction: day.winchDirection }) }}
          </p>
          <div v-if="day.isDirector && day.running" class="mt-3 flex flex-wrap gap-2">
            <UButton
              v-for="direction in day.directions.filter(item => item.id !== day!.directionId)" :key="direction.id" color="neutral" variant="outline"
              icon="i-lucide-compass" :label="$t('flightOps.direction.set', { direction: direction.name })" :loading="busy" :data-set-direction="direction.name"
              @click="setDirection(direction.id)"
            />
          </div>
          <ul v-if="ropes.length" class="mt-3 space-y-0.5 text-sm" data-flight-ropes>
            <li v-for="rope in ropes" :key="rope.ropeId">{{ ropeLabel(rope.name, rope.position) }}</li>
          </ul>
        </section>
      </div>

      <!-- the releases of sectors -->
      <section v-if="day.running || day.exists" class="rounded-xl border border-default bg-default p-4" data-flight-releases>
        <div class="flex flex-wrap items-center justify-between gap-2">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('flightOps.release.open') }}</h2>
          <UButton
            v-if="day.isDirector && day.running" icon="i-lucide-plus" :label="$t('flightOps.release.add')" :disabled="!day.sectors.length"
            data-flight-release-add @click="releaseOpen = true"
          />
        </div>
        <p v-if="day.isDirector && day.running && !day.sectors.length" class="mt-2 text-sm text-warning">{{ $t('flightOps.release.noSectors') }}</p>
        <p v-if="!day.openReleases.length" class="mt-2 text-sm text-muted">{{ $t('flightOps.release.none') }}</p>
        <ul v-else class="mt-3 divide-y divide-default rounded-lg border border-default">
          <li v-for="release in day.openReleases" :key="release.grantId" class="flex flex-wrap items-center gap-3 p-3" :data-flight-release="release.sector">
            <div class="min-w-48 flex-1">
              <p class="font-semibold text-highlighted">{{ release.sector }} · {{ formatAltitude(release.lower) }} – {{ formatAltitude(release.upper) }}</p>
              <p class="text-sm text-muted">{{ $t('flightOps.release.since', { time: formatTime(release.since), contact: release.contact ?? $t('flightOps.none') }) }}</p>
            </div>
            <UButton
              v-if="day.isDirector && day.running" color="warning" variant="outline" icon="i-lucide-undo-2" :label="$t('flightOps.withdraw.button')"
              data-flight-withdraw @click="withdrawing = release; withdrawOpen = true"
            />
          </li>
        </ul>
      </section>

      <!-- contacts and documents for who runs the operations -->
      <div v-if="day.contacts?.length || day.documents?.length" class="grid gap-4 md:grid-cols-2">
        <section v-if="day.contacts?.length" class="rounded-xl border border-default bg-default p-4" data-flight-contacts>
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('flightOps.contacts') }}</h2>
          <ul class="mt-3 space-y-2">
            <li v-for="contact in sortedContacts" :key="contact.id" class="flex items-start gap-2" :data-flight-contact="contact.name">
              <UIcon :name="contact.kind === 'EMERGENCY' ? 'i-lucide-siren' : 'i-lucide-phone'" class="mt-0.5 size-5 shrink-0" :class="contact.kind === 'EMERGENCY' ? 'text-error' : 'text-muted'" />
              <div>
                <p class="font-medium text-highlighted">{{ contact.name }}</p>
                <a v-if="contact.phone" :href="`tel:${contact.phone.replace(/[^0-9+]/g, '')}`" class="text-primary underline-offset-2 hover:underline">{{ contact.phone }}</a>
                <p v-if="contact.note" class="text-sm text-muted">{{ contact.note }}</p>
              </div>
            </li>
          </ul>
        </section>
        <section v-if="day.documents?.length" class="rounded-xl border border-default bg-default p-4" data-flight-documents>
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('flightOps.documents') }}</h2>
          <ul class="mt-3 space-y-1">
            <li v-for="document_ in day.documents" :key="document_.id">
              <UButton color="neutral" variant="link" icon="i-lucide-file-down" :label="document_.title" class="px-0" :data-flight-document="document_.title" @click="downloadDocument(document_)" />
            </li>
          </ul>
        </section>
      </div>

      <!-- the course of the day -->
      <section v-if="day.events.length" class="space-y-3">
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('flightOps.events.title') }}</h2>
        <FlightOpsEvents :day="day" @correct="event => { correcting = event; correctionOpen = true }" />
      </section>

      <div v-if="day.isDirector && day.running" class="flex justify-end">
        <ConfirmationDialog
          variant="solid" color="error" icon="i-lucide-plane-landing" :loading="busy" :button-label="$t('flightOps.end.button')" button-class="" :tooltip="$t('flightOps.end.button')"
          :modal-title="day.openReleases.length ? $t('flightOps.end.confirmWithReleases', day.openReleases.length) : $t('flightOps.end.confirm')"
          :confirm-label="$t('flightOps.end.button')" :abort-label="$t('common.cancel')" :on-confirm="end"
        />
      </div>
    </div>

    <FlightOpsInstructorsForm v-if="day" v-model:open="instructorsOpen" :day="day" @saved="show" />
    <FlightOpsReleaseForm v-if="day" v-model:open="releaseOpen" :day="day" @saved="show" />
    <FlightOpsWithdrawForm v-if="day" v-model:open="withdrawOpen" :day="day" :release="withdrawing" @saved="show" />
    <FlightOpsCorrectionForm v-if="day" v-model:open="correctionOpen" :day="day" :event="correcting" @saved="show" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { FlightOpsDay, FlightOpsEvent, OpenRelease } from '~/types/flight-operations'
import { NO_SELECTION } from '~/composables/useMaintenance'

/**
 * The flight operations of a day ("Flugbetrieb"): flight directors and operations administrators start them, take
 * over, set the flight instructors and the direction, enter the releases of sectors and end them; every member reads them (also earlier days with
 * `?date=`, linked from the logbook). Several devices follow each other through the live channel.
 */
definePageMeta({
  help: 'operations/flight-operations',
  modules: ['CHECKLISTS', 'WINCH'],
  middleware: ['authenticated']
})

const { t, locale } = useI18n()
const route = useRoute()
const toast = useToast()
const { formatAltitude, formatTime, protocolPath } = useFlightOps()
const { downloadDocument } = useOperationsDocuments()
const { formatDay } = useMaintenance()

const day = ref<FlightOpsDay | null>(null)
const errorMessage = ref<string | null>(null)
const busy = ref(false)
const downloading = ref(false)
const startDirection = ref<string>(NO_SELECTION)
const startInstructor = ref<string>(NO_SELECTION)
const instructorsOpen = ref(false)
const releaseOpen = ref(false)
const withdrawOpen = ref(false)
const withdrawing = ref<OpenRelease | null>(null)
const correctionOpen = ref(false)
const correcting = ref<FlightOpsEvent | null>(null)

const requested = computed(() => typeof route.query.date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(route.query.date) ? route.query.date : null)
const path = computed(() => requested.value ? `/operations/flight/days/${requested.value}` : '/operations/flight/today')

const description = computed(() => day.value ? formatDay(day.value.date) : undefined)
const directionItems = computed(() => [
  { label: t('flightOps.direction.later'), value: NO_SELECTION },
  ...(day.value?.directions ?? []).map(direction => ({ label: direction.name, value: direction.id }))
])
const instructorItems = computed(() => [
  { label: t('flightOps.direction.later'), value: NO_SELECTION },
  ...(day.value?.instructors ?? []).map(person => ({ label: person.name ?? t('common.unknownUser'), value: person.id! }))
])
const ropes = computed(() => (day.value?.ropes ?? []).filter(rope => rope.position))
const sortedContacts = computed(() => [...(day.value?.contacts ?? [])].sort((a, b) => (a.kind === 'EMERGENCY' ? 0 : 1) - (b.kind === 'EMERGENCY' ? 0 : 1)))

const ropeLabel = (name: string, position: string | null) => position ? t('flightOps.rope', { position, name }) : name

const show = (value: FlightOpsDay) => {
  day.value = value
}

const load = async () => {
  const { data, error } = await useAPI<FlightOpsDay>(path.value, { method: 'GET' })
  if (error.value || !data.value) {
    errorMessage.value = t(error.value?.statusCode === 404 ? 'flightOps.noDay' : 'flightOps.loadError')
    return
  }
  errorMessage.value = null
  day.value = data.value
}

const send = async (action: string, body: Record<string, unknown> = {}) => {
  busy.value = true
  const { data, error } = await useAPI<FlightOpsDay>(`/operations/flight/today/${action}`, { method: 'POST', body })
  busy.value = false
  if (error.value || !data.value) {
    toast.add({ title: t(error.value?.statusCode === 409 ? 'flightOps.conflict' : 'flightOps.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    await load()
    return
  }
  day.value = data.value
}

const start = () => send('start', {
  directionId: startDirection.value === NO_SELECTION ? null : startDirection.value,
  instructorId: startInstructor.value === NO_SELECTION ? null : startInstructor.value
})
const takeOver = () => send('take-over')
const setDirection = (directionId: string) => send('direction', { directionId })
const end = () => send('end')

const downloadProtocol = async () => {
  if (!day.value) {
    return
  }
  downloading.value = true
  const { data, error } = await useAPI<Blob>(protocolPath(day.value.date), { method: 'GET', responseType: 'blob' })
  downloading.value = false
  if (error.value || !(data.value instanceof Blob)) {
    toast.add({ title: t('flightOps.protocolError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  const url = window.URL.createObjectURL(data.value)
  const link = document.createElement('a')
  link.href = url
  link.download = `${t('flightOps.fileName')}-${day.value.date}.pdf`
  link.click()
  window.URL.revokeObjectURL(url)
}

let pending: ReturnType<typeof setTimeout> | undefined
const loadSoon = () => {
  clearTimeout(pending)
  pending = setTimeout(load, 300)
}
const { open } = useLiveChannel('/operations/flight/stream', {
  refresh: loadSoon,
  onSignal: (name) => {
    if (name === 'changed') loadSoon()
  }
})
onBeforeUnmount(() => clearTimeout(pending))

watch(path, load)
watch(locale, load)
onMounted(async () => {
  await load()
  open()
})
</script>
