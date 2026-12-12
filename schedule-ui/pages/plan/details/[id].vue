<template>
  <AppPage :title="$t('plan.details')" :description="plan?.name" :error-message="errorMessage" :success-message="successMessage">
    <template #actions>
      <UPopover>
        <UButton color="neutral" variant="outline" icon="i-lucide-calendar-plus">
          {{ selectedDate ? df.format(selectedDate.toDate(getLocalTimeZone())) : t('plan.addDate') }}
        </UButton>
        <template #content>
          <UCalendar v-model="selectedDate" @update:modelValue="addDate" :is-date-unavailable="isDateUnavailable" class="p-2" />
        </template>
      </UPopover>
    </template>

    <Spinner v-if="loading" />

    <p v-else-if="!dates.length" class="rounded-xl border border-dashed border-accented p-8 text-center text-muted">
      {{ $t('common.empty') }}
    </p>

    <ul v-else class="space-y-4 pb-20">
      <li
        v-for="(date, dateIndex) in dates"
        :key="date.originalDate.getTime()"
        class="rounded-xl border p-4"
        :class="comments[dayKey(date.originalDate)]?.trim() ? 'border-warning/40 bg-warning/10' : 'border-default bg-default'"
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
            v-model="comments[dayKey(date.originalDate)]"
            :rows="1"
            autoresize
            :maxlength="DAY_COMMENT_MAX_LENGTH"
            :placeholder="$t('plan.dayComment.placeholder')"
            class="w-full"
            :data-day-comment-input="dayKey(date.originalDate)"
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
  originalDate: Date
}

const dates = ref<DateEntry[]>([])
const values = ref<{ id: string, mandatoryAssignees: number, startTime: string, endTime: string }[][]>([])
const plan = ref<any>({})

// Comments of schedule administrators on single days (GET/PUT /plan/{id}/day-comments), by ISO day: edited per date,
// saved with the dates. The PDF prints them below the date and highlights the row.
const DAY_COMMENT_MAX_LENGTH = 500
const comments = ref<Record<string, string>>({})
const savedComments = ref<Record<string, string>>({})
// The dates of the editor are UTC midnight.
const dayKey = (date: Date) => date.toISOString().slice(0, 10)

const applyComments = (list: DayComment[] | null | undefined) => {
  savedComments.value = Object.fromEntries((list ?? []).map(comment => [comment.date, comment.comment]))
  comments.value = { ...savedComments.value }
}

const isDateUnavailable = (date: DateValue) => {
  return dates.value.some(d =>  {
    const originalDate = new Date(d.originalDate)
    return originalDate.getDate() === date.day && originalDate.getMonth() + 1 === date.month && originalDate.getFullYear() === date.year
  })
}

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
  plan.value.serviceDates.sort((a: ServiceDate, b: ServiceDate) => new Date(a.date).getTime() - new Date(b.date).getTime())

  plan.value.serviceDates.forEach((entry: any) => {
      const existingDate = dates.value.find(date => date.originalDate.getTime() === new Date(entry.date).getTime())
      if (!existingDate) {
        dates.value.push({
          localeString: new Date(entry.date).toLocaleDateString(locale.value, { weekday: 'short', month: '2-digit', day: '2-digit', year: 'numeric' }),
          originalDate: new Date(entry.date)
        })
      }
    })
    values.value = dates.value.map(date =>
      services.value.map(service => {
        const entry = plan.value.serviceDates.find((e: any) =>
          new Date(e.date).getTime() === date.originalDate.getTime() && e.service.id === service.id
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
  const startDate = new Date(plan.value.dateFrom)
  const endDate = new Date(plan.value.dateUntil)
  const currentDate = new Date(Date.UTC(
    startDate.getUTCFullYear(),
    startDate.getUTCMonth(),
    startDate.getUTCDate()
  ))

  // consider holidays
  const { data: holidayData, error: holidayError } = await useAPI<Holiday[]>('/settings/holidays/' + id, { method: 'GET' })

  while (currentDate < endDate) {
    const isHoliday = holidayData.value?.some((holiday: any) => {
      const holidayDate = new Date(holiday)
      return holidayDate.toDateString() === currentDate.toDateString()
    })

    if (currentDate.getUTCDay() === 6 || currentDate.getUTCDay() === 0 || isHoliday) { // Saturday or Sunday or Holiday
      const clonedDate = new Date(currentDate)
      dates.value.push({
        localeString: clonedDate.toLocaleDateString(locale.value, { weekday: 'short', month: '2-digit', day: '2-digit', year: 'numeric' }),
        originalDate: clonedDate
      })
    }
    currentDate.setDate(currentDate.getDate() + 1)
  }

  values.value = dates.value.map(date => services.value.map(service => {
    const s = getSettings(service, date.originalDate.toISOString())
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

// The dates of the editor are UTC midnight; only weekend days and public holidays are listed.
const getSettings = (service: any, date: string) => {
  const currentDate = new Date(date)
  const weekday = currentDate.getUTCDay()
  const dayType = weekday === 6 ? 'saturdays' : weekday === 0 ? 'sundays' : 'publicHolidays'
  return settingFor(service.settings, currentDate, dayType)
}

const addDate = () => {
  if (selectedDate.value) {
    const newDate = {
      localeString: selectedDate.value.toDate(getLocalTimeZone()).toLocaleDateString(locale.value, { weekday: 'short', month: '2-digit', day: '2-digit', year: 'numeric' }),
      originalDate: new Date(Date.UTC(
        selectedDate.value.year,
        selectedDate.value.month - 1,
        selectedDate.value.day
      ))
    }

    // Check if the date already exists
    if (!dates.value.some(date => date.localeString === newDate.localeString)) {
      dates.value.push(newDate)
      dates.value.sort((a, b) => a.originalDate.getTime() - b.originalDate.getTime())

      // Initialize values for the new date
      const newValues = services.value.map(service => ({
        id: '',
        mandatoryAssignees: 0,
        startTime: service.settings.startTime || '',
        endTime: service.settings.endTime || ''
      }))
      values.value.splice(dates.value.findIndex(date => date.localeString === newDate.localeString), 0, newValues)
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
            date: date.originalDate.getFullYear() + "-" + String(date.originalDate.getMonth() + 1).padStart(2, '0') + "-" + String(date.originalDate.getDate()).padStart(2, '0') + 'T00:00:00.000Z',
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
  const days = new Set(dates.value.map(date => dayKey(date.originalDate)))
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
    middleware: ['authenticated', 'schedule-admin']
})
</script>
