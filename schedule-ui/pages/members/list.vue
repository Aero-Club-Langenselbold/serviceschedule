<template>
  <AppPage :title="$t('participants.list')" :description="uses('SCHEDULE') ? $t('participants.scheduleHint') : undefined" :error-message="errorMessage" :success-message="successMessage" width="wide">
    <template #actions>
      <UButton
        v-if="canManageWinchTraining" to="/winch-training" icon="i-lucide-graduation-cap" color="neutral" variant="outline"
        :label="$t('nav.operations.training')" data-winch-training-link
      />
      <UButton
        v-if="uses('SCHEDULE')" icon="i-lucide-sliders-horizontal" color="neutral" variant="outline" :label="$t('participants.range.bulk.open')"
        data-open-service-range-bulk @click="bulkOpen = true"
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
    <MemberServiceRangeBulk v-model:open="bulkOpen" :services="services" @saved="onBulkSaved" />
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
const { uses } = useClubsStore()
// the registration key is only needed without the Vereinsflieger sign in
const loginOptionsStore = useLoginOptionsStore()
const { vfLogin } = storeToRefs(loginOptionsStore)

await loginOptionsStore.fetchLoginOptions()

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
// dialog "Spanne für alle Mitglieder mit einem Dienst setzen"
const bulkOpen = ref(false)
const onBulkSaved = (updated: number) => {
  errorMessage.value = null
  successMessage.value = t('participants.range.bulk.success', { count: updated }, updated)
  fetchData()
}

const page = ref(1)
const pageSize = ref(20)
const listData = ref<Page<Participant> | null>(null)
const services = ref<Service[]>([])

const UBadge = resolveComponent('UBadge')
const UButton = resolveComponent('UButton')
const UInput = resolveComponent('UInput')
const MemberServiceRanges = resolveComponent('MemberServiceRanges')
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
            modelValue: editedRows[rowId]?.dateOfBirth ?? '',
            type: 'date',
            class: 'min-w-36',
            'onUpdate:modelValue': (value: string) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId].dateOfBirth = value
            }
          }) :
          formatDay(row.getValue('dateOfBirth') as string, locale.value)
      }
    }, ...(['mobileNumber', 'phoneNumber'] as const).map(field => ({
      accessorKey: field,
      meta: { label: t(`participants.${field}`) },
      header: ({ column }: { column: TableColumn<Participant> }) => sortColumn(column, t(`participants.${field}`), field),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id

        return editingState[rowId] ?
          h(UInput, {
            modelValue: editedRows[rowId]?.[field] ?? '',
            type: 'tel',
            maxlength: 50,
            class: 'min-w-36',
            'aria-label': t(`participants.${field}`),
            'data-phone-input': field,
            'onUpdate:modelValue': (value: string) => {
              if (!editedRows[rowId]) {
                editedRows[rowId] = { ...row.original }
              }
              editedRows[rowId][field] = value.trim() || null
            }
          }) :
          h('span', { class: 'whitespace-nowrap' }, row.original[field] ?? '')
      }
    })), {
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
          formatDay(value, locale.value)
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
      accessorKey: 'services',
      header: t('participants.services'),
      // On the mobile cards the editor takes the whole width, it has its own headings.
      meta: { class: { td: 'max-md:has-[.service-editor]:block max-md:has-[.service-editor]:before:hidden' } },
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const rowId = row.original.id
        const isEditing = ref(editingState[rowId] || false)

        if (isEditing.value && editedRows[rowId]) {
          return h('div', { class: 'md:min-w-80' }, [
            h(MemberServiceRanges, {
              services: services.value,
              modelValue: editedRows[rowId].participantServices ?? [],
              'onUpdate:modelValue': (value: ParticipantService[]) => {
                editedRows[rowId]!.participantServices = value
              }
            })
          ])
        }
        // every service with its range per plan
        return h('div', { class: 'flex flex-wrap gap-1.5', 'data-service-badges': '' }, (row.original.participantServices ?? []).map((ps: ParticipantService) =>
          h(UBadge, { key: ps.service.id, variant: 'subtle', color: isOnlyOnRequest(ps) ? 'neutral' : 'primary', 'data-service-badge': ps.service.id }, () =>
            `${ps.service.servicename} · ${formatServiceRange(ps, t)}`)))
      }
    }
  ]

  // services and default answer only where the club uses them
  const hidden = [...(uses('SCHEDULE') ? [] : ['availabilityOverride']), ...(uses(...SERVICE_MODULES) ? [] : ['services'])]
  const shown = baseColumns.filter(column => !hidden.includes(column.accessorKey))

  // push the registration key only without the Vereinsflieger sign in
  if (!vfLogin.value) {
    shown.push({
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
  shown.push({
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
          // the ranges are checked at the fields; nothing is sent while one is invalid
          if (!participantServicesValid(editedRows[rowId]?.participantServices)) {
            errorMessage.value = t('participants.range.invalid')
            return
          }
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

  return shown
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
    const [serviceList, { data: statusData }] = await Promise.all([
      uses(...SERVICE_MODULES) ? useAPI<Service[]>(`/service/list`, { method: 'GET' }) : null,
      useAPI<MemberStatus[]>('/settings/member-statuses', { method: 'GET' })
    ])
    memberStatuses.value = statusData.value ?? []
    if (participantError.value && participantError.value?.statusCode !== 200) {
      errorMessage.value = participantError.value.data.message
    } else {
      listData.value = participantData.value
    }
    services.value = serviceList?.data.value ?? []
  } catch (err) {
    errorMessage.value = 'An error occurred while fetching the data.'
  }
}

watchEffect(() => {
  fetchData()
})


definePageMeta({
    help: 'members/list',
    middleware: ['authenticated', 'member-admin']
})
</script>
