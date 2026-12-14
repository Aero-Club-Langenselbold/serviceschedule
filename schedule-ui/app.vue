<template>
  <UApp>
    <NuxtLayout>
      <NuxtPage />
    </NuxtLayout>
  </UApp>
</template>

<script setup lang="ts">
const { setLocale } = useI18n()
const localeStore = useLocaleStore()
const { getUserLocale, validate } = localeStore

await validate()
setLocale(getUserLocale())

useClubBranding()
</script>
