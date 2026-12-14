<template>
  <UModal v-model:open="open" :title="$t(admin ? 'users.add.adminTitle' : 'users.add.title')" @after:leave="clear">
    <template #actions>
      <HelpButton topic="members/users#add" dialog />
    </template>
    <UButton icon="i-lucide-user-plus" :variant="admin ? 'outline' : 'solid'" :label="$t(admin ? 'users.add.adminTitle' : 'users.add.title')" data-add-user />
    <template #body>
      <form id="user-add" class="space-y-5" @submit.prevent="add">
        <Messages :error-message="errorMessage" :success-message="null" />
        <UFormField :label="$t('users.add.email')" :help="$t(asAdmin ? 'users.add.adminHint' : 'users.add.memberHint')" required>
          <UInput v-model="username" type="email" maxlength="50" autocomplete="off" class="w-full" data-add-user-email />
        </UFormField>
        <UCheckbox v-if="!admin" v-model="asAdmin" :label="$t('users.add.asAdmin')" data-add-user-admin />
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="user-add" icon="i-lucide-user-plus" :label="$t('users.add.submit')" :loading="adding" :disabled="!username.trim()" data-add-user-submit />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { UserOverview } from '~/types/user'

/** Adds somebody as user before they sign in for the first time: a member of the member list or an administrator. */
const props = defineProps<{ /** only for administrators */ admin?: boolean }>()
const emit = defineEmits<{ added: [user: UserOverview] }>()

const { t } = useI18n()
const toast = useToast()
const open = ref(false)
const adding = ref(false)
const username = ref('')
const asAdmin = ref(props.admin)
const errorMessage = ref<string | null>(null)

const clear = () => {
  username.value = ''
  asAdmin.value = props.admin
  errorMessage.value = null
}

const add = async () => {
  if (!username.value.trim() || adding.value) {
    return
  }
  adding.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<UserOverview>('/user', { method: 'POST', body: { username: username.value.trim(), admin: asAdmin.value } })
  adding.value = false
  if (error.value || !data.value) {
    const status = error.value?.statusCode
    errorMessage.value = t(status === 409 ? 'users.add.exists' : status !== 400 ? 'users.add.error' : asAdmin.value ? 'users.add.invalid' : 'users.add.noMember')
    return
  }
  toast.add({ title: t(asAdmin.value ? 'users.add.adminAdded' : 'users.add.added'), icon: 'i-lucide-circle-check', color: 'primary' })
  open.value = false
  emit('added', data.value)
}
</script>
