<template>
  <div />
</template>

<script lang="ts" setup>
// The winch book settings moved into a tab of the settings page; old links and bookmarks lead there.
definePageMeta({
  redirect: { path: '/settings', query: { tab: 'winch' } }
})
</script>
