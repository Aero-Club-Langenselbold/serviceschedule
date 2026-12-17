<template>
  <div
    class="flex flex-wrap items-center gap-x-3 gap-y-1 rounded-lg border px-4 py-3" :class="urgent ? 'border-warning text-warning' : 'border-default bg-elevated text-highlighted'"
    data-poll-countdown :data-urgent="urgent"
  >
    <UIcon :name="urgent ? 'i-lucide-alarm-clock' : 'i-lucide-timer'" class="size-5 shrink-0" />
    <span class="text-sm font-medium">{{ $t(remaining ? 'events.polls.countdown.label' : 'events.polls.countdown.over') }}</span>
    <span v-if="remaining" role="timer" class="text-2xl font-semibold tabular-nums">{{ clock }}</span>
    <p class="sr-only" aria-live="polite">{{ announcement }}</p>
  </div>
</template>

<script lang="ts" setup>
/** The time left by the clock of the server. Read out only twice: shortly before the end and when it is over. */
const props = defineProps<{ closesAt: string, offset: number }>()
const emit = defineEmits<{ over: [] }>()

const { t } = useI18n()
const URGENT_SECONDS = 30

const now = ref(Date.now())
const timer = setInterval(() => { now.value = Date.now() }, 250)
onBeforeUnmount(() => clearInterval(timer))

const remaining = computed(() => Math.max(0, Math.ceil((Date.parse(props.closesAt) - now.value - props.offset) / 1000)))
const urgent = computed(() => remaining.value <= URGENT_SECONDS)
const clock = computed(() => {
  const two = (value: number) => String(value).padStart(2, '0')
  const [hours, minutes, seconds] = [Math.floor(remaining.value / 3600), Math.floor(remaining.value / 60) % 60, remaining.value % 60]
  return hours ? `${hours}:${two(minutes)}:${two(seconds)}` : `${minutes}:${two(seconds)}`
})

const announcement = ref('')
watch(urgent, (isUrgent) => { announcement.value = isUrgent ? t('events.polls.countdown.soon') : '' })
watch(() => !remaining.value, (over) => {
  if (!over) return
  announcement.value = t('events.polls.countdown.over')
  emit('over')
}, { immediate: true })
</script>
