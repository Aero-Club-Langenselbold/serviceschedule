<template>
  <UModal v-model:open="open" :title="$t('platform.modules.title', { name: club.name })">
    <template #actions>
      <HelpButton topic="settings/super-admin#modules" dialog />
    </template>
    <UButton color="neutral" variant="outline" icon="i-lucide-blocks" :label="$t('platform.modules.button')" :data-club-modules="club.id" />
    <template #body>
      <div class="space-y-4" data-modules-form>
        <Messages :error-message="errorMessage" :success-message="null" />
        <!-- before something is switched off: who loses what -->
        <div v-if="lost" class="space-y-3 text-sm text-default" data-modules-preview>
          <p>{{ $t('platform.modules.confirm', { modules: names(removed) }) }}</p>
          <template v-if="lost.length">
            <p class="font-medium text-highlighted">{{ $t('platform.modules.lostRights') }}</p>
            <ul class="list-disc space-y-1 pl-5">
              <li v-for="right in lost" :key="right.permission" :data-lost-right="right.permission">
                {{ $t('platform.modules.lostRight', { right: $t(`users.permissionNames.${right.permission}`), count: right.members }, right.members) }}
              </li>
            </ul>
            <p>{{ $t('platform.modules.notGivenBack') }}</p>
          </template>
          <p>{{ $t('platform.modules.dataStays') }}</p>
        </div>
        <template v-else>
          <p class="text-sm text-default">{{ $t('platform.modules.description') }}</p>
          <ul class="divide-y divide-default rounded-lg border border-default">
            <li v-for="module in CLUB_MODULES" :key="module" class="px-3 py-2.5">
              <USwitch
                :model-value="chosen.includes(module)" :label="$t(`settings.club.moduleNames.${module}`)" :description="$t(`platform.modules.hints.${module}`)"
                :data-module="module" @update:model-value="toggle(module, $event)"
              />
            </li>
          </ul>
        </template>
      </div>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton v-if="lost" color="neutral" variant="outline" :label="$t('platform.modules.back')" @click="lost = null" />
        <UButton v-else color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton v-if="lost" color="error" icon="i-lucide-power-off" :label="$t('platform.modules.switchOff')" :loading="saving" data-modules-confirm @click="save" />
        <UButton v-else icon="i-lucide-save" :label="$t('common.save')" :loading="saving" :disabled="!changed" data-modules-save @click="next" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { ClubModule } from '~/composables/useModules'
import type { LostRight, PlatformClub, PlatformClubList } from '~/types/platform'

/**
 * What a club uses. Switching a module off hides it and takes the rights that are only for it, so the number of members
 * who lose one is shown first; nothing of the data is deleted.
 */
const props = defineProps<{ club: PlatformClub }>()
const emit = defineEmits<{ saved: [list: PlatformClubList] }>()

const { t } = useI18n()
const toast = useToast()
const open = ref(false)
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const chosen = ref<ClubModule[]>([])
// the rights that go with the modules switched off; null until that has to be confirmed
const lost = ref<LostRight[] | null>(null)

const removed = computed(() => props.club.modules.filter(module => !chosen.value.includes(module)))
const changed = computed(() => removed.value.length > 0 || chosen.value.some(module => !props.club.modules.includes(module)))
const names = (modules: ClubModule[]) => modules.map(module => t(`settings.club.moduleNames.${module}`)).join(', ')

watch(open, (isOpen) => {
  if (isOpen) {
    chosen.value = [...props.club.modules]
    lost.value = null
    errorMessage.value = null
  }
})

const toggle = (module: ClubModule, on: boolean) => {
  chosen.value = CLUB_MODULES.filter(item => item === module ? on : chosen.value.includes(item))
}

const next = async () => {
  if (!removed.value.length) {
    return save()
  }
  saving.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<LostRight[]>(`/platform/tenants/${props.club.id}/modules/preview`, { method: 'POST', body: { modules: chosen.value } })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('platform.modules.error')
    return
  }
  lost.value = data.value
}

const save = async () => {
  saving.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<PlatformClubList>(`/platform/tenants/${props.club.id}/modules`, { method: 'PUT', body: { modules: chosen.value } })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('platform.modules.error')
    return
  }
  open.value = false
  toast.add({ title: t('platform.modules.saved', { name: props.club.name }), icon: 'i-lucide-circle-check', color: 'primary' })
  emit('saved', data.value)
}
</script>
