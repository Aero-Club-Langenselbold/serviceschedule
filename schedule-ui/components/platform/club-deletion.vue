<template>
  <UModal v-model:open="open" :title="$t('platform.deletion.title', { name: club.name })">
    <template #actions>
      <HelpButton topic="settings/super-admin#delete" dialog />
    </template>
    <UButton color="error" variant="outline" icon="i-lucide-trash-2" :label="$t('platform.deletion.button')" :data-delete-club="club.id" />
    <template #body>
      <p v-if="graceDays === null" class="text-sm text-default" data-deletion-sign-in>{{ $t('platform.deletion.signIn') }}</p>
      <form v-else :id="formId" class="space-y-4" data-deletion-form @submit.prevent="save">
        <Messages :error-message="errorMessage" :success-message="null" />
        <p class="text-sm text-default">{{ $t('platform.deletion.description', { days: graceDays }, graceDays) }}</p>
        <ul class="list-disc space-y-1 pl-5 text-sm text-default">
          <li>{{ $t('platform.deletion.data') }}</li>
          <li>{{ $t('platform.deletion.accounts') }}</li>
          <li>{{ $t('platform.deletion.requests') }}</li>
        </ul>
        <p class="text-sm text-default" data-deletion-export>{{ $t('platform.deletion.export') }}</p>
        <UAlert color="warning" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('platform.deletion.final')" />
        <UFormField :label="$t('platform.deletion.name')" :help="$t('platform.deletion.nameHint', { name: club.name })" required>
          <UInput v-model="name" maxlength="100" autocomplete="off" class="w-full" data-deletion-name />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton
          v-if="graceDays !== null" type="submit" :form="formId" color="error" icon="i-lucide-trash-2" :label="$t('platform.deletion.plan')"
          :loading="saving" :disabled="!matches" data-deletion-confirm
        />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { PlatformClub, PlatformClubList } from '~/types/platform'

/**
 * Plans the deletion of a disabled club. Until the grace period is over it can be taken back; the name has to be typed, so
 * that nobody deletes the wrong one.
 */
const props = defineProps<{ club: PlatformClub, graceDays: number | null }>()
const emit = defineEmits<{ saved: [list: PlatformClubList] }>()

const { t } = useI18n()
const toast = useToast()
const formId = useId()
const open = ref(false)
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const name = ref('')
const matches = computed(() => name.value.trim().toLowerCase() === props.club.name.toLowerCase())

watch(open, (isOpen) => {
  if (isOpen) {
    name.value = ''
    errorMessage.value = null
  }
})

const save = async () => {
  if (!matches.value || saving.value) {
    return
  }
  saving.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<PlatformClubList>(`/platform/tenants/${props.club.id}/deletion`, { method: 'POST', body: { name: name.value.trim() } })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('platform.deletion.error')
    return
  }
  open.value = false
  toast.add({ title: t('platform.deletion.planned', { name: props.club.name }), icon: 'i-lucide-circle-check', color: 'primary' })
  emit('saved', data.value)
}
</script>
