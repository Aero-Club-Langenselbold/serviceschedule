<template>
  <UModal v-model:open="open" :title="$t('platform.clubs.administrator.title', { name: club.name })" @after:leave="leave">
    <template #actions>
      <HelpButton topic="settings/super-admin#first-admin" dialog />
    </template>
    <UButton icon="i-lucide-user-plus" :label="$t('platform.clubs.administrator.button')" :data-invite-administrator="club.id" />
    <template #body>
      <AdminAccessInvitationLink v-if="result?.invitation" :invitation="result.invitation" />
      <UAlert v-else-if="result" color="success" variant="subtle" icon="i-lucide-circle-check" :description="$t('platform.clubs.administrator.yourself')" data-administrator-self />
      <form v-else :id="formId" class="space-y-5" @submit.prevent="invite">
        <Messages :error-message="errorMessage" :success-message="null" />
        <p class="text-sm text-default">{{ $t('platform.clubs.administrator.description') }}</p>
        <UFormField :label="$t('users.add.email')" :help="$t('platform.clubs.administrator.hint')" required>
          <UInput v-model="username" type="email" maxlength="50" autocomplete="off" class="w-full" data-administrator-email />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.close')" @click="open = false" />
        <UButton v-if="!result" type="submit" :form="formId" icon="i-lucide-link" :label="$t('adminAccess.invitation.create')" :loading="inviting" :disabled="!username.trim()" data-administrator-submit />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { AdministratorInvited, PlatformClub, PlatformClubList } from '~/types/platform'

/** Makes somebody the first administrator of a club: a one-time link to pass on, shown once. */
const props = defineProps<{ club: PlatformClub }>()
const emit = defineEmits<{ invited: [list: PlatformClubList] }>()

const { t } = useI18n()
const formId = useId()
const open = ref(false)
const inviting = ref(false)
const username = ref('')
const errorMessage = ref<string | null>(null)
const result = ref<AdministratorInvited | null>(null)

const ERRORS: Record<number, string> = { 400: 'users.add.invalid', 409: 'platform.clubs.administrator.conflict' }

const invite = async () => {
  if (!username.value.trim() || inviting.value) {
    return
  }
  inviting.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<AdministratorInvited>(`/platform/tenants/${props.club.id}/administrator`, { method: 'POST', body: { username: username.value.trim() } })
  inviting.value = false
  if (error.value || !data.value) {
    errorMessage.value = t(ERRORS[error.value?.statusCode ?? 0] ?? 'adminAccess.invitation.error')
    return
  }
  result.value = data.value
}

// only after closing: the list may drop this button, and the dialog with the link with it
const leave = () => {
  const clubs = result.value?.clubs
  result.value = null
  username.value = ''
  errorMessage.value = null
  if (clubs) {
    emit('invited', clubs)
  }
}
</script>
