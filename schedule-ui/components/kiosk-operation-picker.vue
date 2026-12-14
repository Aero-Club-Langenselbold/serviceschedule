<template>
  <!-- large touch targets: the operation the device is used for (winch, flight, workshop); side by side only where the names fit -->
  <div class="@container">
    <div role="radiogroup" :aria-label="$t('kiosk.operations.label')" class="grid gap-2 @lg:grid-cols-3" data-kiosk-operations>
      <button
        v-for="item in availableKioskOperations(modules)"
        :key="item.value"
        type="button"
        role="radio"
        :aria-checked="model === item.value"
        :data-kiosk-operation="item.value"
        class="flex items-center gap-3 rounded-xl border p-3 text-left transition-colors focus-visible:outline-2 focus-visible:outline-primary @lg:flex-col @lg:items-start"
        :class="model === item.value ? 'border-primary bg-primary/10' : 'border-default bg-default hover:border-primary active:bg-elevated'"
        @click="model = item.value"
      >
        <UIcon :name="item.icon" class="size-7 shrink-0" :class="model === item.value ? 'text-primary' : 'text-muted'" />
        <span class="min-w-0">
          <span class="block font-semibold text-highlighted">{{ $t(item.label) }}</span>
          <span class="block text-xs text-muted">{{ $t(item.hint) }}</span>
        </span>
      </button>
    </div>
  </div>
</template>

<script lang="ts" setup>
// Picks the operation of a kiosk tablet; the caller keeps it (useKioskOperation stores it in the cookie of the device).
const model = defineModel<KioskOperation | null>({ default: null })
// only the operations of the modules the club uses; all while they are unknown
defineProps<{ modules?: string[] | null }>()
</script>
