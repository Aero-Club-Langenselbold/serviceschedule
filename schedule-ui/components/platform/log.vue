<template>
  <div data-platform-log>
    <p class="mb-4 text-sm text-muted">{{ $t('platform.log.description') }}</p>
    <AuditLogTable url="/platform/audit-log" club />
  </div>
</template>
