<template>
  <div class="space-y-8" data-help-topics>
    <UInput v-model="search" icon="i-lucide-search" size="lg" type="search" :placeholder="$t('help.search')" :aria-label="$t('help.search')" class="w-full sm:max-w-md print:hidden" data-help-search />

    <template v-if="query">
      <p v-if="!results.length" class="text-muted" data-help-no-results>{{ $t('help.noResults') }}</p>
      <ul v-else class="grid gap-3">
        <li v-for="result in results" :key="result.topic.id">
          <HelpTopicLink :topic="result.topic" :text="result.excerpt" :in-panel="inPanel" />
        </li>
      </ul>
    </template>
    <template v-else>
      <p v-if="!isLoggedIn" class="text-sm text-muted">{{ $t('help.signInForMore') }}</p>
      <section v-for="part in parts" :key="part.label" class="space-y-5">
        <h2 v-if="isLoggedIn" class="text-lg font-semibold text-highlighted">{{ $t(part.label) }}</h2>
        <div v-for="group in part.groups" :key="group.section">
          <h3 class="mb-2 text-sm font-semibold text-muted">{{ $t(`help.sections.${group.section}`) }}</h3>
          <ul class="grid gap-3" :class="{ 'sm:grid-cols-2': !inPanel }">
            <li v-for="topic in group.topics" :key="topic.id">
              <HelpTopicLink :topic="topic" :text="topic.summary" :in-panel="inPanel" />
            </li>
          </ul>
        </div>
      </section>
    </template>
  </div>
</template>

<script lang="ts" setup>
import { plainBlock } from '~/help/markdown'
import type { HelpTopic } from '~/types/help'

defineProps<{ inPanel?: boolean }>()

const EXCERPT_BEFORE = 50
const EXCERPT_LENGTH = 160

const { t } = useI18n()
const { isLoggedIn } = storeToRefs(useUserStore())
const { topics, bySection } = useHelpTopics()
const canUse = useHelpAudience()

// what the reader can use themselves comes first, the rest stays readable
const parts = computed(() => [
  { label: 'help.forYou', groups: bySection(topics.value.filter(topic => canUse(topic.audience))) },
  { label: 'help.forOthers', groups: bySection(topics.value.filter(topic => !canUse(topic.audience))) }
].filter(part => part.groups.length))

const search = ref('')
const query = computed(() => search.value.trim().toLowerCase())
const texts = computed(() => topics.value.map(topic => ({ topic, text: topic.blocks.map(block => plainBlock(block, key => t(key))).join(' ') })))

// every word has to occur; topics with all of them in title or summary come first
const results = computed<{ topic: HelpTopic, excerpt: string }[]>(() => {
  const words = query.value.split(/\s+/)
  const matches = (text: string) => words.every(word => text.toLowerCase().includes(word))
  return texts.value
    .filter(({ topic, text }) => matches(`${topic.title} ${topic.summary} ${text}`))
    .map(({ topic, text }) => {
      const position = text.toLowerCase().indexOf(words[0]!)
      const start = Math.max(0, position - EXCERPT_BEFORE)
      const inHead = matches(`${topic.title} ${topic.summary}`)
      return { topic, inHead, excerpt: inHead || position < 0 ? topic.summary : `${start ? '… ' : ''}${text.slice(start, start + EXCERPT_LENGTH)} …` }
    })
    .sort((a, b) => Number(b.inHead) - Number(a.inHead))
})
</script>
