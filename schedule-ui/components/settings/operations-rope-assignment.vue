<template>
  <UCard :ui="{ root: 'rounded-xl' }" data-rope-assignment>
    <template #header>
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.operations.ropeAssignment') }}</h2>
          <HelpButton topic="operations/operations-settings#ropes" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.operations.ropeAssignmentHint') }}</p>
      </div>
    </template>
    <p v-if="!settings.ropes.length" class="text-sm text-muted">{{ $t('settings.operations.noRopes') }}</p>
    <p v-else-if="!settings.ropePositions.length" class="text-sm text-muted">{{ $t('settings.operations.noPositions') }}</p>
    <form v-else class="space-y-4" @submit.prevent="save">
      <USwitch v-model="follow" :label="$t('settings.operations.followDirection')" :description="$t('settings.operations.followDirectionHint')" data-follow-direction />
      <p v-if="follow && !settings.directions.length" class="text-sm text-warning">{{ $t('settings.operations.noDirectionsForRopes') }}</p>
      <div class="overflow-x-auto">
        <table class="w-full text-sm">
          <thead>
            <tr class="text-left text-muted">
              <th class="py-2 pr-3 font-medium">{{ $t('settings.operations.rope') }}</th>
              <th class="py-2 pr-3 font-medium">{{ follow ? $t('settings.operations.countedAt') : $t('settings.operations.position') }}</th>
              <th v-for="direction in follow ? settings.directions : []" :key="direction.id" class="py-2 pr-3 font-medium">
                {{ $t('settings.operations.inDirection', { direction: direction.name }) }}
              </th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="rope in settings.ropes" :key="rope.id" class="border-t border-default" :data-rope="rope.name">
              <td class="py-2 pr-3 font-medium text-highlighted">{{ rope.name }}</td>
              <td class="py-2 pr-3">
                <USelect
                  v-model="fixed[rope.id]" :items="positionItems" class="w-40"
                  :aria-label="follow ? $t('settings.operations.countedAt') : $t('settings.operations.position')" data-fixed-position
                />
              </td>
              <td v-for="direction in follow ? settings.directions : []" :key="direction.id" class="py-2 pr-3">
                <USelect
                  v-model="byDirection[direction.id]![rope.id]" :items="positionItems" class="w-40"
                  :aria-label="$t('settings.operations.inDirection', { direction: direction.name })" :data-direction-position="direction.name"
                />
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-if="follow" class="text-sm text-muted" data-counted-at-hint>{{ $t('settings.operations.countedAtHint') }}</p>
      <p v-if="twice" class="text-sm text-error" data-position-twice>{{ $t('settings.operations.positionTwice') }}</p>
      <div class="flex justify-end">
        <UButton type="submit" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" :disabled="twice" data-rope-assignment-save />
      </div>
    </form>
  </UCard>
</template>

<script lang="ts" setup>
import type { OperationsSettings, RopeAssignment } from '~/types/flight-operations'
import { NO_SELECTION } from '~/composables/useMaintenance'

/**
 * Where the ropes of the winch lie ("links", "rechts"): one position for each rope, which its launches and incidents
 * belong to. When the names follow the operating direction, the rope chosen for a position in a direction only gives it
 * its name there. The flight operations and the winch book then name the rope after its
 * position, e.g. "Seil links (Stoffseil)".
 */
const props = defineProps<{ settings: OperationsSettings }>()
const emit = defineEmits<{ changed: [settings: OperationsSettings] }>()

const { t } = useI18n()
const toast = useToast()

const follow = ref(false)
const fixed = ref<Record<string, string>>({})
const byDirection = ref<Record<string, Record<string, string>>>({})
const saving = ref(false)

const positionItems = computed(() => [
  { label: t('settings.operations.nowhere'), value: NO_SELECTION },
  ...props.settings.ropePositions.map(position => ({ label: position.name, value: position.id }))
])

const toMap = (assignments: RopeAssignment[]) => Object.fromEntries(assignments.map(assignment => [assignment.ropeId, assignment.positionId ?? NO_SELECTION]))
const withEveryRope = (map: Record<string, string>) => Object.fromEntries(props.settings.ropes.map(rope => [rope.id, map[rope.id] ?? NO_SELECTION]))

watch(() => props.settings, (settings) => {
  follow.value = settings.ropePositionsFollowDirection
  fixed.value = withEveryRope(Object.fromEntries(settings.ropes.map(rope => [rope.id, rope.positionId ?? NO_SELECTION])))
  byDirection.value = Object.fromEntries(settings.directions.map(direction => [direction.id, withEveryRope(toMap(direction.ropes))]))
}, { immediate: true })

const usedTwice = (map: Record<string, string>) => {
  const used = Object.values(map).filter(value => value !== NO_SELECTION)
  return new Set(used).size !== used.length
}
const twice = computed(() => usedTwice(fixed.value) || (follow.value && Object.values(byDirection.value).some(usedTwice)))

const toList = (map: Record<string, string>): RopeAssignment[] =>
  Object.entries(map).map(([ropeId, positionId]) => ({ ropeId, positionId: positionId === NO_SELECTION ? null : positionId }))

const save = async () => {
  saving.value = true
  const { data, error } = await useAPI<OperationsSettings>('/operations/settings/rope-assignment', {
    method: 'PUT',
    body: {
      followDirection: follow.value,
      fixed: toList(fixed.value),
      directions: Object.entries(byDirection.value).map(([directionId, map]) => ({ directionId, ropes: toList(map) }))
    }
  })
  saving.value = false
  if (error.value) {
    toast.add({ title: t('settings.operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  emit('changed', data.value as OperationsSettings)
  toast.add({ title: t('settings.operations.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
}
</script>
