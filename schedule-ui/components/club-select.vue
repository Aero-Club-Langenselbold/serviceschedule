<template>
  <UFormField :label="$t('login.club.label')" :help="help">
    <USelect v-model="model" :items="items" :placeholder="$t('login.club.placeholder')" icon="i-lucide-building-2" :size="size" class="w-full" data-club-select />
  </UFormField>
</template>

<script lang="ts" setup>
import type { PublicClub } from '~/stores/clubs'

// The club to sign in to; only shown while several clubs share the installation.
const model = defineModel<string | undefined>()
const props = defineProps<{ clubs: PublicClub[], size?: 'md' | 'xl', help?: string, /** an entry of its own in front, e.g. "no club" */ extra?: { label: string, value: string } }>()

const items = computed(() => [...(props.extra ? [props.extra] : []), ...props.clubs.map(club => ({ label: club.name, value: club.id }))])
</script>
