<template>
  <!-- always in sight, so nobody forgets whose data this is -->
  <div v-if="isAsClub" class="sticky bottom-0 z-40 border-t border-warning/40 bg-warning text-inverted print:hidden" role="status" data-club-work>
    <div class="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-x-4 gap-y-2 px-4 py-2 sm:px-6">
      <p class="flex min-w-0 items-center gap-2 text-sm">
        <UIcon name="i-lucide-building-2" class="size-5 shrink-0" />
        <span class="min-w-0"><strong>{{ $t('platform.work.banner', { name: profile?.name ?? $t('nav.club') }) }}</strong> {{ $t('platform.work.logged') }}</span>
      </p>
      <UButton color="neutral" icon="i-lucide-log-out" :label="$t('platform.work.leave')" :loading="leaving" data-leave-club @click="leave" />
    </div>
  </div>
</template>

<script lang="ts" setup>
/** Shown while a super administrator works as a club, also while they work as one of its members. */
const { t } = useI18n()
const toast = useToast()
const userStore = useUserStore()
const { isAsClub } = storeToRefs(userStore)
const { profile } = storeToRefs(useClubsStore())
const leaving = ref(false)

const leave = async () => {
  leaving.value = true
  try {
    await userStore.leaveClub()
  } catch {
    leaving.value = false
    toast.add({ title: t('platform.work.leaveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  // a full start, so that no page or store keeps anything of the club
  reloadNuxtApp({ path: '/platform', force: true })
}
</script>
