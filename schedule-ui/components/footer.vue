<template>
  <footer class="border-t border-default bg-default px-4 py-5 text-center text-xs text-muted print:hidden">
    <p>&copy; {{ build.buildYear }} {{ branding?.name ?? $t('app.name') }}</p>
    <p class="mt-1 font-mono text-[0.7rem] text-dimmed" data-testid="build-number">{{ $t('footer.build', { number: build.buildNumber }) }}</p>
  </footer>
</template>

<script setup lang="ts">
// buildYear/buildNumber are set in nuxt.config.ts when the app is built
const build = useRuntimeConfig().public
const { branding } = storeToRefs(useClubsStore())
</script>
