<template>
  <div class="space-y-4" data-authenticator-setup>
    <p class="text-sm text-muted">{{ $t('adminAccess.scan') }}</p>
    <!-- eslint-disable-next-line vue/no-v-html -- generated from the otpauth link -->
    <div class="mx-auto w-48 rounded-lg border border-default bg-white p-2" role="img" :aria-label="$t('adminAccess.qrCode')" data-authenticator-qr v-html="svg" />
    <div class="text-center text-sm">
      <p class="text-muted">{{ $t('adminAccess.manual') }}</p>
      <code class="mt-1 block font-mono break-all text-highlighted select-all" data-authenticator-secret>{{ enrolment.secret.replace(/(.{4})(?=.)/g, '$1 ') }}</code>
    </div>
    <UFormField :label="$t('adminAccess.firstCode')" :help="$t('adminAccess.firstCodeHint')">
      <UInput v-model="code" type="text" inputmode="numeric" autocomplete="one-time-code" maxlength="7" trailing-icon="i-lucide-key" class="w-full" data-authenticator-code />
    </UFormField>
  </div>
</template>

<script lang="ts" setup>
import QRCode from 'qrcode'
import type { AdminEnrolment } from '~/types/admin-access'

/** Connects an authenticator app: QR code, the secret to type in and the first code (v-model), which proves it works. */
const props = defineProps<{ enrolment: AdminEnrolment }>()
const code = defineModel<string>({ default: '' })

const svg = ref('')
watch(() => props.enrolment.uri, async (uri) => {
  svg.value = await QRCode.toString(uri, { type: 'svg', margin: 1, errorCorrectionLevel: 'M' })
}, { immediate: true })
</script>
