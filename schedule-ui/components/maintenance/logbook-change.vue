<template>
  <section class="space-y-2" data-entry-change>
    <h3 class="text-sm font-semibold text-highlighted">{{ $t(isLoss ? 'maintenance.logbook.changes.lost' : 'maintenance.logbook.changes.changed') }}</h3>
    <ul class="divide-y divide-default rounded-lg border border-default">
      <li v-for="(line, index) in change.lines" :key="index" class="flex items-start gap-3 px-3 py-2 text-sm" :data-change-line="line.field">
        <!-- an item of a list deleted with its record (checklist of today, task): the text and how far it was checked -->
        <template v-if="line.field === 'item' && hasResults">
          <span class="min-w-0 flex-1 text-highlighted [overflow-wrap:anywhere]">{{ line.before }}</span>
          <UBadge :color="line.after ? (line.after === 'NOT_OK' ? 'error' : 'success') : 'neutral'" variant="subtle" size="sm" class="shrink-0">
            {{ logbookChangeResult(change.action, line.after) }}
          </UBadge>
        </template>
        <!-- an item removed or added -->
        <template v-else-if="line.field === 'item'">
          <UIcon
            :name="line.after === null ? 'i-lucide-minus' : 'i-lucide-plus'" class="mt-0.5 size-4 shrink-0"
            :class="line.after === null ? 'text-error' : 'text-success'"
          />
          <span
            class="min-w-0 flex-1 [overflow-wrap:anywhere]"
            :class="line.after === null && !isLoss ? 'text-muted line-through' : 'text-highlighted'"
          >{{ line.after ?? line.before }}</span>
        </template>
        <!-- a field: before → after, or only what it was -->
        <template v-else>
          <span class="w-28 shrink-0 text-muted">{{ $t(`maintenance.logbook.changes.fields.${line.field}`) }}</span>
          <span class="min-w-0 flex-1 whitespace-pre-line text-highlighted [overflow-wrap:anywhere]">
            <template v-if="line.before !== null && line.after !== null">
              <span class="text-muted line-through">{{ logbookChangeValue(change.action, line.field, line.before) }}</span>
              → {{ logbookChangeValue(change.action, line.field, line.after) }}
            </template>
            <template v-else>{{ logbookChangeValue(change.action, line.field, line.after ?? line.before) }}</template>
          </span>
        </template>
      </li>
    </ul>
  </section>
</template>

<script lang="ts" setup>
import type { LogbookChangeAction, LogbookChangeLine } from '~/types/maintenance'

/** The lines of a record of a change in the logbook (entries of the kind CHANGE). */
const props = defineProps<{ change: { action: LogbookChangeAction, lines: LogbookChangeLine[] } }>()

const { logbookChangeValue, logbookChangeResult } = useMaintenance()

/** Deleted or discarded: the lines say what was there, not what changed. */
const isLoss = computed(() => props.change.action !== 'CHECKLIST_CHANGED')
/** The items carry how far they were checked. */
const hasResults = computed(() => props.change.action === 'CHECKLIST_DISCARDED' || props.change.action === 'TASK_DELETED')
</script>
