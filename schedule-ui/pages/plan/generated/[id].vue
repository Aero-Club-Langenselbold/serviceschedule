<template>
  <AppPage :title="$t('plan.generatedDetailsInfo')" back="/plan/list" :back-label="$t('plan.backToList')" :error-message="errorMessage" :success-message="successMessage">
    <Spinner v-if="loading" />

    <div v-else class="space-y-4">
      <DataTable
        ref="table"
        v-model:pagination="pagination"
        :data="data"
        :columns="columns"
        loading-color="primary"
        loading-animation="carousel"
        :pagination-options="{ getPaginationRowModel: getPaginationRowModel(), autoResetPageIndex: false }"
        :meta="tableMeta"
      />

      <div class="flex justify-center">
        <!-- bound to the state: saving an entry changes the data, the page stays (TanStack would reset it otherwise) -->
        <UPagination
          v-model:page="currentPage"
          :sibling-count="1"
          :items-per-page="pagination.pageSize"
          :total="data?.length ?? 0"
        />
      </div>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import { getPaginationRowModel } from '@tanstack/vue-table'
import type { ParticipantAvailability } from '~/types/participantAvailability'
import type { DayComment, Plan } from '~/types/plan'
import type { PlanEntry } from '~/types/planEntry'
const route = useRoute()
const { t, locale } = useI18n()

const userStore = useUserStore()
const { user } = storeToRefs(userStore)

const UButton = resolveComponent('UButton')
const UIcon = resolveComponent('UIcon')
const UInput = resolveComponent('UInput')
const USelect = resolveComponent('USelect')
const UTextarea = resolveComponent('UTextarea')

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)

const id = route.params.id
const loading = ref<boolean>(true)

const data = ref<PlanTableEntryRow[] | undefined>([])
const editingState = reactive<{ [key: string]: any }>({})
const availabilityData = ref<ParticipantAvailability[]>([])

const table = useTemplateRef('table')

// Comments of schedule administrators on single days (GET/PUT /plan/{id}/day-comments), by ISO day. The PDF prints
// them below the date and highlights the row; the table does the same.
const DAY_COMMENT_MAX_LENGTH = 500
const dayComments = ref<Record<string, string>>({})
const commentEditing = reactive<Record<string, { text: string, saving: boolean }>>({})
const dayKey = (date: Date | string) => new Date(date).toISOString().slice(0, 10)

const tableMeta = {
  class: {
    tr: (row: { original: PlanTableEntryRow }) => dayComments.value[dayKey(row.original.date)] ? 'bg-warning/10' : ''
  }
}

const applyDayComments = (comments: DayComment[] | null | undefined) => {
  dayComments.value = Object.fromEntries((comments ?? []).map(comment => [comment.date, comment.comment]))
}

const saveDayComment = async (key: string) => {
  const editing = commentEditing[key]
  if (!editing) {
    return
  }
  editing.saving = true
  errorMessage.value = null
  successMessage.value = null
  const text = editing.text.trim()
  const { data: saved, error } = await useAPI<DayComment[]>(`/plan/${id}/day-comments/${key}`, { method: 'PUT', body: { comment: text } })
  editing.saving = false
  if (error.value) {
    errorMessage.value = t('plan.dayComment.error')
    return
  }
  applyDayComments(saved.value)
  successMessage.value = t(text ? 'plan.dayComment.saved' : 'plan.dayComment.removed')
  delete commentEditing[key]
}

type PlanTableEntryRow = {
  date: Date,
  service: {
    id: string,
    entryIds: string[],    // all plan entry ids associated with this date
    servicename: string,
    startTime: Date | undefined,
    endTime: Date | undefined,
    participants: {   // all participants associated with this service and date
      id: string,
      firstname: string,
      lastname: string,
      fullname: string,
      removed?: boolean,         // the participant was removed, only the name is left
      participantName?: string | null
    }[]
  }[]
}

// Entries of removed participants have no participant but keep the name; they get a sentinel id so the cell editor
// keeps them selectable and saving keeps them as they are.
const REMOVED_PREFIX = 'removed:'
const toCellParticipant = (entry: PlanEntry) => entry.participant
  ? {
      id: entry.participant.id,
      firstname: entry.participant.firstname,
      lastname: entry.participant.lastname,
      fullname: entry.participant.lastname + ', ' + entry.participant.firstname
    }
  : {
      id: REMOVED_PREFIX + entry.id,
      firstname: '',
      lastname: '',
      fullname: entry.participantName ?? t('common.unknownUser'),
      removed: true,
      participantName: entry.participantName ?? null
    }

const columns = computed<TableColumn<PlanTableEntryRow>[]>(() => [
  {
    accessorKey: 'date',
    header: t('plan.date'),
    meta: { cardTitle: true, class: { td: 'font-medium text-highlighted whitespace-nowrap align-top' } },
    cell: ({ row }: { row: { getValue: (key: string) => any } }) => {
      const date = new Date(row.getValue('date')).toLocaleString(locale.value, {
        weekday: 'short',
        day: '2-digit',
        month: '2-digit',
        year: 'numeric'
      })
      const key = dayKey(row.getValue('date'))
      const comment = dayComments.value[key]
      const editing = commentEditing[key]

      if (editing) {
        return h('div', { class: 'flex min-w-56 flex-col gap-2 whitespace-normal' }, [
          h('span', date),
          h(UTextarea, {
            modelValue: editing.text,
            'onUpdate:modelValue': (value: string) => { editing.text = value },
            rows: 2,
            autoresize: true,
            maxlength: DAY_COMMENT_MAX_LENGTH,
            autofocus: true,
            class: 'w-full font-normal',
            placeholder: t('plan.dayComment.placeholder'),
            'aria-label': t('plan.dayComment.label')
          }),
          h('p', { class: 'text-xs font-normal text-muted' }, t('plan.dayComment.hint')),
          h('div', { class: 'flex justify-end gap-2' }, [
            h(UButton, {
              'aria-label': t('common.cancel'),
              color: 'neutral',
              variant: 'outline',
              icon: 'i-lucide-x',
              size: 'sm',
              onClick: () => { delete commentEditing[key] }
            }),
            h(UButton, {
              'aria-label': t('plan.dayComment.save'),
              icon: 'i-lucide-save',
              size: 'sm',
              loading: editing.saving,
              onClick: () => saveDayComment(key)
            })
          ])
        ])
      }

      return h('div', { class: 'flex items-start justify-between gap-2' }, [
        h('div', { class: 'min-w-0' }, [
          h('span', date),
          comment
            ? h('p', { class: 'mt-1 flex max-w-64 items-start gap-1 whitespace-pre-line text-sm font-normal text-default', 'data-day-comment': key }, [
                h(UIcon, { name: 'i-lucide-message-square-text', class: 'mt-0.5 size-4 shrink-0 text-warning' }),
                h('span', comment)
              ])
            : null
        ]),
        userStore.canManageSchedule
          ? h(UButton, {
              color: 'neutral',
              variant: 'ghost',
              icon: comment ? 'i-lucide-message-square-text' : 'i-lucide-message-square-plus',
              'aria-label': t(comment ? 'plan.dayComment.edit' : 'plan.dayComment.add'),
              title: t(comment ? 'plan.dayComment.edit' : 'plan.dayComment.add'),
              size: 'sm',
              onClick: () => { commentEditing[key] = { text: comment ?? '', saving: false } }
            })
          : null
      ])
    }
  },
  ...(data.value?.[0]?.service ?? []).map((service, index) => ({
    accessorKey: `service[${index}].servicename`,
    header: service.servicename,
    meta: { class: { td: 'align-top' } },
    cell: ({ row }: { row: { getValue: (key: string) => any; original: PlanTableEntryRow } }) => {
      const service = row.original.service[index]
      const cellIndex = service.id + "_" + row.getValue('date')
      const participants = service.participants
      const editButton = h(UButton, {
        color: 'neutral',
        variant: 'outline',
        icon: 'i-lucide-pencil',
        'aria-label': t('common.edit'),
        size: 'sm',
        onClick: () => startEdit()
      })
      const abortButton = h(UButton, {
        'aria-label': t('common.cancel'),
        color: 'neutral',
        variant: 'outline',
        icon: 'i-lucide-x',
        size: 'sm',
        onClick: () => editingState[cellIndex].editing = false
      })
      const saveButton = h(UButton, {
        'aria-label': t('common.save'),
        icon: 'i-lucide-save',
        size: 'sm',
        onClick: () => saveEntry()
      })
      const startTime = new Date(service.startTime ?? '').toLocaleString(locale.value, {
        hour: '2-digit',
        minute: '2-digit'
      })
      const endTime = new Date(service.endTime ?? '').toLocaleString(locale.value, {
        hour: '2-digit',
        minute: '2-digit'
      })
      const hours = service.startTime === undefined && service.endTime === undefined ? '' : startTime + ' - ' + endTime
      const startTimeInput = h(UInput, {
        modelValue: startTime,
        type: 'time',
        'onUpdate:modelValue': (value: string) => {
          editingState[cellIndex].startTime = value
        }
      })
      const endTimeInput = h(UInput, {
        modelValue: endTime,
        type: 'time',
        'onUpdate:modelValue': (value: string) => {
          editingState[cellIndex].endTime = value
        }
      })

      const allParticipants = Array.from(
        new Map(
          availabilityData.value?.filter(availability => availability.participant.participantServices?.some(s => s.service.id === service.id))
            .map(availability => [availability.participant.id, availability.participant])
        ).values()
      )

      const removedParticipants = participants.filter(participant => participant.removed)
      const selectableParticipants = [...removedParticipants, ...allParticipants]

      const startEdit = async () => {
        editingState[cellIndex] = {}
        editingState[cellIndex].editing = true
        editingState[cellIndex].startTime = startTime
        editingState[cellIndex].endTime = endTime
        editingState[cellIndex].elements = []

        participants.forEach(participant => {
          const select = h(USelect, {
            defaultValue: participant.id,
            items: selectableParticipants,
            labelKey: 'fullname',
            valueKey: 'id',
            class: 'w-full',
            'onUpdate:modelValue': (selectedId: string) => {
              participantFields.value.selectedId = selectedId
            }
          })

          const participantFields = ref({
            select: select,
            selectedId: participant.id
          })
          editingState[cellIndex].elements.push(participantFields.value)
        })
      }

      const addParticipant = async () => {
        const select = h(USelect, {
            items: selectableParticipants,
            labelKey: 'fullname',
            valueKey: 'id',
            class: 'w-full',
            'onUpdate:modelValue': (selectedId: string) => {
              participantFields.value.selectedId = selectedId
            }
          })

          const participantFields = ref({
            select: select,
            selectedId: ''
          })
          editingState[cellIndex].elements.push(participantFields.value)
      }

      const saveEntry = async () => {
        const planEntry = ref<PlanEntry[]>([])
        await editingState[cellIndex].elements.forEach(async (element: { selectedId: string }) => {
          const offset = new Date(row.getValue('date')).getTimezoneOffset() / 60
          planEntry.value.push({
            id: '',
            startTime: new Date(new Date(row.getValue('date')).setHours(
              parseInt(editingState[cellIndex].startTime.split(':')[0]) - offset,
              parseInt(editingState[cellIndex].startTime.split(':')[1])
            )),
            endTime: new Date(new Date(row.getValue('date')).setHours(
              parseInt(editingState[cellIndex].endTime.split(':')[0]) - offset,
              parseInt(editingState[cellIndex].endTime.split(':')[1])
            )),
            date: row.original.date,
            // removed participant: no participant, the kept name goes back unchanged
            participantName: removedParticipants.find(participant => participant.id === element.selectedId)?.participantName ?? null,
            participant: element.selectedId.startsWith(REMOVED_PREFIX) ? null : allParticipants.find(participant => participant.id === element.selectedId) || {
              id: '',
              firstname: '',
              lastname: '',
              fullname: '',
              email: '',
              dateOfBirth: new Date(),
              memberStatus: null,
              availabilityOverride: null,
              registrationKey: '',
              participantServices: [],
              services: undefined
            },
            service: {
              id: service.id,
              servicename: service.servicename,
              addAtImport: false,
              minimumAge: DEFAULT_MINIMUM_AGE,
              settings: []
            }
          })
        })

        const { data: entryData, error: entryError } = await useAPI<PlanEntry[]>(`/plan/updatePlanEntry/` + id, { method: 'POST', body: JSON.stringify(planEntry.value) })

        if (entryError?.value?.message === 'error') {
          errorMessage.value = 'An error occurred while saving the data.'
          return
        }

        if(entryData.value && entryData.value.length > 0) {
          successMessage.value = t('plan.saveSuccess')
          row.original.service[index].startTime = entryData.value[0].startTime
          row.original.service[index].endTime = entryData.value[0].endTime
          row.original.service[index].entryIds = entryData.value.map(entry => entry.id)
          row.original.service[index].participants = entryData.value.map(toCellParticipant)
        }

        editingState[cellIndex].editing = false
      }

      const removeEntry = async () => {
        editingState[cellIndex].elements.pop()
      }

      if (!editingState[cellIndex]?.editing) {
        return h('div', { class: 'flex items-start justify-between gap-2' }, [
          h('div', { class: 'min-w-0' }, [
            hours ? h('p', { class: 'mb-1 text-xs text-muted' }, hours) : null,
            ...participants.map(participant => h('p', { class: participant.removed ? 'text-sm text-muted' : 'text-sm' }, participant.fullname))
          ]),
          user.value?.roles.includes('ROLE_ADMIN') ? editButton : null
        ])
      }

      return h('div', { class: 'flex min-w-48 flex-col gap-2' }, [
        h('div', { class: 'flex justify-end gap-2' }, [abortButton, saveButton]),
        h('div', { class: 'grid grid-cols-2 gap-2' }, [startTimeInput, endTimeInput]),
        ...editingState[cellIndex].elements.map((element: any) => element.select),
        h('div', { class: 'flex justify-end gap-2' }, [
          h(UButton, {
            'aria-label': t('common.removeParticipant'),
            color: 'error',
            variant: 'ghost',
            icon: 'i-lucide-user-minus',
            size: 'sm',
            onClick: () => removeEntry()
          }),
          h(UButton, {
            color: 'neutral',
            variant: 'outline',
            icon: 'i-lucide-user-plus',
            'aria-label': t('common.addParticipant'),
            size: 'sm',
            onClick: () => addParticipant()
          })
        ])
      ])
    }
  })) || []
])

const fetchData = async () => {
  errorMessage.value = null
  successMessage.value = null
  loading.value = true

  data.value = []

  try {
    // fetch the plan details and all services
    const { data: planData, error: planError } = await useAPI<Plan>(`/plan/fetch/` + id, { method: 'GET' })

    if (user.value?.roles.includes('ROLE_ADMIN')) {
      const { data: ad, error: availabilityError } = await useAPI<ParticipantAvailability[]>(`/plan/participantAvailability/fetch/` + id, { method: 'GET' })

      if (availabilityError?.value?.message === 'error') {
        errorMessage.value = 'An error occurred while fetching the data.'
        return
      }

      if (ad.value) {
        availabilityData.value = ad.value
      }
    }

    if (planError?.value?.message === 'error') {
      errorMessage.value = 'An error occurred while fetching the data.'
      return
    }

    const { data: commentData } = await useAPI<DayComment[]>(`/plan/${id}/day-comments`, { method: 'GET' })
    applyDayComments(commentData.value)

    if (planData.value?.entries) {
      // Extract unique dates
      const uniqueDates = Array.from(new Set(planData.value.entries.map(entry => new Date(entry.date).toISOString()))).sort((a, b) => new Date(a).getTime() - new Date(b).getTime())

      // Extract unique services
      const uniqueServices = Array.from(new Set(planData.value.entries.map(entry => entry.service.id))).map(serviceId => {
        const service = planData.value?.entries.find(entry => entry.service.id === serviceId)?.service
        return {
          id: service?.id || '',
          servicename: service?.servicename || '',
          startTime: undefined,
          endTime: undefined,
        }
      }).sort((a, b) => a.servicename.localeCompare(b.servicename))

      // Initialize data.value with dates and services
      data.value = uniqueDates.map(date => ({
        date: new Date(date),
        service: uniqueServices.map(service => ({
          ...service,
          entryIds: [],
          participants: []
        })) as PlanTableEntryRow['service']
      }))

      // Populate participants into the corresponding service
      planData.value.entries.forEach(entry => {
        const matchingRow = data.value?.find(row => row.date.getTime() === new Date(entry.date).getTime())
        if (matchingRow) {
          const matchingService = matchingRow.service.find(service => service.id === entry.service.id)
          if (matchingService) {
            matchingService.entryIds.push(entry.id)
            matchingService.startTime = entry.startTime
            matchingService.endTime = entry.endTime
            matchingService.participants.push(toCellParticipant(entry))
          }
        }
      })
    }
  } catch (err) {
    errorMessage.value = 'An error occurred while fetching the data.'
  } finally {
    loading.value = false
  }
}

const pagination = ref({
  pageIndex: 0,
  pageSize: 5
})
const currentPage = computed({
  get: () => pagination.value.pageIndex + 1,
  set: (page: number) => {
    pagination.value = { ...pagination.value, pageIndex: page - 1 }
  }
})

onMounted(() => {
  fetchData()
})

definePageMeta({
  help: 'schedules/plans#published',
  middleware: ['authenticated']
})
</script>