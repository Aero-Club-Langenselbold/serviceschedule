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
        <AdminAccessInvitationLink v-if="invitation" :invitation="invitation" />
      </div>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.close')" @click="open = false" />
        <UButton v-if="!invitation" icon="i-lucide-link" :label="$t('adminAccess.invitation.create')" :loading="creating" data-create-invitation @click="create" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { AdminInvitation } from '~/types/admin-access'

/** Creates a one-time link for the admin access of another administrator and shows it once; the app sends no e-mails. */
const props = defineProps<{ userId: string, userLabel: string }>()

const { t } = useI18n()
const { isSuperAdmin } = storeToRefs(useUserStore())

const open = ref(false)
const creating = ref(false)
const errorMessage = ref<string | null>(null)
const invitation = ref<AdminInvitation | null>(null)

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

// the link is never shown again once the dialog was closed
const clear = () => {
  invitation.value = null
  errorMessage.value = null
}
</script>
