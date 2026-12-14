<template>
  <UModal v-model:open="open" :title="$t('platform.work.title', { name: club.name })">
    <template #actions>
      <HelpButton topic="settings/super-admin#work-as-club" dialog />
    </template>
    <UButton color="neutral" variant="outline" icon="i-lucide-log-in" :label="$t('platform.work.button')" :data-work-as-club="club.id" />
    <template #body>
      <div class="space-y-4 text-sm text-default">
        <p>{{ $t('platform.work.description') }}</p>
        <UAlert color="warning" variant="subtle" icon="i-lucide-scroll-text" :description="$t('platform.work.logHint')" />
      </div>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton icon="i-lucide-log-in" :label="$t('platform.work.start')" :loading="entering" data-work-as-club-confirm @click="enter" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { PlatformClub } from '~/types/platform'

/** Lets a super administrator work as the club: the only way to its data, and the club sees every access. */
const props = defineProps<{ club: PlatformClub }>()

const { t } = useI18n()
const toast = useToast()
const { enterClub } = useUserStore()
const open = ref(false)
const entering = ref(false)

const enter = async () => {
  entering.value = true
  try {
    await enterClub(props.club.id)
  } catch {
    entering.value = false
    toast.add({ title: t('platform.work.error'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  // a full start, so that no page or store keeps anything of before
  reloadNuxtApp({ path: '/', force: true })
}
</script>
