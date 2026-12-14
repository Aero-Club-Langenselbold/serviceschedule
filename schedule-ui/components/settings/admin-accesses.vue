<template>
  <UCard :ui="{ root: 'rounded-xl' }" class="max-w-xl" data-admin-accesses>
    <div class="space-y-5">
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.admins.title') }}</h2>
          <HelpButton topic="settings/administration#admins" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.admins.description') }}</p>
      </div>
      <Messages :error-message="errorMessage" :success-message="null" />
      <ul class="divide-y divide-default">
        <li v-for="admin in admins" :key="admin.id" class="flex flex-wrap items-center justify-between gap-3 py-3" :data-admin="admin.id">
          <div class="min-w-0">
            <p class="font-medium text-highlighted">{{ admin.fullname ?? admin.username }}</p>
            <p v-if="admin.fullname" class="break-all text-sm text-muted">{{ admin.username }}</p>
            <UBadge v-if="admin.pending" color="warning" variant="subtle" :label="$t('users.pending')" class="mt-1" />
          </div>
          <UButton v-if="admin.username === user?.username" to="/profile" color="neutral" variant="outline" icon="i-lucide-key-round" :label="$t('settings.admins.own')" data-own-access />
          <AdminAccessInvitation v-else :user-id="admin.id" :user-label="admin.fullname ?? admin.username" />
        </li>
      </ul>
      <UserAdd admin @added="fetchAdmins" />
    </div>
  </UCard>
</template>

<script lang="ts" setup>
import type { UserOverview } from '~/types/user'

/** The administrators of the club and their way in: links for the admin access, the own one is in the profile. */
const { t } = useI18n()
const { user } = storeToRefs(useUserStore())
const errorMessage = ref<string | null>(null)
const admins = ref<UserOverview[]>([])

const fetchAdmins = async () => {
  const { data, error } = await useAPI<UserOverview[]>('/user/admins', { method: 'GET' })
  errorMessage.value = error.value ? t('users.loadError') : null
  admins.value = data.value ?? []
}

onMounted(fetchAdmins)
</script>
