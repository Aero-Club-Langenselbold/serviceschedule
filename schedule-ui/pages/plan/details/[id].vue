<template>
  <AppPage :title="$t('plan.details')" :description="plan?.name" :error-message="errorMessage" :success-message="successMessage">
    <template v-if="!plan?.closed" #actions>
      <UPopover>
        <UButton color="neutral" variant="outline" icon="i-lucide-calendar-plus">
          {{ selectedDate ? df.format(selectedDate.toDate(getLocalTimeZone())) : t('plan.addDate') }}
        </UButton>
        <template #content>
          <UCalendar v-model="selectedDate" @update:modelValue="addDate" :is-date-unavailable="isDateUnavailable" class="p-2" />
        </template>
      </UPopover>
    </template>

    <UAlert v-if="plan?.closed" color="neutral" variant="subtle" icon="i-lucide-lock" :description="$t('plan.closedHint')" class="mb-4" data-plan-closed />

    <Spinner v-if="loading" />

    <p v-else-if="!dates.length" class="rounded-xl border border-dashed border-accented p-8 text-center text-muted">
      {{ $t('common.empty') }}
    </p>

    <ul v-else class="space-y-4 pb-20">
      <li
        v-for="(date, dateIndex) in dates"
        :key="date.day"
        class="rounded-xl border p-4"
        :class="comments[date.day]?.trim() ? 'border-warning/40 bg-warning/10' : 'border-default bg-default'"
      >
        <div class="mb-3 flex items-center justify-between gap-3">
          <h2 class="font-semibold text-highlighted">{{ date.localeString }}</h2>
          <UButton color="error" variant="ghost" icon="i-lucide-trash" :aria-label="$t('common.delete')" @click="removeDate(dateIndex)" />
        </div>
        <div class="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          <fieldset v-for="(service, serviceIndex) in services" :key="service.id" class="rounded-lg bg-muted p-3">
            <legend class="float-left mb-2 w-full text-sm font-medium text-highlighted">{{ service.servicename }}</legend>
            <div class="clear-both grid grid-cols-3 gap-2">
              <UFormField :label="$t('plan.assignees')" :ui="{ label: 'text-xs' }">
                <UInput type="number" min="0" v-model="values[dateIndex][serviceIndex].mandatoryAssignees" class="w-full" />
              </UFormField>
              <UFormField :label="$t('service.startTime')" :ui="{ label: 'text-xs' }">
                <UInput type="time" v-model="values[dateIndex][serviceIndex].startTime" class="w-full" />
              </UFormField>
              <UFormField :label="$t('service.endTime')" :ui="{ label: 'text-xs' }">
                <UInput type="time" v-model="values[dateIndex][serviceIndex].endTime" class="w-full" />
              </UFormField>
            </div>
          </fieldset>
        </div>
        <UFormField :label="$t('plan.dayComment.label')" :help="$t('plan.dayComment.detailsHint')" class="mt-3">
          <UTextarea
            v-model="comments[date.day]"
            :rows="1"
            autoresize
            :maxlength="DAY_COMMENT_MAX_LENGTH"
            :placeholder="$t('plan.dayComment.placeholder')"
            class="w-full"
            :data-day-comment-input="date.day"
          />
        </UFormField>
      </li>
    </ul>

    <!-- Move with the page, so going back or saving never needs scrolling back up. -->
    <UButton
      to="/plan/list"
      icon="i-lucide-arrow-left"
      color="neutral"
      variant="outline"
      size="xl"
      :aria-label="$t('plan.backToList')"
      class="fixed bottom-4 left-4 z-40 bg-default shadow-lg sm:bottom-6 sm:left-6"
    >
      <span class="hidden sm:inline">{{ $t('plan.backToList') }}</span>
    </UButton>
    <UButton
      v-if="!plan?.closed"
      icon="i-lucide-save"
      size="xl"
      :loading="isSaving"
      :disabled="loading"
      class="fixed right-4 bottom-4 z-40 shadow-lg sm:right-6 sm:bottom-6"
      @click="saveDetails"
    >
      {{ $t('plan.save') }}
    </UButton>
  </AppPage>
</template>

<script lang="ts" setup>
import type { DateValue } from '@internationalized/date'
import { CalendarDate, DateFormatter, getLocalTimeZone } from '@internationalized/date'
import type { Holiday } from '~/types/holiday'
import type { DayComment, Plan } from '~/types/plan'
import type { Service } from '~/types/service'
import type { ServiceDate } from '~/types/serviceDate'

const route = useRoute()
const id = route.params.id
const { t, locale } = useI18n()
const df = new DateFormatter(t('app.dateLocale'), {
  dateStyle: 'medium'
})
const loading = ref(true)

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const isSaving = ref<boolean>(false)
const toast = useToast()
const selectedDate = shallowRef<CalendarDate | DateValue | undefined>(undefined)

const services = ref<any[]>([])
interface DateEntry {
  localeString: string
  day: string // yyyy-MM-dd
}

const dates = ref<DateEntry[]>([])
const values = ref<{ id: string, mandatoryAssignees: number, startTime: string, endTime: string }[][]>([])
const plan = ref<any>({})

// Comments of schedule administrators on single days (GET/PUT /plan/{id}/day-comments), by ISO day: edited per date,
// saved with the dates. The PDF prints them below the date and highlights the row.
const DAY_COMMENT_MAX_LENGTH = 500
const comments = ref<Record<string, string>>({})
const savedComments = ref<Record<string, string>>({})
const dateEntry = (day: string): DateEntry => ({
  localeString: formatDay(day, locale.value, { weekday: 'short', month: '2-digit', day: '2-digit', year: 'numeric' }),
  day
})

const applyComments = (list: DayComment[] | null | undefined) => {
  savedComments.value = Object.fromEntries((list ?? []).map(comment => [comment.date, comment.comment]))
  comments.value = { ...savedComments.value }
}

const isDateUnavailable = (date: DateValue) => dates.value.some(entry => entry.day === date.toString())

const fetchData = async () => {
  errorMessage.value = null
  successMessage.value = null
  loading.value = true

  values.value = []
  dates.value = []

  try {
    // fetch the plan details and all services
    const { data: planData, error: planError } = await useAPI<Plan>(`/plan/fetch/` + id, { method: 'GET' })
    const { data: servicesData, error: servicesError } = await useAPI<Service[]>(`/service/list`, { method: 'GET' })

    if (planError.value || servicesError.value) {
      errorMessage.value = 'An error occurred while fetching the data.'
      return
    }

    const { data: commentData } = await useAPI<DayComment[]>(`/plan/${id}/day-comments`, { method: 'GET' })
    applyComments(commentData.value)

    // if database entries exist load those
    if (planData.value && planData.value.serviceDates.length > 0) {
      buildTableData(planData, servicesData, true)
    } else {
      buildTableData(planData, servicesData, false)
    }
  } catch (err) {
    errorMessage.value = 'An error occurred while fetching the data.'
  } finally {
    loading.value = false
  }
}

const buildTableData = (planData: any, servicesData: any, fromDataBase: boolean) => {
  plan.value = planData.value
  services.value = servicesData.value

  if (fromDataBase) {
    createPageFromDB()
  } else {
    createNewPage()
  }
}

function createPageFromDB() {
  plan.value.serviceDates.sort((a: ServiceDate, b: ServiceDate) => a.date.localeCompare(b.date))

  plan.value.serviceDates.forEach((entry: any) => {
      if (!dates.value.some(date => date.day === entry.date)) {
        dates.value.push(dateEntry(entry.date))
      }
    })
    values.value = dates.value.map(date =>
      services.value.map(service => {
        const entry = plan.value.serviceDates.find((e: any) =>
          e.date === date.day && e.service.id === service.id
        )
        return entry ? {
          id: entry.id,
          mandatoryAssignees: entry.mandatoryAssignees,
          startTime: entry.startTime,
          endTime: entry.endTime
        } : {
          id: null,
          mandatoryAssignees: 0,
          startTime: '',
          endTime: ''
        }
      })
    )
}

const createNewPage = async () => {
  // consider holidays
  const { data: holidayData } = await useAPI<Holiday[]>('/settings/holidays/' + id, { method: 'GET' })
  const holidays = new Set<string>((holidayData.value ?? []) as any)

  // every Saturday, Sunday and holiday of the plan, its last day included
  daysBetween(plan.value.dateFrom, plan.value.dateUntil)
    .filter(day => weekdayOf(day) === 6 || weekdayOf(day) === 0 || holidays.has(day))
    .forEach(day => dates.value.push(dateEntry(day)))

  values.value = dates.value.map(date => services.value.map(service => {
    const s = getSettings(service, date.day)
      return s ? {
        id: '',
        mandatoryAssignees: s.mandatoryAssignees,
        startTime: s.startTime,
        endTime: s.endTime
      } : {
        id: '',
        mandatoryAssignees: 0,
        startTime: '',
        endTime: ''
      }
    })
  )
}

// Only weekend days and public holidays are listed.
const getSettings = (service: any, day: string) => {
  const weekday = weekdayOf(day)
  const dayType = weekday === 6 ? 'saturdays' : weekday === 0 ? 'sundays' : 'publicHolidays'
  return settingFor(service.settings, dayToUtc(day), dayType)
}

const addDate = () => {
  if (selectedDate.value) {
    const newDate = dateEntry(selectedDate.value.toString())

    // Check if the date already exists
    if (!dates.value.some(date => date.day === newDate.day)) {
      dates.value.push(newDate)
      dates.value.sort((a, b) => a.day.localeCompare(b.day))

      // Initialize values for the new date
      const newValues = services.value.map(service => ({
        id: '',
        mandatoryAssignees: 0,
        startTime: service.settings.startTime || '',
        endTime: service.settings.endTime || ''
      }))
      values.value.splice(dates.value.findIndex(date => date.day === newDate.day), 0, newValues)
    }

    selectedDate.value = undefined
  }
}

const removeDate = (index: number) => {
  dates.value.splice(index, 1)
  values.value.splice(index, 1)
}

const saveDetails = async () => {
  isSaving.value = true
  try {
    const payload = dates.value.flatMap((date, dateIndex) =>
      services.value.map((service, serviceIndex) => {
        const { id, mandatoryAssignees, startTime, endTime } = values.value[dateIndex][serviceIndex]
        if (mandatoryAssignees > 0) {
          return {
            id: id,
            date: date.day,
            service: {
              id: service.id
            },
            mandatoryAssignees,
            startTime,
            endTime
          }
        }
        return null
      }).filter(entry => entry !== null)
    )

    const { error } = await useAPI(`/plan/serviceDates/save/` + plan.value.id, { method: 'POST', body: JSON.stringify(payload) })

    // A toast, the messages at the top of the page are out of sight after scrolling down to the button.
    if (error.value) {
      toast.add({ title: t('plan.saveError'), icon: 'i-lucide-circle-alert', color: 'error' })
      return
    }
    if (!await saveComments()) {
      toast.add({ title: t('plan.dayComment.error'), icon: 'i-lucide-circle-alert', color: 'error' })
      return
    }
    toast.add({ title: t('plan.saveSuccess'), icon: 'i-lucide-circle-check', color: 'success' })
  } catch (err) {
    toast.add({ title: t('plan.saveException'), icon: 'i-lucide-circle-alert', color: 'error' })
  } finally {
    isSaving.value = false
  }
}

// Sends the comments that changed; a removed date loses its comment. False when one could not be saved.
const saveComments = async () => {
  const days = new Set(dates.value.map(date => date.day))
  const changes = new Map<string, string>()
  days.forEach(day => {
    const text = (comments.value[day] ?? '').trim()
    if (text !== (savedComments.value[day] ?? '')) {
      changes.set(day, text)
    }
  })
  Object.keys(savedComments.value).filter(day => !days.has(day)).forEach(day => changes.set(day, ''))

  let ok = true
  for (const [day, text] of changes) {
    const { data: saved, error } = await useAPI<DayComment[]>(`/plan/${id}/day-comments/${day}`, { method: 'PUT', body: { comment: text } })
    if (error.value) {
      ok = false
      continue
    }
    savedComments.value = Object.fromEntries((saved.value ?? []).map(comment => [comment.date, comment.comment]))
    // keeps what is still being typed elsewhere, shows the stored text of this day
    comments.value = { ...comments.value, [day]: savedComments.value[day] ?? '' }
  }
  return ok
}

onMounted(() => {
  fetchData()
})


definePageMeta({
    help: 'schedules/create#details',
    modules: ['SCHEDULE'],
    middleware: ['authenticated', 'schedule-admin']
})
</script>
