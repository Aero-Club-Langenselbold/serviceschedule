<template>
  <AppPage :title="$t('kiosk.title')" :description="$t('kiosk.description', { user: user?.username ?? '' })" width="lg">
    <div v-if="!available" class="mb-6 space-y-3" data-kiosk-no-operation>
      <p class="text-sm text-muted">{{ $t('kiosk.operations.none') }}</p>
      <KioskOperationPicker :model-value="operation" :modules="modules" @update:model-value="choose" />
    </div>
    <UAlert
      v-else-if="operation === 'winch' && !canUseWinch"
      class="mb-6" color="warning" variant="subtle" icon="i-lucide-lock" :description="$t('kiosk.operations.winchClosed')" data-kiosk-winch-closed
    />
    <ul class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" data-kiosk-tiles>
      <li v-for="tile in tiles" :key="tile.to">
        <NuxtLink
          :to="tile.to"
          class="flex h-full min-h-32 items-center gap-5 rounded-2xl border border-default bg-default p-5 transition-colors hover:border-primary active:bg-elevated focus-visible:outline-2 focus-visible:outline-primary"
        >
          <span class="flex size-16 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
            <UIcon :name="tile.icon" class="size-8" />
          </span>
          <span class="min-w-0">
            <span class="block text-lg font-semibold text-highlighted">{{ $t(tile.label) }}</span>
            <span class="mt-1 block text-sm text-muted">{{ $t(tile.hint) }}</span>
          </span>
        </NuxtLink>
      </li>
    </ul>
  </AppPage>
</template>

<script setup lang="ts">
// Start page of the kiosk mode: large tiles for the areas of the operation chosen on the device (all without one,
// the winch book only for winch drivers). Sessions land here when no operation was chosen or the winch book of the
// winch operation is closed to them.
definePageMeta({
  help: 'login/kiosk',
  middleware: ['authenticated']
})

const { user, canUseWinch, canRunFlightOperations } = storeToRefs(useUserStore())
const { modules } = storeToRefs(useClubsStore())
const operation = useKioskOperation()
// chosen on this device and (still) used by the club
const available = computed(() => availableKioskOperations(modules.value).some(item => item.value === operation.value))
const tiles = computed(() => kioskDestinations(operation.value, canUseWinch.value, modules.value, canRunFlightOperations.value))

const choose = async (value: KioskOperation | null) => {
  if (value) {
    operation.value = value
    await navigateTo(kioskStartPath(value, canUseWinch.value, modules.value))
  }
}
</script>
