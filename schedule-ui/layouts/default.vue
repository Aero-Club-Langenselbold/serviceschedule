<template>
  <div class="flex min-h-dvh flex-col">
    <KioskHeader v-if="isKiosk" />
    <NavMenu v-else />
    <main class="flex-1">
      <slot />
    </main>
    <Footer />
    <ClubWorkBanner />
    <AchievementToaster />
    <HelpPanel />
  </div>
</template>

<script lang="ts" setup>
// HelpPanel: the help next to the page, opened by every "?" (HelpButton).
// AchievementToaster: the big toast for new trophies, also in kiosk sessions (does nothing while the feature is off).
// The kiosk mode (shared tablet) has its own header and larger touch targets, see assets/css/main.css.
const userStore = useUserStore()
const { isKiosk, isLoggedIn } = storeToRefs(userStore)

// whether the winch book is open to the user (winch drivers) changes with the services of the member: asked on start
onMounted(() => {
  if (isLoggedIn.value) {
    userStore.refreshWinchAccess()
    userStore.refreshOperationsAccess()
  }
})

useHead({
  htmlAttrs: {
    'data-kiosk': computed(() => isKiosk.value ? 'true' : undefined)
  }
})
</script>
