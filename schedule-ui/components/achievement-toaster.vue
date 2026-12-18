<template>
  <!--
    In body, above everything: Nuxt UI makes the app root an isolated stacking context and renders modals and
    slideovers into body, so inside the app the toast would always stay behind an open modal.
  -->
  <Teleport to="body">
  <div class="pointer-events-none fixed inset-x-0 bottom-4 z-[2147483647] flex justify-center px-4 sm:bottom-8" aria-live="polite" data-achievement-toaster>
    <Transition
      mode="out-in"
      enter-active-class="transition duration-500 ease-out motion-reduce:transition-none"
      enter-from-class="translate-y-6 scale-95 opacity-0"
      leave-active-class="transition duration-200 ease-in motion-reduce:transition-none"
      leave-to-class="translate-y-2 opacity-0"
    >
      <div
        v-if="current" :key="current.key ?? current.position" role="status" :data-achievement-toast="current.key"
        class="pointer-events-auto w-full max-w-md overflow-hidden rounded-2xl border border-default bg-default shadow-2xl"
        @mouseenter="pause" @mouseleave="resume" @focusin="pause" @focusout="resume" @pointerdown.stop
      >
        <div class="h-1.5" :class="rarityStripe(current.rarity)" />
        <div class="flex items-start gap-4 p-4 sm:p-5">
          <span class="flex size-16 shrink-0 items-center justify-center rounded-full ring-2 motion-safe:animate-[bounce_1s_ease-in-out_1]" :class="rarityMedal(current.rarity)">
            <UIcon :name="current.icon ?? 'i-lucide-trophy'" class="size-8" />
          </span>
          <div class="min-w-0 flex-1">
            <p class="flex items-center gap-1.5 text-xs font-semibold tracking-wide text-primary uppercase">
              <UIcon name="i-lucide-trophy" class="size-3.5" />
              {{ $t('achievements.toast.unlocked') }}
            </p>
            <p class="mt-1 text-lg leading-snug font-semibold text-highlighted" data-achievement-toast-name>{{ current.name }}</p>
            <p class="mt-0.5 text-sm text-muted">{{ current.description }}</p>
            <div class="mt-2 flex flex-wrap items-center gap-2">
              <UBadge :color="rarityColor(current.rarity)" variant="subtle" :label="rarityLabel(current.rarity)" />
              <span class="text-xs text-muted">{{ $t('achievements.percentOfUsers', { percent: formatPercent(current.percent) }) }}</span>
            </div>
          </div>
          <UButton
            color="neutral" variant="ghost" icon="i-lucide-x" class="-mt-1 -mr-1 shrink-0" :aria-label="$t('achievements.toast.close')"
            data-achievement-toast-close @click="dismiss"
          />
        </div>
        <div class="flex items-center justify-between gap-2 border-t border-default bg-elevated/50 px-4 py-2 sm:px-5">
          <span class="text-xs text-muted">{{ queue.length ? $t('achievements.toast.more', queue.length) : '' }}</span>
          <UButton
            color="primary" variant="link" size="sm" trailing-icon="i-lucide-arrow-right" :label="$t('achievements.toast.open')"
            data-achievement-toast-open @click="openOverview"
          />
        </div>
      </div>
    </Transition>
  </div>
  </Teleport>
</template>

<script lang="ts" setup>
import type { AchievementItem } from '~/types/achievement'

/**
 * The big toast for newly unlocked trophies. It looks for them on start, on every page change, right after every
 * action that changed something (plugins/api.ts) and once a minute; several are shown one after the other. A trophy
 * counts as seen once it is shown, so it does not come again (also not on other devices). Every trophy plays a short
 * fanfare, longer the rarer it is (useAchievements.ts). Pointer presses stop at the toast, so closing it does not count
 * as a click outside an open modal (which would close the modal too).
 */
const props = withDefaults(defineProps<{
  /** how long a trophy stays without interaction */
  displayMs?: number
}>(), { displayMs: 8_000 })
const REFRESH_MS = 60_000

const route = useRoute()
const { achievementsEnabled, rarityColor, rarityMedal, rarityStripe, rarityLabel, formatPercent } = useAchievements()
const achievementCheck = useAchievementCheck()

const current = ref<AchievementItem | null>(null)
const queue = ref<AchievementItem[]>([])
const shown = new Set<string>()
let hideTimer: ReturnType<typeof setTimeout> | undefined
let loading = false

const check = async () => {
  // in a hidden tab the toast would pass unseen, it waits until somebody looks at the page again
  if (!achievementsEnabled.value || loading || document.hidden) {
    return
  }
  loading = true
  const { data, error } = await useAPI<AchievementItem[]>('/achievements/unseen', { method: 'GET' })
  loading = false
  if (error.value || !Array.isArray(data.value)) {
    return
  }
  for (const item of data.value) {
    if (item.key && !shown.has(item.key)) {
      shown.add(item.key)
      queue.value.push(item)
    }
  }
  showNext()
}

const startTimer = () => {
  clearTimeout(hideTimer)
  hideTimer = setTimeout(dismiss, props.displayMs)
}

function showNext() {
  if (current.value || !queue.value.length) {
    return
  }
  const next = queue.value.shift()!
  current.value = next
  playAchievementSound(next.rarity)
  useAPI(`/achievements/${next.key}/seen`, { method: 'PUT' })
  startTimer()
}

function dismiss() {
  clearTimeout(hideTimer)
  current.value = null
  nextTick(showNext)
}

// stays while the pointer or the keyboard focus is on it
const pause = () => clearTimeout(hideTimer)
const resume = () => {
  if (current.value) {
    startTimer()
  }
}

// the overview shows the waiting ones as well, so they count as seen too
const openOverview = async () => {
  queue.value.forEach(item => useAPI(`/achievements/${item.key}/seen`, { method: 'PUT' }))
  queue.value = []
  dismiss()
  await navigateTo('/achievements')
}

let checkTimer: ReturnType<typeof setTimeout> | undefined
watch(achievementCheck, () => {
  clearTimeout(checkTimer)
  checkTimer = setTimeout(check, 300)
})
watch(() => route.fullPath, check)
watch(achievementsEnabled, (enabled) => {
  if (enabled) {
    check()
  } else {
    queue.value = []
    current.value = null
  }
})

let interval: ReturnType<typeof setInterval> | undefined
onMounted(() => {
  unlockAchievementSound()
  check()
  interval = setInterval(check, REFRESH_MS)
  document.addEventListener('visibilitychange', check)
})
onBeforeUnmount(() => {
  clearInterval(interval)
  document.removeEventListener('visibilitychange', check)
  clearTimeout(hideTimer)
  clearTimeout(checkTimer)
})

defineExpose({ check })
</script>
