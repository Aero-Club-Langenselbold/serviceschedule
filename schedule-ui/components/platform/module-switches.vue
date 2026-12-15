<template>
  <ul class="divide-y divide-default rounded-lg border border-default">
    <li v-for="module in CLUB_MODULES" :key="module" class="px-3 py-2.5">
      <USwitch
        :model-value="chosen.includes(module)" :label="$t(`settings.club.moduleNames.${module}`)" :description="$t(`platform.modules.hints.${module}`)"
        :data-module="module" @update:model-value="toggle(module, $event)"
      />
    </li>
  </ul>
</template>

<script lang="ts" setup>
import type { ClubModule } from '~/composables/useModules'

/** Every module with a switch, for a new club (none preselected) and for changing the ones of a club. */
const chosen = defineModel<ClubModule[]>({ required: true })

const toggle = (module: ClubModule, on: boolean) => {
  chosen.value = CLUB_MODULES.filter(item => item === module ? on : chosen.value.includes(item))
}
</script>
