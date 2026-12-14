<template>
  <div class="space-y-4">
    <UFormField :label="$t('adminAccess.invitation.link')" :help="$t('adminAccess.invitation.validUntil', { date: validUntil })" :error="copyFailed ? $t('adminAccess.invitation.copyError') : undefined">
      <div class="flex flex-col gap-2 sm:flex-row">
        <UInput :model-value="link" readonly class="w-full" :ui="{ base: 'font-mono text-xs' }" data-invitation-link @focus="($event.target as HTMLInputElement).select()" />
        <UButton
          class="shrink-0 justify-center" :icon="copied ? 'i-lucide-check' : 'i-lucide-copy'"
          :label="copied ? $t('adminAccess.invitation.copied') : $t('adminAccess.invitation.copy')" data-copy-invitation @click="copy"
        />
      </div>
    </UFormField>
    <UAlert color="warning" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('adminAccess.invitation.once')" />
  </div>
</template>

<script lang="ts" setup>
import type { AdminInvitation } from '~/types/admin-access'

/** A one-time link to pass on, shown only once: whoever renders it forgets it when the dialog closes. */
const props = defineProps<{ invitation: AdminInvitation }>()

const { locale } = useI18n()
const copied = ref(false)
const copyFailed = ref(false)

const link = computed(() => adminSetupUrl(props.invitation.token))
const validUntil = computed(() => new Date(props.invitation.expiresAt).toLocaleString(locale.value, { dateStyle: 'medium', timeStyle: 'short' }))

const copy = async () => {
  try {
    await navigator.clipboard.writeText(link.value)
    copied.value = true
    copyFailed.value = false
  } catch {
    // no clipboard (http, permission): the link can be selected in the field
    copyFailed.value = true
  }
}
</script>
