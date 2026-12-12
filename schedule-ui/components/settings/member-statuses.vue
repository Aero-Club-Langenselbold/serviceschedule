<template>
  <UCard :ui="{ root: 'rounded-xl' }" class="max-w-3xl" data-member-statuses>
    <template #header>
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="font-semibold text-highlighted">{{ $t('settings.memberStatuses.title') }}</h2>
          <HelpButton topic="settings/schedule#statuses" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.memberStatuses.hint') }}</p>
      </div>
    </template>
    <form class="space-y-4" @submit.prevent="save">
      <Messages :error-message="errorMessage" :success-message="successMessage" />
      <p v-if="statuses.length === 0" class="text-sm text-muted">{{ $t('settings.memberStatuses.empty') }}</p>
      <ul v-else class="divide-y divide-default rounded-lg border border-default">
        <li
          v-for="(status, index) in statuses" :key="status.key"
          class="flex flex-wrap items-center gap-x-5 gap-y-2 p-3" :data-member-status="status.name"
        >
          <div class="min-w-48 flex-1">
            <UInput
              v-if="status.configured" v-model="status.name" :aria-label="$t('settings.memberStatuses.name')" maxlength="50"
              class="w-full" data-member-status-name
            />
            <span v-else class="font-medium text-highlighted">{{ status.name }}</span>
            <p class="mt-1 text-xs text-muted">
              {{ $t('settings.memberStatuses.members', status.members) }}<template v-if="!status.configured"> · {{ $t('settings.memberStatuses.notConfigured') }}</template>
            </p>
          </div>
          <template v-if="status.configured">
            <USwitch v-model="status.addToSchedule" :label="$t('settings.memberStatuses.addToSchedule')" data-member-status-add />
            <USwitch v-model="status.defaultAvailable" :label="$t('settings.memberStatuses.defaultAvailable')" data-member-status-available />
            <UButton
              color="error" variant="ghost" icon="i-lucide-trash" :aria-label="$t('settings.memberStatuses.remove', { name: status.name })"
              data-member-status-remove @click="statuses.splice(index, 1)"
            />
          </template>
          <UButton
            v-else color="neutral" variant="outline" icon="i-lucide-settings-2" :label="$t('settings.memberStatuses.configure')"
            data-member-status-configure @click="status.configured = true"
          />
        </li>
      </ul>
      <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-between">
        <UButton color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('settings.memberStatuses.add')" data-member-status-new @click="add" />
        <UButton type="submit" icon="i-lucide-save" :label="$t('settings.memberStatuses.save')" :loading="saving" data-member-statuses-save />
      </div>
    </form>
  </UCard>
</template>

<script lang="ts" setup>
/**
 * Member statuses for schedule administrators: which statuses are added to the service plans at the import and which
 * default answer ("I can"/"I cannot") their members have. Statuses only members have are listed and can be set up.
 */
import type { MemberStatus } from '~/types/memberStatus'

type EditedStatus = MemberStatus & { key: number }

const { t } = useI18n()
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const saving = ref(false)
const statuses = ref<EditedStatus[]>([])
let nextKey = 0

const show = (list: MemberStatus[]) => {
  statuses.value = list.map(status => ({ ...status, key: nextKey++ }))
}

const add = () => {
  statuses.value.push({ id: null, name: '', addToSchedule: true, defaultAvailable: true, configured: true, members: 0, key: nextKey++ })
}

/** Same rules as the backend: a name (≤ 50) and every name once (ignoring case and spaces). */
const valid = (configured: EditedStatus[]) => {
  const keys = configured.map(status => memberStatusKey(status.name))
  return keys.every(key => key.length > 0 && key.length <= 50) && new Set(keys).size === keys.length
}

const save = async () => {
  errorMessage.value = null
  successMessage.value = null
  const configured = statuses.value.filter(status => status.configured)
  if (!valid(configured)) {
    errorMessage.value = t('settings.memberStatuses.invalid')
    return
  }
  saving.value = true
  try {
    const { data, error } = await useAPI<MemberStatus[]>('/settings/member-statuses', {
      method: 'PUT',
      body: { statuses: configured.map(({ name, addToSchedule, defaultAvailable }) => ({ name: name.trim(), addToSchedule, defaultAvailable })) }
    })
    if (error.value || !data.value) {
      errorMessage.value = error.value?.statusCode === 400 ? t('settings.memberStatuses.invalid') : t('settings.error')
      return
    }
    show(data.value)
    successMessage.value = t('settings.memberStatuses.success')
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  const { data, error } = await useAPI<MemberStatus[]>('/settings/member-statuses', { method: 'GET' })
  if (error.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  show(data.value ?? [])
})
</script>
