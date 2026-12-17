<template>
  <section class="rounded-xl border border-default bg-default p-4" data-event-code>
    <div class="flex items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.code.title') }}</h2>
      <HelpButton topic="events/manage#code" />
    </div>
    <p class="mt-1 text-sm text-muted">{{ $t(event.status === 'RUNNING' ? 'events.code.hint' : 'events.code.hintPlanned') }}</p>
    <div class="mt-4 flex flex-col gap-4 sm:flex-row sm:items-center">
      <!-- eslint-disable-next-line vue/no-v-html -- generated from our own address -->
      <div v-if="code" class="mx-auto w-40 shrink-0 rounded-lg border border-default bg-white p-2 sm:mx-0" role="img" :aria-label="$t('events.code.qrCode')" data-event-qr v-html="svg" />
      <div class="min-w-0 flex-1 space-y-3">
        <p v-if="code" class="text-center font-mono text-2xl font-semibold tracking-widest text-highlighted select-all sm:text-left" data-code>{{ formatJoinCode(code) }}</p>
        <div class="flex flex-wrap justify-center gap-2 sm:justify-start">
          <template v-if="code">
            <UButton icon="i-lucide-maximize" :label="$t('events.code.show')" data-show-code @click="large = true" />
            <UButton color="neutral" variant="outline" icon="i-lucide-link" :label="$t('events.code.copy')" data-copy-code @click="copy" />
            <UButton color="neutral" variant="outline" icon="i-lucide-download" :label="$t('events.code.download')" @click="download" />
          </template>
          <UButton color="neutral" variant="outline" icon="i-lucide-refresh-cw" :label="$t('events.code.renew')" data-renew-code @click="renewOpen = true" />
        </div>
      </div>
    </div>

    <UModal v-model:open="large" fullscreen :title="event.name" :description="$t('events.code.scan')">
      <template #body>
        <div class="flex min-h-full flex-col items-center justify-center gap-6" data-code-large>
          <!-- eslint-disable-next-line vue/no-v-html -- generated from our own address -->
          <div class="w-full max-w-[min(90vw,60vh)] bg-white p-2 [&>svg]:h-auto [&>svg]:w-full" role="img" :aria-label="$t('events.code.qrCode')" v-html="svg" />
          <p class="font-mono text-4xl font-semibold tracking-widest text-highlighted sm:text-6xl">{{ formatJoinCode(code ?? '') }}</p>
        </div>
      </template>
    </UModal>

    <UModal v-model:open="renewOpen" :title="$t('events.code.renewTitle')">
      <template #body>
        <p class="text-sm text-default">{{ $t('events.code.renewText') }}</p>
        <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="renewOpen = false" />
          <UButton icon="i-lucide-refresh-cw" :label="$t('events.code.renew')" :loading="renewing" data-confirm-renew @click="renew" />
        </div>
      </template>
    </UModal>
  </section>
</template>

<script lang="ts" setup>
import QRCode from 'qrcode'
import type { EventDetail } from '~/types/event'

/** The code and QR code to join an event: to show in the room, to copy or to replace. */
const props = defineProps<{ event: EventDetail }>()
const emit = defineEmits<{ saved: [event: EventDetail] }>()

const { t } = useI18n()
const toast = useToast()
const userStore = useUserStore()

const code = computed(() => props.event.management!.joinCode)
const url = computed(() => code.value ? joinUrl(code.value, clubOfToken(userStore.session?.token)) : null)
const svg = ref('')
const large = ref(false)
const renewOpen = ref(false)
const renewing = ref(false)

watch(url, async (target) => {
  svg.value = target ? await QRCode.toString(target, { type: 'svg', margin: 1, errorCorrectionLevel: 'M' }) : ''
}, { immediate: true })

const copy = async () => {
  try {
    await navigator.clipboard.writeText(url.value!)
    toast.add({ title: t('events.code.copied'), icon: 'i-lucide-circle-check', color: 'primary' })
  } catch {
    toast.add({ title: t('events.code.copyError'), icon: 'i-lucide-bomb', color: 'error' })
  }
}

const download = async () => {
  const link = document.createElement('a')
  link.href = await QRCode.toDataURL(url.value!, { margin: 2, width: 1024, errorCorrectionLevel: 'M' })
  link.download = `qr-${code.value}.png`
  link.click()
}

const renew = async () => {
  renewing.value = true
  const { data, error } = await useAPI<EventDetail>(`/events/${props.event.id}/code`, { method: 'POST' })
  renewing.value = false
  renewOpen.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  emit('saved', data.value)
  toast.add({ title: t('events.code.renewed'), icon: 'i-lucide-circle-check', color: 'primary' })
}
</script>
