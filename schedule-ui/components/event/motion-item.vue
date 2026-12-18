<template>
  <div>
    <div class="flex flex-wrap items-center gap-2">
      <h3 class="font-semibold text-highlighted wrap-anywhere" data-motion-title>{{ motionLabel(motions, motion.id) }}</h3>
      <UBadge v-if="motion.locked" color="neutral" variant="subtle" icon="i-lucide-lock" data-motion-locked>{{ $t('events.motions.locked') }}</UBadge>
    </div>
    <p v-if="motion.movers.length" class="mt-1 text-sm text-muted wrap-anywhere" data-motion-movers>
      {{ $t('events.motions.movers', { names: motion.movers.map(mover => mover.name).join('; ') }) }}
    </p>
    <p v-if="motion.description" class="mt-2 text-sm whitespace-pre-line text-default wrap-anywhere" data-motion-description>{{ motion.description }}</p>
    <div v-if="motion.url || motion.file" class="mt-3 flex flex-wrap gap-2">
      <UButton
        v-if="motion.url" :to="motion.url" target="_blank" external size="sm" color="neutral" variant="outline" icon="i-lucide-external-link" :label="$t('events.motions.openLink')"
        data-motion-link
      />
      <UButton
        v-if="motion.file" size="sm" color="neutral" variant="outline" icon="i-lucide-file-down" :label="motion.file.name ?? $t('events.motions.download')" :loading="loading"
        class="max-w-full" :ui="{ label: 'truncate' }" data-motion-download @click="download"
      />
    </div>
  </div>
</template>

<script lang="ts" setup>
import type { Motion } from '~/types/poll'

/** One motion as everybody who sees it reads it: title, movers, text, link and file. */
const props = defineProps<{ eventId: string, motions: Motion[], motion: Motion }>()

const { motionLabel, downloadMotion } = useMotions()
const loading = ref(false)
const download = async () => {
  loading.value = true
  await downloadMotion(props.eventId, props.motions, props.motion)
  loading.value = false
}
</script>
