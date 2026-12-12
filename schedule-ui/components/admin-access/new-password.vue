<template>
  <div class="space-y-4" data-new-password>
    <UFormField :label="label" :help="$t('adminAccess.passwordHint', { count: ADMIN_PASSWORD_MIN_LENGTH })" :error="tooWeak ? $t('adminAccess.passwordInvalid', { count: ADMIN_PASSWORD_MIN_LENGTH }) : undefined">
      <UInput v-model="password" :type="show ? 'text' : 'password'" autocomplete="new-password" :ui="{ trailing: 'pe-1' }" class="w-full" data-password>
        <template #trailing>
          <UButton
            color="neutral" variant="link" size="sm" :icon="show ? 'i-lucide-eye-off' : 'i-lucide-eye'"
            :aria-label="show ? $t('common.hidePassword') : $t('common.showPassword')" :aria-pressed="show" @click="show = !show"
          />
        </template>
      </UInput>
    </UFormField>
    <UFormField :label="$t('adminAccess.confirmPassword')" :error="mismatch ? $t('adminAccess.mismatch') : undefined">
      <UInput v-model="confirmation" :type="show ? 'text' : 'password'" autocomplete="new-password" class="w-full" data-password-confirm />
    </UFormField>
  </div>
</template>

<script lang="ts" setup>
/** A new password typed twice: the model is the password once it is valid and confirmed, else empty. */
defineProps<{ label: string }>()
const model = defineModel<string>({ default: '' })
// something was typed, valid or not
const touched = defineModel<boolean>('touched', { default: false })

const password = ref('')
const confirmation = ref('')
const show = ref(false)

const tooWeak = computed(() => password.value !== '' && !isAdminPassword(password.value))
const mismatch = computed(() => confirmation.value !== '' && confirmation.value !== password.value)

watch([password, confirmation], () => {
  model.value = isAdminPassword(password.value) && confirmation.value === password.value ? password.value : ''
  touched.value = password.value !== '' || confirmation.value !== ''
})
</script>
