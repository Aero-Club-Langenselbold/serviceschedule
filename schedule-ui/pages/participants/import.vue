<template>
  <AppPage :title="$t('participants.import')" back="/participants/list" :back-label="$t('nav.participants.list')" :error-message="errorMessage" :success-message="successMessage" width="wide">
    <div class="mb-6 grid gap-4" :class="loginOptions.vfLogin ? 'lg:grid-cols-2' : ''">
      <form class="flex flex-col gap-3 rounded-xl border border-default bg-default p-4" enctype="multipart/form-data" data-csv-import @submit.prevent="upload">
        <h2 class="font-semibold text-highlighted">{{ $t('participants.vf.csvTitle') }}</h2>
        <div class="flex flex-col gap-3 sm:flex-row sm:items-center">
          <UInput type="file" accept=".csv" class="w-full sm:max-w-md" :aria-label="$t('participants.importFile')" v-on:change="onFileChange" />
          <UButton type="submit" icon="i-lucide-upload" :loading="saving">
            {{ $t('participants.import') }}
          </UButton>
        </div>
      </form>

      <!-- only with a Vereinsflieger API key (the backend refuses the import without one) -->
      <form v-if="loginOptions.vfLogin" class="flex flex-col gap-3 rounded-xl border border-default bg-default p-4" data-vf-import @submit.prevent="importFromVereinsflieger">
        <div class="space-y-1">
          <h2 class="font-semibold text-highlighted">{{ $t('participants.vf.title') }}</h2>
          <p class="text-sm text-muted">{{ $t('participants.vf.hint') }}</p>
        </div>
        <!-- by default the Vereinsflieger session of the sign in is used; credentials only when it has ended or for another account -->
        <div v-if="vfCredentials" class="grid gap-3 sm:grid-cols-2">
          <UFormField :label="$t('participants.vf.username')" required>
            <UInput v-model="vfForm.username" type="email" autocomplete="off" class="w-full" data-vf-import-input="username" />
          </UFormField>
          <UFormField :label="$t('participants.vf.password')" required>
            <UInput v-model="vfForm.password" type="password" autocomplete="off" class="w-full" data-vf-import-input="password" />
          </UFormField>
          <UFormField :label="$t('login.authSecret')">
            <UInput v-model="vfForm.authSecret" type="text" inputmode="numeric" autocomplete="one-time-code" class="w-full" data-vf-import-input="authSecret" />
          </UFormField>
        </div>
        <div class="flex flex-wrap items-center gap-2">
          <UButton type="submit" icon="i-lucide-cloud-download" :loading="vfLoading" :disabled="vfCredentials && !vfComplete" data-vf-import-submit>
            {{ $t(vfCredentials ? 'participants.vf.submit' : 'participants.vf.submitSession') }}
          </UButton>
          <UButton
            color="neutral"
            variant="link"
            :label="$t(vfCredentials ? 'participants.vf.useSession' : 'participants.vf.useCredentials')"
            data-vf-import-mode
            @click="vfCredentials = !vfCredentials"
          />
        </div>
      </form>
    </div>

    <div v-if="imported && diff?.attributeMappings?.length" class="mb-6 rounded-xl border border-default bg-default p-4" data-vf-mappings>
      <h2 class="font-semibold text-highlighted">{{ $t('participants.vf.mappingsTitle') }}</h2>
      <p class="mb-3 text-sm text-muted">{{ $t('participants.vf.mappingsHint') }}</p>
      <ul class="grid gap-x-8 text-sm md:grid-cols-2 xl:grid-cols-3">
        <li v-for="mapping in diff.attributeMappings" :key="mapping.kind + mapping.value" class="flex flex-wrap items-center justify-between gap-2 border-b border-default py-1.5">
          <span>
            <UBadge variant="subtle" color="neutral" class="mr-2">{{ $t('participants.vf.kinds.' + mapping.kind) }}</UBadge>
            {{ mapping.value }} <span class="text-muted">({{ mapping.members }})</span>
          </span>
          <span v-if="mapping.service" class="font-medium text-highlighted">→ {{ mapping.service }}</span>
          <span v-else class="text-muted">{{ $t('participants.vf.noService') }}</span>
        </li>
      </ul>
    </div>

    <!-- members that were not imported: hidden until asked for, those with enough data can be taken over one by one -->
    <div v-if="imported && diff?.skippedMembers?.length" class="mb-6 rounded-xl border border-default bg-default p-4" data-vf-skipped>
      <UButton
        color="neutral"
        variant="link"
        class="-ml-2.5"
        :icon="skippedOpen ? 'i-lucide-chevron-down' : 'i-lucide-chevron-right'"
        :label="$t(skippedOpen ? 'participants.vf.skippedHide' : 'participants.vf.skippedShow', { count: diff.skippedMembers.length })"
        data-vf-skipped-toggle
        @click="skippedOpen = !skippedOpen"
      />
      <template v-if="skippedOpen">
        <p class="mb-3 text-sm text-muted">{{ $t('participants.vf.skippedHint') }}</p>
        <ul class="grid gap-x-8 text-sm md:grid-cols-2 xl:grid-cols-3">
          <li v-for="(member, index) in diff.skippedMembers" :key="index" class="flex items-center gap-3 border-b border-default py-1.5" :data-vf-skipped-member="index">
            <UCheckbox
              :model-value="selectedSkipped.includes(index)"
              :disabled="!member.participant"
              :aria-label="member.name"
              :data-vf-skipped-select="index"
              @update:model-value="(checked: boolean | 'indeterminate') => toggleSkipped(index, checked === true)"
            />
            <span class="min-w-0 flex-1">
              {{ member.name || $t('common.unknownUser') }}<span v-if="member.email" class="text-muted"> · {{ member.email }}</span>
            </span>
            <span class="shrink-0 text-muted">{{ $t('participants.vf.reasons.' + member.reason, { status: member.status || $t('participants.vf.noStatus') }) }}</span>
          </li>
        </ul>
        <div class="mt-3 flex justify-end">
          <UButton icon="i-lucide-user-plus" :disabled="selectedSkipped.length === 0" :loading="acceptingSkipped" data-vf-skipped-accept @click="acceptSkipped">
            {{ $t('participants.vf.skippedAccept', { count: selectedSkipped.length }) }}
          </UButton>
        </div>
      </template>
    </div>

    <div v-if="imported">
      <div v-if="pendingCount > 0" class="mb-4 flex flex-col gap-3 rounded-xl border border-default bg-default p-4 sm:flex-row sm:items-center sm:justify-between" data-accept-all-box>
        <p class="text-sm">{{ $t('participants.acceptAll.summary', { created: diff?.newParticipants.length ?? 0, updated: diff?.updatedParticipants.length ?? 0 }) }}</p>
        <UModal v-model:open="acceptAllOpen" :title="$t('participants.acceptAll.title')">
          <UButton icon="i-lucide-check-check" :loading="acceptingAll" data-accept-all>
            {{ $t('participants.acceptAll.button', { count: pendingCount }) }}
          </UButton>
          <template #body>
            <p class="mb-4 text-sm">{{ $t('participants.acceptAll.confirm', { created: diff?.newParticipants.length ?? 0, updated: diff?.updatedParticipants.length ?? 0 }) }}</p>
            <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
              <UButton :label="$t('common.cancel')" color="neutral" variant="outline" @click="acceptAllOpen = false" />
              <UButton :label="$t('participants.acceptAll.title')" icon="i-lucide-check-check" data-accept-all-confirm @click="acceptAll" />
            </div>
          </template>
        </UModal>
      </div>
      <DataTable :data="listData?.content" :columns="columns" />
      <div class="mt-4 flex justify-center">
        <UPagination v-model:page="page" :sibling-count="1" :items-per-page="pageSize" :total="listData?.totalElements" @update:page="fetchData" />
      </div>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { Page } from '~/types/page'
import type { Participant } from '~/types/participant'
import type { ParticipantDiff } from '~/types/participantDiff'
import type { Service } from '~/types/service'

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)

const saving = ref(false)
const file = ref<File | null>(null)

const { t, locale } = useI18n()
const toast = useToast()

const UBadge = resolveComponent('UBadge')
const UButton = resolveComponent('UButton')

const imported = ref(false)

const loginOptions = useLoginOptionsStore()
const { user } = storeToRefs(useUserStore())
const vfForm = reactive({ username: user.value?.username ?? '', password: '', authSecret: '' })
const vfLoading = ref(false)
const vfComplete = computed(() => vfForm.username.trim() !== '' && vfForm.password !== '')
// false: the Vereinsflieger session of the sign in is used, true: the credentials of the form
const vfCredentials = ref(false)

onMounted(() => loginOptions.fetchLoginOptions())

// not imported members: collapsed; selection by index into diff.skippedMembers
const skippedOpen = ref(false)
const selectedSkipped = ref<number[]>([])
const acceptingSkipped = ref(false)

// one participant per e-mail: selecting a member deselects others with the same address
const toggleSkipped = (index: number, checked: boolean) => {
  const email = diff.value?.skippedMembers?.[index]?.email?.toLowerCase()
  const others = selectedSkipped.value.filter(other => other !== index
    && diff.value?.skippedMembers?.[other]?.email?.toLowerCase() !== email)
  selectedSkipped.value = checked ? [...others, index] : others
}

const toAcceptRequest = (participant: Participant) => ({
  firstname: participant.firstname,
  lastname: participant.lastname,
  email: participant.email,
  dateOfBirth: participant.dateOfBirth,
  memberSince: participant.memberSince ?? null,
  serviceIds: participant.participantServices?.map(ps => ps.service.id) ?? []
})

// Takes over the selected not imported members; they leave the list and no longer count as missing
const acceptSkipped = async () => {
  const skipped = diff.value?.skippedMembers ?? []
  const chosen = selectedSkipped.value.map(index => skipped[index]).filter(member => member?.participant)
  if (!diff.value || chosen.length === 0) {
    return
  }
  acceptingSkipped.value = true
  try {
    const { data, error } = await useAPI<{ created: number, updated: number }>('/participant/import/accept', {
      method: 'POST',
      body: { participants: chosen.map(member => toAcceptRequest(member!.participant!)) }
    })
    if (error.value || !data.value) {
      toast.add({ title: t('participants.importFailure'), icon: 'i-lucide-circle-x', color: 'error' })
      return
    }
    const emails = chosen.map(member => member!.participant!.email.toLowerCase())
    diff.value.skippedMembers = skipped.filter(member => !chosen.includes(member))
    diff.value.missingParticipants = diff.value.missingParticipants.filter(participant => !emails.includes(participant.email.toLowerCase()))
    diff.value.unchangedParticipants = [...diff.value.unchangedParticipants, ...chosen.map(member => member!.participant!)]
    selectedSkipped.value = []
    page.value = 1
    await fetchData()
    toast.add({ title: t('participants.acceptAll.success', data.value), icon: 'i-lucide-circle-check', color: 'primary' })
  } finally {
    acceptingSkipped.value = false
  }
}

// new and changed participants of the import that are not taken over yet
const pendingCount = computed(() => (diff.value?.newParticipants.length ?? 0) + (diff.value?.updatedParticipants.length ?? 0))
const acceptAllOpen = ref(false)
const acceptingAll = ref(false)

// Takes over every new and changed participant at once (missing ones stay, they are removed one by one)
const acceptAll = async () => {
  acceptAllOpen.value = false
  if (!diff.value || pendingCount.value === 0) {
    return
  }
  acceptingAll.value = true
  try {
    const pending = [...diff.value.newParticipants, ...diff.value.updatedParticipants]
    const participants = pending.map(toAcceptRequest)
    const { data, error } = await useAPI<{ created: number, updated: number }>('/participant/import/accept', { method: 'POST', body: { participants } })
    if (error.value || !data.value) {
      toast.add({ title: t('participants.importFailure'), icon: 'i-lucide-circle-x', color: 'error' })
      return
    }
    diff.value.unchangedParticipants = [...diff.value.unchangedParticipants, ...pending]
    diff.value.newParticipants = []
    diff.value.updatedParticipants = []
    page.value = 1
    await fetchData()
    toast.add({ title: t('participants.acceptAll.success', data.value), icon: 'i-lucide-circle-check', color: 'primary' })
  } finally {
    acceptingAll.value = false
  }
}

// Reads the member list from Vereinsflieger; the result is shown like a CSV import, nothing is saved yet
const importFromVereinsflieger = async () => {
  vfLoading.value = true
  successMessage.value = null
  try {
    const { data, error } = await useAPI<ParticipantDiff>('/participant/import/vereinsflieger', {
      method: 'POST',
      body: vfCredentials.value
        ? { username: vfForm.username.trim(), password: vfForm.password, authSecret: vfForm.authSecret.trim() || null }
        : {}
    })
    if (error.value || !data.value) {
      const status = error.value?.statusCode
      // the session of the sign in has ended (or the own account lacks the right): ask for credentials
      if (!vfCredentials.value && (status === 428 || status === 403)) {
        vfCredentials.value = true
      }
      errorMessage.value = t(status === 428 ? 'participants.vf.sessionExpired'
        : status === 400 ? 'participants.vf.signInFailed'
        : status === 403 ? 'participants.vf.forbidden'
        : status === 409 ? 'participants.vf.noKey'
        : 'participants.vf.unavailable')
      return
    }
    vfForm.password = ''
    vfForm.authSecret = ''
    diff.value = data.value
    selectedSkipped.value = []
    skippedOpen.value = false
    errorMessage.value = null
    page.value = 1
    await fetchData()
    imported.value = true
  } finally {
    vfLoading.value = false
  }
}

const page = ref(1)
const pageSize = ref(20)
const listData = ref<Page<Participant> | null>(null)
const serviceItems = ref<Service[] | null>([])
const diff = ref<ParticipantDiff | null>(null)

const onFileChange = (event: Event) => {
  const target = event.target as HTMLInputElement
  if (!target.files) {
    return
  }

  file.value = target.files[0]
}

const upload = async () => {
  saving.value = true
  try {
    if (!file.value) {
      errorMessage.value = 'Please select a file to upload'
      return
    }

    const formData = new FormData()
    formData.append('file', file.value)

    const { data: diffData, error: diffError } = await useAPI<ParticipantDiff>('/participant/import', { method: 'POST', body: formData })

    if (diffError.value) {
      errorMessage.value = 'An error occurred while uploading the file'
      return
    }
    diff.value = diffData.value
    errorMessage.value = null
    await fetchData()
    imported.value = true
  } catch (e) {
    errorMessage.value = 'An error occurred while uploading the file'
  } finally {
    saving.value = false
  }
}

const fetchData = async () => {
  const { data: participantData, error: participantError } = await useAPI<Page<Participant>>(`/participant/page?page=${page.value - 1}&size=${pageSize.value}`, { method: 'GET' })
  const { data: serviceData, error: serviceError } = await useAPI<Service[]>(`/service/list`, { method: 'GET' })

  if (participantError.value && participantError.value?.statusCode !== 200) {
    errorMessage.value = participantError.value.data.message
  } else {
    listData.value = participantData.value
    if (page.value === 1) {
      addNewParticipants()
    }
  }
  serviceItems.value = serviceData.value
}

const columns = computed<TableColumn<Participant>[]>(() => {
  const baseColumns = [
  {
      accessorKey: 'acknowledge',
      header: '',
      cell: ({ row }: { row: { original: Participant, getValue: (key: string) => any } }) => {
        const email = row.original.email
        if (diff.value?.unchangedParticipants.some(participant => participant.email === email)) {
          return ''
        }
        if (diff.value?.updatedParticipants.some(participant => participant.email === email)) {
          return h(UButton, {
            'aria-label': t('common.acceptChange'),
            icon: 'i-lucide-save',
            onClick: async () => {
              try {
                const updatedParticipant = diff.value?.updatedParticipants.find(participant => participant.email === email)
                row.original.firstname = updatedParticipant?.firstname || row.original.firstname
                row.original.lastname = updatedParticipant?.lastname || row.original.lastname
                row.original.dateOfBirth = updatedParticipant?.dateOfBirth || row.original.dateOfBirth
                row.original.services = updatedParticipant?.services || row.original.services
                row.original.memberSince = updatedParticipant?.memberSince || row.original.memberSince
                await useAPI('/participant/save', { method: 'POST', body: JSON.stringify(row.original), headers: { 'Content-Type': 'application/json' }})
                diff.value!.updatedParticipants = diff.value!.updatedParticipants.filter(participant => participant.email !== row.original.email)
                await fetchData()
                toast.add({
                  title: t('participants.updateSuccess'),
                  icon: 'i-lucide-circle-check',
                  color: 'primary'
                })
              } catch (error) {
                toast.add({
                  title: t('participants.updateFailure'),
                  icon: 'i-lucide-circle-x',
                  color: 'error'
                })
              }
            }
          })
        }
        if (diff.value?.newParticipants.some(participant => participant.email === email)) {
          return h(UButton, {
            'aria-label': t('common.addParticipant'),
            icon: 'i-lucide-plus',
            onClick: async () => {
              try {
                  await useAPI('/participant/save', { method: 'POST', body: JSON.stringify(row.original), headers: { 'Content-Type': 'application/json' }})
                  diff.value!.newParticipants = diff.value!.newParticipants.filter(participant => participant.email !== row.original.email)
                  await fetchData();
                  toast.add({
                    title: t('participants.importSuccess'),
                    icon: 'i-lucide-circle-check',
                    color: 'primary'
                  })
              } catch (error) {
                toast.add({
                  title: t('participants.importFailure'),
                  icon: 'i-lucide-circle-x',
                  color: 'error'
                })
              }
            }
          })
        }
        if (diff.value?.missingParticipants.some(participant => participant.email === email)) {
          return h(UButton, {
            'aria-label': t('common.removeParticipant'),
            color: 'error',
            icon: 'i-lucide-x',
            onClick: async () => {
              try {
                await useAPI(`/participant/delete/${row.original.id}`, { method: 'DELETE' })
                await fetchData()
                toast.add({
                  title: t('participants.deleteSuccess'),
                  icon: 'i-lucide-circle-check',
                  color: 'primary'
                })
              } catch (error) {
                toast.add({
                  title: t('participants.deleteFailure'),
                  icon: 'i-lucide-circle-x',
                  color: 'error'
                })
              }
            }
          })
        }
        return ''
      }
  }, {
      accessorKey: 'diff',
      header: '',
      meta: { cardTitle: true },
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const color = getRowHighlightColor(row.original.email)

        return h(UBadge, { variant: 'subtle', color }, () =>
            t('participants.diff.' + color)
          )
      }
    }, {
      accessorKey: 'lastname',
      header: t('participants.lastname'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const email = row.original.email
        const updatedParticipant = diff.value?.updatedParticipants.find(participant => participant.email === email)

        if (updatedParticipant) {
          // Compare values and show both old and new values
          const equal = updatedParticipant.lastname === row.getValue('lastname')

          if (!equal) {
            return h('div', { class: 'flex flex-col' }, [
              h('span', { class: 'text-muted line-through' }, row.getValue('lastname')), // Old value
              h('span', { class: 'font-semibold text-highlighted' }, updatedParticipant.lastname), // New value
            ])
          }
        }

        return row.getValue('lastname')
      }
    }, {
      accessorKey: 'firstname',
      header: t('participants.firstname'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const email = row.original.email;
        const updatedParticipant = diff.value?.updatedParticipants.find(participant => participant.email === email)

        if (updatedParticipant) {
          // Compare values and show both old and new values
          const equal = updatedParticipant.firstname === row.getValue('firstname')

          if (!equal) {
            return h('div', { class: 'flex flex-col' }, [
              h('span', { class: 'text-muted line-through' }, row.getValue('firstname')), // Old value
              h('span', { class: 'font-semibold text-highlighted' }, updatedParticipant.firstname), // New value
            ])
          }
        }

        return row.getValue('firstname')
      }
    }, {
      accessorKey: 'email',
      header: t('participants.email'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        return row.getValue('email')
      }
    }, {
      accessorKey: 'dateOfBirth',
      header: t('participants.dateOfBirth'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const email = row.original.email;
        const updatedParticipant = diff.value?.updatedParticipants.find(participant => participant.email === email)

        if (updatedParticipant) {
          // Compare values and show both old and new values
          const equal = updatedParticipant.dateOfBirth === row.getValue('dateOfBirth')

          if (!equal) {
            return h('div', { class: 'flex flex-col' }, [
              h('span', { class: 'text-muted line-through' }, new Date(row.getValue('dateOfBirth')).toLocaleString(locale.value, {
                day: '2-digit',
                month: '2-digit',
                year: 'numeric'
              })), // Old value
              h('span', { class: 'font-semibold text-highlighted' }, updatedParticipant.dateOfBirth && new Date(updatedParticipant.dateOfBirth).toLocaleString(locale.value, {
                day: '2-digit',
                month: '2-digit',
                year: 'numeric'
              })), // New value
            ])
          }
        }

        return new Date(row.getValue('dateOfBirth')).toLocaleString(locale.value, {
            day: '2-digit',
            month: '2-digit',
            year: 'numeric'
          })
      }
    }, {
      accessorKey: 'memberSince',
      header: t('participants.memberSince'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const format = (value?: string | null) => value ? new Date(value).toLocaleDateString(locale.value, { day: '2-digit', month: '2-digit', year: 'numeric' }) : ''
        const updatedParticipant = diff.value?.updatedParticipants.find(participant => participant.email === row.original.email)
        if (updatedParticipant?.memberSince && updatedParticipant.memberSince !== row.original.memberSince) {
          return h('div', { class: 'flex flex-col' }, [
            h('span', { class: 'text-muted line-through' }, format(row.original.memberSince)),
            h('span', { class: 'font-semibold text-highlighted' }, format(updatedParticipant.memberSince)),
          ])
        }
        return format(row.original.memberSince)
      }
    }, {
      accessorKey: 'status',
      header: t('participants.status'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const color = {
          ACTIVE: 'success' as const,
          INACTIVE: 'neutral' as const
        }[row.getValue('status') as string]

        return h(UBadge, { class: 'capitalize', variant: 'subtle', color }, () =>
            row.getValue('status') === 'ACTIVE' ? t('participants.active') : t('participants.inactive')
          )
      }
    }, {
      accessorKey: 'minAssignments',
      header: t('participants.minAssignments'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        return row.getValue('minAssignments')
      }
    }, {
      accessorKey: 'maxAssignments',
      header: t('participants.maxAssignments'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        return row.getValue('maxAssignments')
      }
    }, {
      accessorKey: 'services',
      header: t('participants.services'),
      cell: ({ row }: { row: { original: Participant; getValue: (key: string) => any } }) => {
        const email = row.original.email;
        const updatedParticipant = diff.value?.updatedParticipants.find(participant => participant.email === email)

        if (updatedParticipant) {
          // Compare values and show both old and new values
          const equal = updatedParticipant.participantServices?.map((ps) => ps.service.servicename).join(', ') === row.original.participantServices?.map((ps) => ps.service.servicename).join(', ')

          if (!equal) {
            return h('div', { class: 'flex flex-col' }, [
              h('span', { class: 'text-muted line-through' }, row.original.participantServices?.map((ps) => ps.service.servicename).join(', ')), // Old value
              h('span', { class: 'font-semibold text-highlighted' }, updatedParticipant.participantServices?.map((ps) => ps.service.servicename).join(', ')), // New value
            ])
          }
        }

        return row.original.participantServices?.map((ps) => ps.service.servicename).join(', ')
      }
    }
  ]

  return baseColumns
})

const getRowHighlightColor = (email: string): string => {
  if (diff.value?.unchangedParticipants.some(participant => participant.email === email)) {
    return 'success'
  }
  if (diff.value?.updatedParticipants.some(participant => participant.email === email)) {
    return 'warning'
  }
  if (diff.value?.missingParticipants.some(participant => participant.email === email)) {
    return 'error'
  }
  if (diff.value?.newParticipants.some(participant => participant.email === email)) {
    return 'secondary'
  }
  return 'success'
}


const addNewParticipants = () => {
  const newRows = diff.value?.newParticipants.map(participant => ({
    ...participant,
    isNew: true, // Add a flag to identify new participants
  })) || []

  if (listData.value?.content) {
    listData.value.content = [...newRows, ...listData.value.content];
  }
}

definePageMeta({
    middleware: ['authenticated', 'schedule-admin']
})
</script>