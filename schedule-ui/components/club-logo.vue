<template>
  <img :src="own ?? logo" :alt="$t('app.logoAlt', { club: branding?.name ?? $t('app.club') })" data-club-logo>
</template>

<script lang="ts" setup>
import logo from '~/assets/logo.png'

// The logo of the club in the header, leading home; the delivered one until the club uploads its own.
const { branding } = storeToRefs(useClubsStore())
const own = computed(() => clubPictureUrl(branding.value, 'logo'))
</script>
