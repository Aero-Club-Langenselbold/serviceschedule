<template>
  <article v-if="topic" ref="article">
    <UButton to="/help" :label="$t('help.overview')" icon="i-lucide-arrow-left" color="neutral" variant="link" class="mb-2 -ml-2.5 lg:hidden print:hidden" />
    <header class="mb-4 flex items-start justify-between gap-4">
      <div>
        <h1 class="text-2xl font-semibold tracking-tight text-highlighted">{{ topic.title }}</h1>
        <UBadge v-if="topic.audience !== 'member'" color="neutral" variant="subtle" class="mt-2" :label="$t(`help.audiences.${topic.audience}`)" />
      </div>
      <UButton v-if="!isKiosk" icon="i-lucide-printer" color="neutral" variant="outline" :label="$t('help.print')" class="shrink-0 print:hidden" data-help-print @click="print" />
    </header>
    <HelpContent :topic="topic" />
  </article>
  <div v-else data-help-not-found>
    <h1 class="text-2xl font-semibold tracking-tight text-highlighted">{{ $t('help.title') }}</h1>
    <p class="mt-2 mb-4 text-muted">{{ $t('help.notFound') }}</p>
    <UButton to="/help" :label="$t('help.overview')" icon="i-lucide-list" />
  </div>
</template>

<script lang="ts" setup>
definePageMeta({
  layout: 'help',
  middleware: ['help']
})

const route = useRoute()
const { isKiosk } = storeToRefs(useUserStore())
const { find } = useHelpTopics()
const topic = computed(() => find([route.params.topic ?? []].flat().join('/')))

const { t } = useI18n()
useHead({ title: () => topic.value?.title ?? t('help.title') })

const article = ref<HTMLElement | null>(null)
onMounted(() => {
  if (route.hash) {
    scrollToHelp(article.value, route.hash.slice(1))
  }
})

const print = () => window.print()
</script>
