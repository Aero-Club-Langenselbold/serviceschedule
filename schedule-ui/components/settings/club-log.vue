<template>
  <UCard :ui="{ root: 'rounded-xl' }" data-club-log>
    <div class="space-y-4">
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.clubLog.title') }}</h2>
          <HelpButton topic="settings/administration#log" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.clubLog.description') }}</p>
      </div>
      <USwitch v-model="requests" :label="$t('settings.clubLog.requests')" data-log-requests />
      <AuditLogTable :url="`/tenant/current/audit-log?requests=${requests}`" />
    </div>
  </UCard>
</template>

<script lang="ts" setup>
/** Administrators see what super administrators did with and in their club, on request every single access. */
const requests = ref(false)
</script>
