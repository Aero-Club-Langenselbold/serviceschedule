<template>
  <section v-if="motions.length" class="rounded-xl border border-default bg-default p-4" data-event-motions>
    <div class="flex items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.motions.title') }}</h2>
      <HelpButton topic="events/overview#motions" />
    </div>
    <ul class="mt-4 space-y-4">
      <li v-for="motion in motions" :key="motion.id" class="rounded-lg border border-default p-4" :data-motion="motion.id">
        <EventMotionItem :event-id="eventId" :motions="motions" :motion="motion" />
      </li>
    </ul>
  </section>
</template>

<script lang="ts" setup>
import type { Motion } from '~/types/poll'

/** The motions for participants, who see them like the polls. */
defineProps<{ eventId: string, motions: Motion[] }>()
</script>
