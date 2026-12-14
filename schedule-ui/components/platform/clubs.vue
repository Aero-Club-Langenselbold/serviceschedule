<template>
  <div class="space-y-4" data-platform-clubs>
    <Messages :error-message="errorMessage" :success-message="null" />
    <template v-if="list">
      <UAlert
        v-if="list.creation !== 'ALLOWED'" color="info" variant="subtle" icon="i-lucide-info"
        :description="$t(`platform.clubs.creation.${list.creation}`)" :data-creation="list.creation"
      />
      <div class="flex justify-end">
        <PlatformClubForm :disabled="list.creation !== 'ALLOWED'" @saved="update" />
      </div>
      <ul class="space-y-3">
        <li v-for="club in list.clubs" :key="club.id" class="rounded-xl border border-default bg-default p-4" :data-club="club.id">
          <div class="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
            <div class="min-w-0">
              <p class="font-semibold text-highlighted">{{ club.name }}</p>
              <p class="text-sm break-all text-muted">{{ club.shortName }} · {{ club.slug }}</p>
              <div class="mt-2 flex flex-wrap gap-2">
                <UBadge variant="subtle" :color="club.status === 'ACTIVE' ? 'success' : 'neutral'" :label="$t(`platform.clubs.status.${club.status}`)" />
                <UBadge v-if="!club.administered" variant="subtle" color="warning" :label="$t('platform.clubs.notAdministered')" data-not-administered />
              </div>
            </div>
            <div class="flex flex-wrap gap-2 sm:justify-end">
              <PlatformClubAdministrator v-if="club.status === 'ACTIVE' && !club.administered" :club="club" @invited="update" />
              <PlatformClubWork v-if="club.status === 'ACTIVE'" :club="club" />
              <PlatformClubModules :club="club" @saved="update" />
              <PlatformClubForm :club="club" @saved="update" />
              <span v-if="club.status === 'ACTIVE' && activeCount > 1" :data-disable-club="club.id">
                <ConfirmationDialog
                  variant="outline" color="error" icon="i-lucide-lock" :loading="saving" :button-label="$t('platform.clubs.disable')" button-class=""
                  :tooltip="$t('platform.clubs.disable')" :modal-title="$t('platform.clubs.disableConfirm', { name: club.name })"
                  :confirm-label="$t('platform.clubs.disable')" :abort-label="$t('common.cancel')" :on-confirm="() => setActive(club, false)"
                />
              </span>
              <UButton
                v-if="club.status === 'DISABLED'" color="neutral" variant="outline" icon="i-lucide-lock-open" :label="$t('platform.clubs.enable')"
                :loading="saving" :disabled="list.creation === 'ADMIN_SIGN_IN'" :data-enable-club="club.id" @click="setActive(club, true)"
              />
            </div>
          </div>
        </li>
      </ul>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { PlatformClub, PlatformClubList } from '~/types/platform'

/** The clubs of the installation. Only what the platform has to know: nothing about members or administrators. */
const { t } = useI18n()
const toast = useToast()
const clubsStore = useClubsStore()

const list = ref<PlatformClubList | null>(null)
const errorMessage = ref<string | null>(null)
const saving = ref(false)

// the last active club stays, otherwise nobody could sign in any more
const activeCount = computed(() => list.value?.clubs.filter(club => club.status === 'ACTIVE').length ?? 0)

const load = async () => {
  const { data, error } = await useAPI<PlatformClubList>('/platform/tenants', { method: 'GET' })
  errorMessage.value = error.value ? t('platform.clubs.loadError') : null
  list.value = data.value ?? null
}

const update = (value: PlatformClubList) => {
  list.value = value
  // the own clubs in the account menu and the name of the current one
  clubsStore.fetchOwn()
  clubsStore.fetchProfile()
}

const setActive = async (club: PlatformClub, active: boolean) => {
  saving.value = true
  const { data, error } = await useAPI<PlatformClubList>(`/platform/tenants/${club.id}/status`, { method: 'PUT', body: { active } })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('platform.clubs.statusError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t(active ? 'platform.clubs.enabled' : 'platform.clubs.disabled', { name: club.name }), icon: 'i-lucide-circle-check', color: 'primary' })
  update(data.value)
}

onMounted(load)
</script>
