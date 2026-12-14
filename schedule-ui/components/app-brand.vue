<template>
  <p class="mb-1 text-sm text-muted" data-app-brand>{{ [$t('app.name'), branding?.name].filter(Boolean).join(' · ') }}</p>
</template>

<script lang="ts" setup>
// What somebody signs in to: the application and, once it is known, the club.
const { branding } = storeToRefs(useClubsStore())
</script>
