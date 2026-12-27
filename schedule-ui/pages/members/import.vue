<template>
  <AppPage :title="$t('participants.import')" back="/members/list" :back-label="$t('nav.members.list')" :error-message="errorMessage" :success-message="successMessage" width="wide">
    <div class="mb-6 grid gap-4" :class="loginOptions.vfLogin ? 'lg:grid-cols-2' : ''">
      <p class="text-sm text-muted" :class="loginOptions.vfLogin ? 'lg:col-span-2' : ''" data-import-hint>{{ $t('participants.importHint') }}</p>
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
            <span class="shrink-0 text-muted">{{ $t('participants.vf.reasons.' + member.reason) }}<template v-if="member.status"> · {{ member.status }}</template></span>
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
        <div class="space-y-1 text-sm">
          <p>{{ $t('participants.acceptAll.summary', { created: diff?.newParticipants.length ?? 0, updated: diff?.updatedParticipants.length ?? 0 }) }}</p>
          <p v-if="usersMissing.length" data-users-missing>{{ $t('participants.acceptAll.usersMissing', { count: usersMissing.length }, usersMissing.length) }}</p>
        </div>
        <UModal v-model:open="acceptAllOpen" :title="$t('participants.acceptAll.title')">
          <template #actions>
            <HelpButton topic="members/import#accept" dialog />
          </template>
          <UButton icon="i-lucide-check-check" :loading="acceptingAll" data-accept-all>
            {{ $t('participants.acceptAll.button', { count: pendingCount }) }}
          </UButton>
          <template #body>
            <p class="mb-4 text-sm">{{ $t('participants.acceptAll.confirm', { created: diff?.newParticipants.length ?? 0, updated: diff?.updatedParticipants.length ?? 0 }) }}</p>
            <p class="mb-4 text-sm">{{ $t('participants.acceptAll.users') }}</p>
            <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
              <UButton :label="$t('common.cancel')" color="neutral" variant="outline" @click="acceptAllOpen = false" />
              <UButton :label="$t('participants.acceptAll.title')" icon="i-lucide-check-check" data-accept-all-confirm @click="acceptAll" />
            </div>
          </template>
        </UModal>
      </div>
      <p v-if="rows.length === 0" class="mb-4 rounded-xl border border-default bg-default p-4 text-sm text-muted" data-no-changes>{{ $t('participants.noChanges') }}</p>
      <DataTable v-else :data="rows" :columns="columns" />
      <!-- members without changes: hidden until asked for -->
      <UButton
        v-if="unchangedCount > 0"
        color="neutral"
        variant="link"
        class="-ml-2.5 mt-3"
        :icon="showUnchanged ? 'i-lucide-chevron-down' : 'i-lucide-chevron-right'"
        :label="$t(showUnchanged ? 'participants.hideUnchanged' : 'participants.showUnchanged', { count: unchangedCount })"
        data-unchanged-toggle
        @click="showUnchanged = !showUnchanged"
      />
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
/**
 * Member import (CSV or Vereinsflieger): the result is compared with the member list by e-mail and nothing is saved
 * until a row (or all) is taken over. Only members with changes are listed (new, changed, missing in the import);
 * changed fields show the stored value (also changes made in the member list) and the one of the import.
 */
import type { TableColumn } from '@nuxt/ui'
import type { Participant } from '~/types/participant'
import type { ChangedField, ParticipantDiff } from '~/types/participantDiff'

type RowKind = 'new' | 'updated' | 'missing' | 'unchanged'
type Row = {
  key: string
  kind: RowKind
  // the member as the import has it (null for members missing in the import)
  imported: Participant | null
  // the member as stored (null for new ones)
  existing: Participant | null
  fields: ChangedField[]
}

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)

const saving = ref(false)
const file = ref<File | null>(null)

const { t, locale } = useI18n()
const toast = useToast()

const UBadge = resolveComponent('UBadge')
const UButton = resolveComponent('UButton')

const imported = ref(false)
const diff = ref<ParticipantDiff | null>(null)
const showUnchanged = ref(false)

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
  mobileNumber: participant.mobileNumber ?? null,
  phoneNumber: participant.phoneNumber ?? null,
  memberSince: participant.memberSince ?? null,
  memberStatus: participant.memberStatus ?? null,
  serviceIds: participant.participantServices?.map(ps => ps.service.id) ?? []
})

/** userEmails: members without changes who only get their user. */
const accept = async (participants: Participant[], userEmails: string[] = []) => {
  const { data, error } = await useAPI<{ created: number, updated: number, usersCreated: number }>('/participant/import/accept', {
    method: 'POST',
    body: { participants: participants.map(toAcceptRequest), userEmails }
  })
  if (error.value || !data.value) {
    toast.add({ title: t('participants.importFailure'), icon: 'i-lucide-circle-x', color: 'error' })
    return null
  }
  return data.value
}

/** Taken over: the members are no longer new or changed. */
const markAccepted = (participants: Participant[]) => {
  if (!diff.value) return
  const emails = participants.map(participant => participant.email.toLowerCase())
  const taken = (participant: Participant) => emails.includes(participant.email.toLowerCase())
  diff.value.newParticipants = diff.value.newParticipants.filter(participant => !taken(participant))
  diff.value.updatedParticipants = diff.value.updatedParticipants.filter(participant => !taken(participant))
  diff.value.missingParticipants = diff.value.missingParticipants.filter(participant => !taken(participant))
  diff.value.changes = diff.value.changes.filter(change => !emails.includes(change.email.toLowerCase()))
  diff.value.unchangedParticipants = [...diff.value.unchangedParticipants.filter(participant => !taken(participant)), ...participants]
}

// Takes over the selected not imported members; they leave the list and no longer count as missing
const acceptSkipped = async () => {
  const skipped = diff.value?.skippedMembers ?? []
  const chosen = selectedSkipped.value.map(index => skipped[index]).filter(member => member?.participant)
  if (!diff.value || chosen.length === 0) {
    return
  }
  acceptingSkipped.value = true
  try {
    const participants = chosen.map(member => member!.participant!)
    const result = await accept(participants)
    if (!result) return
    diff.value.skippedMembers = skipped.filter(member => !chosen.includes(member))
    markAccepted(participants)
    selectedSkipped.value = []
    toast.add({ title: t('participants.acceptAll.success', result), icon: 'i-lucide-circle-check', color: 'primary' })
  } finally {
    acceptingSkipped.value = false
  }
}

// new and changed participants of the import that are not taken over yet, and the unchanged ones who are no user
const usersMissing = computed(() => diff.value?.usersMissing ?? [])
const pendingCount = computed(() => usersMissing.value.length + (diff.value?.newParticipants.length ?? 0) + (diff.value?.updatedParticipants.length ?? 0))
const unchangedCount = computed(() => diff.value?.unchangedParticipants.length ?? 0)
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
    const result = await accept(pending, usersMissing.value)
    if (!result) return
    markAccepted(pending)
    diff.value.usersMissing = []
    toast.add({ title: t('participants.acceptAll.success', result), icon: 'i-lucide-circle-check', color: 'primary' })
  } finally {
    acceptingAll.value = false
  }
}

const acceptRow = async (row: Row) => {
  if (!row.imported) return
  const result = await accept([row.imported])
  if (!result) return
  markAccepted([row.imported])
  toast.add({ title: t(row.kind === 'new' ? 'participants.importSuccess' : 'participants.updateSuccess'), icon: 'i-lucide-circle-check', color: 'primary' })
}

const removeRow = async (row: Row) => {
  if (!row.existing || !diff.value) return
  const { error } = await useAPI(`/participant/delete/${row.existing.id}`, { method: 'DELETE' })
  if (error.value) {
    toast.add({ title: t('participants.deleteFailure'), icon: 'i-lucide-circle-x', color: 'error' })
    return
  }
  diff.value.missingParticipants = diff.value.missingParticipants.filter(participant => participant.email !== row.existing!.email)
  toast.add({ title: t('participants.deleteSuccess'), icon: 'i-lucide-circle-check', color: 'primary' })
}

const showDiff = (result: ParticipantDiff) => {
  diff.value = { ...result, changes: result.changes ?? [] }
  selectedSkipped.value = []
  skippedOpen.value = false
  showUnchanged.value = false
  errorMessage.value = null
  imported.value = true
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
    showDiff(data.value)
  } finally {
    vfLoading.value = false
  }
}

const onFileChange = (event: Event) => {
  const target = event.target as HTMLInputElement
  if (!target.files) {
    return
  }

  file.value = target.files[0] ?? null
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

    if (diffError.value || !diffData.value) {
      errorMessage.value = 'An error occurred while uploading the file'
      return
    }
    showDiff(diffData.value)
  } catch (e) {
    errorMessage.value = 'An error occurred while uploading the file'
  } finally {
    saving.value = false
  }
}

// the rows: members with changes first (new, changed, missing in the import), unchanged ones only on demand
const rows = computed<Row[]>(() => {
  const result = diff.value
  if (!result) return []
  const changeOf = (email: string) => result.changes.find(change => change.email === email)
  return [
    ...result.newParticipants.map(participant => ({ key: 'new:' + participant.email, kind: 'new' as const, imported: participant, existing: null, fields: [] })),
    ...result.updatedParticipants.map(participant => ({
      key: 'updated:' + participant.email, kind: 'updated' as const, imported: participant,
      existing: changeOf(participant.email)?.existing ?? null, fields: changeOf(participant.email)?.fields ?? []
    })),
    ...result.missingParticipants.map(participant => ({ key: 'missing:' + participant.email, kind: 'missing' as const, imported: null, existing: participant, fields: [] })),
    ...(showUnchanged.value
      ? result.unchangedParticipants.map(participant => ({ key: 'unchanged:' + participant.email, kind: 'unchanged' as const, imported: participant, existing: null, fields: [] }))
      : [])
  ]
})

const KIND_COLORS: Record<RowKind, 'secondary' | 'warning' | 'error' | 'success'> = {
  new: 'secondary', updated: 'warning', missing: 'error', unchanged: 'success'
}

const formatDate = (value: string | null | undefined) => formatDay(value, locale.value)
const serviceNames = (participant: Participant | null) => participant?.participantServices?.map(ps => ps.service.servicename).join(', ') ?? ''

/** A cell: the value, or for a changed field the stored value struck through above the one of the import. */
const fieldCell = (row: Row, field: ChangedField, format: (participant: Participant | null) => string) => {
  const shown = row.imported ?? row.existing
  if (row.kind === 'updated' && row.fields.includes(field)) {
    return h('div', { class: 'flex flex-col', 'data-changed-field': field }, [
      h('span', { class: 'text-muted line-through' }, format(row.existing) || '–'),
      h('span', { class: 'font-semibold text-highlighted' }, format(row.imported) || '–')
    ])
  }
  return format(shown)
}

const columns = computed<TableColumn<Row>[]>(() => [
  {
    accessorKey: 'acknowledge',
    header: '',
    cell: ({ row }) => {
      const item = row.original
      if (item.kind === 'new' || item.kind === 'updated') {
        return h(UButton, {
          'aria-label': t(item.kind === 'new' ? 'common.addParticipant' : 'common.acceptChange'),
          title: t('participants.accept'),
          icon: item.kind === 'new' ? 'i-lucide-plus' : 'i-lucide-save',
          'data-accept-row': item.imported?.email,
          onClick: () => acceptRow(item)
        })
      }
      if (item.kind === 'missing') {
        return h(UButton, {
          'aria-label': t('common.removeParticipant'),
          color: 'error',
          icon: 'i-lucide-x',
          'data-remove-row': item.existing?.email,
          onClick: () => removeRow(item)
        })
      }
      return ''
    }
  }, {
    accessorKey: 'kind',
    header: '',
    meta: { cardTitle: true },
    cell: ({ row }) => h(UBadge, { variant: 'subtle', color: KIND_COLORS[row.original.kind], 'data-row-kind': row.original.kind }, () =>
      t('participants.diff.' + KIND_COLORS[row.original.kind]))
  }, {
    accessorKey: 'lastname',
    header: t('participants.lastname'),
    cell: ({ row }) => fieldCell(row.original, 'lastname', participant => participant?.lastname ?? '')
  }, {
    accessorKey: 'firstname',
    header: t('participants.firstname'),
    cell: ({ row }) => fieldCell(row.original, 'firstname', participant => participant?.firstname ?? '')
  }, {
    accessorKey: 'email',
    meta: { class: { td: 'max-md:break-all' } },
    header: t('participants.email'),
    cell: ({ row }) => fieldCell(row.original, 'email', participant => participant?.email ?? '')
  }, {
    accessorKey: 'dateOfBirth',
    header: t('participants.dateOfBirth'),
    cell: ({ row }) => fieldCell(row.original, 'dateOfBirth', participant => formatDate(participant?.dateOfBirth))
  }, ...(['mobileNumber', 'phoneNumber'] as const).map(field => ({
    accessorKey: field,
    header: t(`participants.${field}`),
    cell: ({ row }: { row: { original: Row } }) => fieldCell(row.original, field, participant => participant?.[field] ?? '')
  })), {
    accessorKey: 'memberSince',
    header: t('participants.memberSince'),
    cell: ({ row }) => fieldCell(row.original, 'memberSince', participant => formatDate(participant?.memberSince))
  }, {
    accessorKey: 'memberStatus',
    header: t('participants.status'),
    cell: ({ row }) => fieldCell(row.original, 'memberStatus', participant => participant?.memberStatus ?? '')
  }, {
    accessorKey: 'services',
    header: t('participants.services'),
    cell: ({ row }) => fieldCell(row.original, 'services', serviceNames)
  }
])

definePageMeta({
    help: 'members/import',
    middleware: ['authenticated', 'member-admin']
})
</script>
