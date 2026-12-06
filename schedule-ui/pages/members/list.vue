<template>
  <AppPage :title="$t('participants.list')" :description="$t('participants.scheduleHint')" :error-message="errorMessage" :success-message="successMessage" width="wide">
    <template #actions>
      <UButton
        v-if="canManageWinchTraining" to="/winch-training" icon="i-lucide-graduation-cap" color="neutral" variant="outline"
        :label="$t('nav.members.training')" data-winch-training-link
      />
      <UButton to="/members/import" icon="i-lucide-upload" color="neutral" variant="outline" :label="$t('participants.import')" />
      <UButton to="/members/add" icon="i-lucide-user-plus" :label="$t('nav.members.add')" />
    </template>
    <div class="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center">
      <UInput v-model="filterValue" icon="i-lucide-search" class="w-full sm:max-w-sm" :placeholder="$t('participants.filter')" :aria-label="$t('participants.filter')" @update:model-value="fetchDataDebounced" />
      <!-- members of these statuses are hidden; the choice is kept on the device -->
      <USelectMenu
        v-model="hiddenStatuses" :items="hiddenStatusItems" value-key="value" multiple :search-input="false" icon="i-lucide-eye-off"
        class="w-full sm:w-72" :placeholder="$t('participants.hideStatusPlaceholder')" :aria-label="$t('participants.hideStatus')" data-hide-status
        @update:model-value="onHiddenStatusesChange"
      />
    </div>
    <DataTable :data="listData?.content" :columns="columns" />
    <datalist :id="STATUS_OPTIONS_ID">
      <option v-for="status in memberStatuses" :key="status.name" :value="status.name" />
    </datalist>
    <div class="mt-4 flex justify-center">
      <UPagination v-model:page="page" :sibling-count="1" :items-per-page="pageSize" :total="listData?.totalElements" @update:page="fetchData" />
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { Page } from '~/types/page'
import type { MemberStatus } from '~/types/memberStatus'
import type { DefaultAvailability, Participant } from '~/types/participant'
import type { ParticipantService } from '~/types/participantService'
import type { Service } from '~/types/service'

const { t, locale } = useI18n()
const { canManageWinchTraining } = storeToRefs(useUserStore())
// the registration key is only needed without the Vereinsflieger sign in
const loginOptionsStore = useLoginOptionsStore()
const { vfLogin } = storeToRefs(loginOptionsStore)

await loginOptionsStore.fetchLoginOptions()

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)

const page = ref(1)
const pageSize = ref(20)
const listData = ref<Page<Participant> | null>(null)
const serviceItems = ref<ParticipantService[] | null>([])

const UBadge = resolveComponent('UBadge')
const UButton = resolveComponent('UButton')
const UInput = resolveComponent('UInput')
const UCheckbox = resolveComponent('UCheckbox')
const USelect = resolveComponent('USelect')

// USelect needs non-empty values: the default of the status
const STATUS_DEFAULT = 'DEFAULT'
const STATUS_OPTIONS_ID = 'member-status-options'
const memberStatuses = ref<MemberStatus[]>([])

const statusDefault = (status: string | null | undefined) => statusDefaultAvailability(memberStatuses.value, status)
const answerLabel = (answer: DefaultAvailability) => t(answer === 'AVAILABLE' ? 'participants.available' : 'participants.unavailable')

// statuses whose members are hidden (names as configured or as members have them; NO_STATUS = members without status)
const NO_STATUS = '__none__'
const HIDDEN_STATUSES_KEY = 'members.hiddenStatuses'
const readHiddenStatuses = (): string[] => {
  try {
    const stored = JSON.parse(localStorage.getItem(HIDDEN_STATUSES_KEY) ?? '[]')
    return Array.isArray(stored) ? stored.filter((value): value is string => typeof value === 'string') : []
  } catch {
    return []
  }
}
const hiddenStatuses = ref<string[]>(readHiddenStatuses())
const hiddenStatusItems = computed(() => {
  const items = memberStatuses.value.map(status => ({ label: status.name, value: status.name }))
  // a hidden status nobody has any more stays removable
  hiddenStatuses.value.filter(value => value !== NO_STATUS && !items.some(item => memberStatusKey(item.value) === memberStatusKey(value)))
    .forEach(value => items.push({ label: value, value }))
  return [...items, { label: t('participants.noStatus'), value: NO_STATUS }]
})
const onHiddenStatusesChange = () => {
  localStorage.setItem(HIDDEN_STATUSES_KEY, JSON.stringify(hiddenStatuses.value))
  page.value = 1
  fetchData()
}
const hiddenStatusQuery = () => [
  ...hiddenStatuses.value.filter(value => value !== NO_STATUS).map(value => `&hideStatus=${encodeURIComponent(value)}`),
  hiddenStatuses.value.includes(NO_STATUS) ? '&hideNoStatus=true' : ''
].join('')

const editingState = reactive<{ [key: string]: boolean }>({})
const editedRows = reactive<{ [key: string]: Participant }>({})
const filterValue = ref('')

const toast = useToast()

const showToast = () => {
  toast.add({
    title: t('participants.registrationKeyCopied'),
    duration: 3000
  })
}

function debounce(func: (...args: any[]) => void, wait: number) {
  let timeout: ReturnType<typeof setTimeout>
  return (...args: any[]) => {
    clearTimeout(timeout)
    timeout = setTimeout(() => func(...args), wait)
  }
}

/** Value for `<input type="date">`: the stored timestamp or an already picked `yyyy-mm-dd`. */
const toDateInputValue = (value: Date | string | undefined) => {
  if (!value) return ''
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) return value
  return new Date(value).toLocaleDateString('en-CA')
}

const toggleService = (rowId: string, item: ParticipantService, checked: boolean) => {
  const edited = editedRows[rowId]
  if (!edited) return
  const others = (edited.participantServices ?? []).filter((ps) => ps.service.id !== item.service.id)
  // A new object per row, so the auto assign flag of one participant never changes another one.
  edited.participantServices = checked ? [...others, { participant: null, service: item.service, autoAssign: true }] : others
}

const fetchDataDebounced = debounce(() => {
  fetchData()
}, 500)

const columns = computed<TableColumn<Participant>[]>(() => {
  const baseColumns = [
    {
      accessorKey: 'lastname',
      meta: { label: t('participants.lastname') },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t('participants.lastname'), 'lastname'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        return isEditing.value ?
          h(UInput, {
            modelValue: editedRows[rowId]?.lastname,
            class: 'min-w-32',
            'onUpdate:modelValue': (value: string) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].lastname = value
            }
          }) :
          row.getValue('lastname')
      }
    }, {
      accessorKey: 'firstname',
      meta: { label: t('participants.firstname') },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t('participants.firstname'), 'firstname'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        return isEditing.value ?
          h(UInput, {
            modelValue: editedRows[rowId]?.firstname,
            class: 'min-w-32',
            'onUpdate:modelValue': (value: string) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].firstname = value
            }
          }) :
          row.getValue('firstname')
      }
    }, {
      accessorKey: 'email',
      meta: { label: t('participants.email'), class: { td: 'max-md:break-all' } },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t('participants.email'), 'email'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        return isEditing.value ?
          h(UInput, {
            modelValue: editedRows[rowId]?.email,
            type: 'email',
            class: 'min-w-48',
            'onUpdate:modelValue': (value: string) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].email = value
            }
          }) :
          row.getValue('email')
      }
    }, {
      accessorKey: 'dateOfBirth',
      meta: { label: t('participants.dateOfBirth') },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t('participants.dateOfBirth'), 'dateOfBirth'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        return isEditing.value ?
          h(UInput, {
            modelValue: toDateInputValue(editedRows[rowId]?.dateOfBirth),
            type: 'date',
            class: 'min-w-36',
            'onUpdate:modelValue': (value: Date) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].dateOfBirth = value
            }
          }) :
          new Date(row.getValue('dateOfBirth')).toLocaleString(locale.value, {
            day: '2-digit',
            month: '2-digit',
            year: 'numeric'
          })
      }
    }, {
      accessorKey: 'memberSince',
      meta: { label: t('participants.memberSince') },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t('participants.memberSince'), 'memberSince'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)
        const value = row.getValue('memberSince') as string | null | undefined

        return isEditing.value ?
          h(UInput, {
            modelValue: editedRows[rowId]?.memberSince ?? '',
            type: 'date',
            class: 'min-w-36',
            'onUpdate:modelValue': (value: string) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].memberSince = value || null
            }
          }) :
          (value ? new Date(value).toLocaleDateString(locale.value, { day: '2-digit', month: '2-digit', year: 'numeric' }) : '')
      }
    }, {
      accessorKey: 'memberStatus',
      meta: { label: t('participants.status') },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t('participants.status'), 'memberStatus'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        // free text, the known statuses are suggested (spelled as in Vereinsflieger)
        return isEditing.value ?
          h(UInput, {
            modelValue: editedRows[rowId]?.memberStatus ?? '',
            class: 'min-w-36',
            list: STATUS_OPTIONS_ID,
            placeholder: t('participants.statusPlaceholder'),
            'aria-label': t('participants.status'),
            'data-member-status-input': '',
            'onUpdate:modelValue': (value: string) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].memberStatus = value.trim() || null
            }
          }) :
          (row.original.memberStatus
            ? h(UBadge, { variant: 'subtle', color: 'neutral' }, () => row.original.memberStatus)
            : h('span', { class: 'text-muted' }, t('participants.noStatus')))
      }
    }, {
      accessorKey: 'availabilityOverride',
      meta: { label: t('participants.schedule') },
      header: t('participants.schedule'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        if (isEditing.value) {
          const edited = editedRows[rowId]!
          // the default of the (edited) status, the member may override it
          const items = [
            { value: STATUS_DEFAULT, label: t('participants.statusDefault', { value: answerLabel(statusDefault(edited.memberStatus)) }) },
            { value: 'AVAILABLE', label: t('participants.available') },
            { value: 'UNAVAILABLE', label: t('participants.unavailable') }
          ]
          return h(USelect, {
            modelValue: edited.availabilityOverride ?? STATUS_DEFAULT,
            items,
            class: 'min-w-44',
            'aria-label': t('participants.schedule'),
            'data-availability-override': '',
            'onUpdate:modelValue': (value: string) => {
              edited.availabilityOverride = value === STATUS_DEFAULT ? null : value as DefaultAvailability
            }
          })
        }
        // only members with a service are on the plans
        if (!row.original.participantServices?.length) {
          return h('span', { class: 'text-muted', 'data-schedule-state': 'none' }, t('participants.notOnSchedule'))
        }
        const answer = row.original.defaultAvailability ?? row.original.availabilityOverride ?? statusDefault(row.original.memberStatus)
        return h('div', { class: 'flex flex-wrap items-center gap-1.5', 'data-schedule-state': answer }, [
          h(UBadge, { variant: 'subtle', color: answer === 'AVAILABLE' ? 'success' : 'neutral' }, () => answerLabel(answer)),
          row.original.availabilityOverride ? h('span', { class: 'text-xs text-muted' }, t('participants.overridden')) : null
        ])
      }
    }, {
      accessorKey: 'minAssignments',
      meta: { label: t('participants.minAssignments') },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t('participants.minAssignments'), 'minAssignments'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        return isEditing.value ?
          h(UInput, {
            modelValue: editedRows[rowId]?.minAssignments,
            type: 'number',
            class: 'w-20',
            'onUpdate:modelValue': (value: number) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].minAssignments = value
            }
          }) :
          row.getValue('minAssignments')
      }
    }, {
      accessorKey: 'maxAssignments',
      meta: { label: t('participants.maxAssignments') },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t('participants.maxAssignments'), 'maxAssignments'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        return isEditing.value ?
          h(UInput, {
            modelValue: editedRows[rowId]?.maxAssignments,
            type: 'number',
            class: 'w-20',
            'onUpdate:modelValue': (value: number) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].maxAssignments = value
            }
          }) :
          row.getValue('maxAssignments')
      }
    }, {
      accessorKey: 'services',
      header: t('participants.services'),
      // On the mobile cards the editor takes the whole width, it has its own headings.
      meta: { class: { td: 'max-md:has-[.service-editor]:block max-md:has-[.service-editor]:before:hidden' } },
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        return isEditing.value ?
          h('div', { class: 'service-editor md:min-w-56' }, [
            h('div', { class: 'flex items-center gap-4 mb-2 w-full' }, [
              h('span', { class: 'text-sm font-bold mr-auto' }, t('participants.services')),
              h('span', { class: 'text-sm font-bold ml-auto' }, t('participants.autoAssign'))
            ]),
            h('div', {}, serviceItems.value?.map((item) => {
              const assigned = editedRows[rowId]?.participantServices?.find((ps) => ps.service.id === item.service.id)

              return h('div', { key: item.service.id, class: 'flex items-center gap-2 mb-2 w-full' }, [
                h(UCheckbox, {
                  modelValue: !!assigned,
                  'aria-label': item.service.servicename,
                  'onUpdate:modelValue': (value: boolean | 'indeterminate') => toggleService(rowId, item, value === true),
                  class: 'mr-2'
                }),
                h('span', { class: 'mr-4' }, item.service.servicename),
                h(UCheckbox, {
                  'aria-label': `${item.service.servicename}: ${t('participants.autoAssign')}`,
                  modelValue: assigned?.autoAssign ?? false,
                  disabled: !assigned,
                  'onUpdate:modelValue': (value: boolean | 'indeterminate') => {
                    if (assigned) {
                      assigned.autoAssign = value === true
                    }
                  },
                  class: 'ml-auto'
                })
              ])
            }))
          ]):
          row.original.participantServices?.map((ps: ParticipantService) => ps.service.servicename).join(', ')
      }
    }
  ]

  // push the registration key only without the Vereinsflieger sign in
  if (!vfLogin.value) {
    baseColumns.push({
      accessorKey: 'registrationKey',
      header: t('participants.registrationKey'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        return h('div', { class: 'flex items-center justify-between gap-2' }, [
          h('span', { class: 'font-mono text-xs break-all' }, row.getValue('registrationKey')),
          h(UButton, {
            color: 'neutral',
            variant: 'ghost',
            icon: 'i-lucide-copy',
            'aria-label': t('common.copy'),
            onClick: () => {
              navigator.clipboard.writeText(row.getValue('registrationKey'))
              .then(() => {
                showToast()
              })
            }
          })
        ])
      }
    })
  }

  // push actions
  baseColumns.push({
      accessorKey: 'actions',
      header: '',
      // Stays in view while the wide table scrolls sideways.
      meta: { class: { th: 'md:sticky md:right-0 md:bg-default md:border-l md:border-default', td: 'md:sticky md:right-0 md:bg-default md:border-l md:border-default' } },
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        const startEdit = () => {
          // Edit a copy of its own (incl. the assigned services), the row shows only that copy while editing.
          editedRows[rowId] = {
            ...row.original,
            services: undefined,
            participantServices: (row.original.participantServices ?? []).map((ps) => ({ ...ps }))
          }
          editingState[rowId] = true
        }

        const abortEdit = () => {
          editingState[rowId] = false
          delete editedRows[rowId]
        }

        const saveEdit = async () => {
          try {
            const { error } = await useAPI(`/participant/save`, {
              method: 'POST',
              body: editedRows[rowId]
            })
            if (error.value) {
              errorMessage.value = t('participants.updateFailure')
            } else {
              successMessage.value = t('participants.updateSuccess')
              fetchData()
            }
          } catch (err) {
            errorMessage.value = 'An error occurred while updating the data.'
          } finally {
            editingState[rowId] = false
            delete editedRows[rowId]
          }
        }

        const deleteRow = async () => {
          try {
            const { error } = await useAPI(`/participant/delete/${row.original.id}`, {
              method: 'DELETE'
            })
            if (error.value) {
              errorMessage.value = t('participants.deleteFailure')
            } else {
              successMessage.value = t('participants.deleteSuccess')
              fetchData()
            }
          } catch (err) {
            errorMessage.value = 'An error occurred while deleting the data.'
          }
        }

        return isEditing.value ?
          h('div', { class: 'flex justify-end gap-2' }, [
            h(UButton, { 'aria-label': t('common.save'), onClick: saveEdit, icon:"i-lucide-save" }),
            h(UButton, { 'aria-label': t('common.cancel'), onClick: abortEdit, color:"neutral", variant:"outline", icon:"i-lucide-x" })
          ]) :
          h('div', { class: 'flex justify-end gap-2' }, [
            h(UButton, { 'aria-label': t('common.edit'), onClick: startEdit, color:"neutral", variant:"outline", icon:"i-lucide-pencil" }),
            h(UButton, { 'aria-label': t('common.delete'), onClick: deleteRow, color:"error", variant:"ghost", icon:"i-lucide-trash" })
          ])
      }
    })

  return baseColumns
})

let sort = 'lastname'
let direction = 'asc'
const sortColumn = (column: any, label: string, accessor: string) => {
  const isSorted = column.getIsSorted()

  return h(UButton, {
    color: 'neutral',
    variant: 'ghost',
    label: label,
    icon: isSorted
      ? isSorted === 'asc'
        ? 'i-lucide-arrow-up-narrow-wide'
        : 'i-lucide-arrow-down-wide-narrow'
      : 'i-lucide-arrow-up-down',
    class: '-mx-2.5',
    onClick: () => {
      column.toggleSorting(column.getIsSorted() === 'asc')
      sort = accessor
      direction = isSorted === 'asc' ? 'desc' : 'asc'
      fetchData()
    }
  })
}

const fetchData = async () => {
  try {
    const { data: participantData, error: participantError } = await useAPI<Page<Participant>>(`/participant/page?page=${page.value - 1}&size=${pageSize.value}&sort=${sort},${direction}&search=${encodeURIComponent(filterValue.value)}${hiddenStatusQuery()}`, { method: 'GET' })
    const [{ data: serviceData }, { data: statusData }] = await Promise.all([
      useAPI<Service[]>(`/service/list`, { method: 'GET' }),
      useAPI<MemberStatus[]>('/settings/member-statuses', { method: 'GET' })
    ])
    memberStatuses.value = statusData.value ?? []
    if (participantError.value && participantError.value?.statusCode !== 200) {
      errorMessage.value = participantError.value.data.message
    } else {
      listData.value = participantData.value
    }
    serviceItems.value = (serviceData.value ?? []).map(service => ({
      participant: null,
      service: service,
      autoAssign: true
    }))
  } catch (err) {
    errorMessage.value = 'An error occurred while fetching the data.'
  }
}

watchEffect(() => {
  fetchData()
})


definePageMeta({
    middleware: ['authenticated', 'member-admin']
})
</script>
