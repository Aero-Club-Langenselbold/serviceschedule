<template>
  <UModal v-model:open="open" :title="$t('adminAccess.invitation.title', { name: userLabel })" :description="$t('adminAccess.invitation.description')" @after:leave="clear">
    <template #actions>
      <HelpButton topic="login/admin#invitation" dialog />
    </template>
    <UButton color="neutral" variant="outline" icon="i-lucide-key-round" :label="$t('adminAccess.invitation.button')" :data-admin-invitation="userId" />
    <template #body>
      <div class="space-y-4">
        <Messages :error-message="errorMessage" :success-message="null" />
        <p class="text-sm text-default">{{ isSuperAdmin ? $t('adminAccess.invitation.resets') : $t('adminAccess.invitation.keeps') }}</p>
        <template v-if="invitation">
          <UFormField :label="$t('adminAccess.invitation.link')" :help="$t('adminAccess.invitation.validUntil', { date: validUntil })">
            <UInput :model-value="link" readonly class="w-full" :ui="{ base: 'font-mono text-xs' }" data-invitation-link @focus="($event.target as HTMLInputElement).select()" />
          </UFormField>
          <UAlert color="warning" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('adminAccess.invitation.once')" />
        </template>
      </div>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.close')" @click="open = false" />
        <UButton v-if="invitation" :icon="copied ? 'i-lucide-check' : 'i-lucide-copy'" :label="copied ? $t('adminAccess.invitation.copied') : $t('adminAccess.invitation.copy')" data-copy-invitation @click="copy" />
        <UButton v-else icon="i-lucide-link" :label="$t('adminAccess.invitation.create')" :loading="creating" data-create-invitation @click="create" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { AdminInvitation } from '~/types/admin-access'

/** Creates a one-time link for the admin access of another administrator and shows it once; the app sends no e-mails. */
const props = defineProps<{ userId: string, userLabel: string }>()

const { t, locale } = useI18n()
const { isSuperAdmin } = storeToRefs(useUserStore())

const open = ref(false)
const creating = ref(false)
const copied = ref(false)
const errorMessage = ref<string | null>(null)
const invitation = ref<AdminInvitation | null>(null)

const link = computed(() => invitation.value ? adminSetupUrl(invitation.value.token) : '')
const validUntil = computed(() => invitation.value
  ? new Date(invitation.value.expiresAt).toLocaleString(locale.value, { dateStyle: 'medium', timeStyle: 'short' })
  : '')

const create = async () => {
  creating.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<AdminInvitation>(`/user/${props.userId}/admin-invitation`, { method: 'POST' })
  creating.value = false
  if (error.value || !data.value) {
    errorMessage.value = error.value?.statusCode === 409 ? t('adminAccess.noEncryption') : t('adminAccess.invitation.error')
    return
  }
  invitation.value = data.value
}

const copy = async () => {
  try {
    await navigator.clipboard.writeText(link.value)
    copied.value = true
  } catch {
    // no clipboard (http, permission): the link can be selected in the field
    errorMessage.value = t('adminAccess.invitation.copyError')
  }
}

// the link is never shown again once the dialog was closed
const clear = () => {
  invitation.value = null
  copied.value = false
  errorMessage.value = null
}
</script>
