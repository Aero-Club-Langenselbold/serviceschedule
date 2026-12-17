<template>
  <div>
    <div class="flex flex-wrap items-center gap-2">
      <UBadge :color="({ DRAFT: 'neutral', OPEN: 'success', CLOSED: 'neutral' } as const)[poll.status]" variant="subtle" data-poll-status>{{ $t(`events.polls.status.${poll.status}`) }}</UBadge>
      <UBadge color="neutral" variant="outline" :icon="poll.type === 'ANONYMOUS' ? 'i-lucide-eye-off' : 'i-lucide-users'">{{ $t(`events.polls.type.${poll.type}`) }}</UBadge>
    </div>
    <h3 class="mt-2 text-lg font-semibold text-highlighted wrap-anywhere">{{ poll.question }}</h3>
    <p v-if="poll.description" class="mt-1 text-sm whitespace-pre-line text-default wrap-anywhere">{{ poll.description }}</p>
    <p v-if="poll.closedAt" class="mt-1 text-sm text-muted" data-poll-closed>{{ $t(`events.polls.closed.${poll.closeReason}`, { time: formatInstant(poll.closedAt, true) }) }}</p>
  </div>
</template>

<script lang="ts" setup>
import type { Poll } from '~/types/poll'

/** What members and administrators see of every poll. */
defineProps<{ poll: Poll }>()

const { formatInstant } = useEvents()
</script>
