<template>
  <UCard :ui="{ root: 'rounded-xl' }" class="max-w-2xl" data-super-admins>
    <div class="space-y-5">
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('platform.admins.title') }}</h2>
          <HelpButton topic="settings/super-admin#grant" />
        </div>
        <p class="text-sm text-muted">{{ $t('platform.admins.description') }}</p>
      </div>
      <Messages :error-message="errorMessage" :success-message="null" />
      <ul class="divide-y divide-default">
        <li v-for="admin in admins" :key="admin.id" class="flex flex-wrap items-center justify-between gap-3 py-3" :data-super-admin="admin.id">
          <div class="min-w-0">
            <p class="font-medium break-all text-highlighted">{{ admin.name ?? admin.username }}</p>
            <p v-if="admin.name && admin.name !== admin.username" class="text-sm break-all text-muted">{{ admin.username }}</p>
            <UBadge
              class="mt-1" variant="subtle" :color="admin.adminAccess ? 'success' : 'warning'"
              :label="$t(admin.adminAccess ? 'platform.admins.access' : 'platform.admins.noAccess')"
            />
          </div>
          <div v-if="admin.username !== user?.username" class="flex flex-wrap gap-2">
            <AdminAccessInvitation :user-id="admin.id" :user-label="admin.name ?? admin.username" />
            <span :data-revoke="admin.id">
              <ConfirmationDialog
                variant="outline" color="error" icon="i-lucide-shield-off" :loading="saving" :button-label="$t('platform.admins.revoke')" button-class=""
                :tooltip="$t('platform.admins.revoke')" :modal-title="$t('platform.admins.revokeConfirm', { name: admin.name ?? admin.username })"
                :confirm-label="$t('platform.admins.revoke')" :abort-label="$t('common.cancel')" :on-confirm="() => revoke(admin)"
              />
            </span>
          </div>
          <UBadge v-else color="neutral" variant="subtle" :label="$t('platform.admins.you')" />
        </li>
      </ul>
      <form class="space-y-4 border-t border-default pt-5" @submit.prevent="grant">
        <UAlert color="warning" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('platform.admins.grantWarning')" />
        <UFormField :label="$t('users.add.email')" :help="$t('platform.admins.grantHint')" :error="grantError ?? undefined">
          <div class="flex flex-col gap-2 sm:flex-row">
            <UInput v-model="username" type="email" maxlength="50" autocomplete="off" class="w-full" data-grant-email />
            <UButton type="submit" class="shrink-0 justify-center" icon="i-lucide-shield-plus" :label="$t('platform.admins.grant')" :loading="saving" :disabled="!username.trim()" data-grant />
          </div>
        </UFormField>
      </form>
    </div>
  </UCard>
</template>

<script lang="ts" setup>
import type { SuperAdmin } from '~/types/platform'

/**
 * Who holds the platform role. Nobody takes it from themselves here, so at least one always stays. The others get a link
 * for their admin access: accounts of the Vereinsflieger sign in know no password to set it up themselves.
 */
const { t } = useI18n()
const toast = useToast()
const { user } = storeToRefs(useUserStore())

const admins = ref<SuperAdmin[]>([])
const username = ref('')
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const grantError = ref<string | null>(null)

const load = async () => {
  const { data, error } = await useAPI<SuperAdmin[]>('/platform/super-admins', { method: 'GET' })
  errorMessage.value = error.value ? t('platform.admins.loadError') : null
  admins.value = data.value ?? []
}

const grant = async () => {
  if (!username.value.trim() || saving.value) {
    return
  }
  saving.value = true
  grantError.value = null
  const { data, error } = await useAPI<SuperAdmin[]>('/platform/super-admins', { method: 'POST', body: { username: username.value.trim() } })
  saving.value = false
  if (error.value || !data.value) {
    grantError.value = t(error.value?.statusCode === 404 ? 'platform.admins.unknown' : 'platform.admins.saveError')
    return
  }
  admins.value = data.value
  username.value = ''
  toast.add({ title: t('platform.admins.granted'), icon: 'i-lucide-circle-check', color: 'primary' })
}

const revoke = async (admin: SuperAdmin) => {
  saving.value = true
  const { data, error } = await useAPI<SuperAdmin[]>(`/platform/super-admins/${admin.id}`, { method: 'DELETE' })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('platform.admins.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  admins.value = data.value
  toast.add({ title: t('platform.admins.revoked'), icon: 'i-lucide-circle-check', color: 'primary' })
}

onMounted(load)
</script>
