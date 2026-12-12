<template>
  <NuxtLayout name="default">
    <div class="mx-auto flex w-full max-w-6xl gap-8 px-4 py-6 sm:px-6 sm:py-8 print:block print:p-0">
      <!-- the table of contents; on small screens the overview takes its place -->
      <nav class="hidden w-64 shrink-0 lg:block print:hidden" :aria-label="$t('help.contents')" data-help-contents>
        <div class="sticky top-20 max-h-[calc(100dvh-6rem)] space-y-5 overflow-y-auto pb-6">
          <NuxtLink to="/help" class="block text-sm font-semibold text-highlighted hover:text-primary">{{ $t('help.overview') }}</NuxtLink>
          <div v-for="group in groups" :key="group.section">
            <p class="mb-1 text-xs font-semibold text-muted">{{ $t(`help.sections.${group.section}`) }}</p>
            <ul>
              <li v-for="topic in group.topics" :key="topic.id">
                <NuxtLink
                  :to="`/help/${topic.id}`" class="block rounded-md px-2 py-1 text-sm hover:bg-elevated" exact-active-class="bg-elevated font-medium text-primary"
                >{{ topic.title }}</NuxtLink>
              </li>
            </ul>
          </div>
        </div>
      </nav>
      <div class="min-w-0 flex-1">
        <slot />
      </div>
    </div>
  </NuxtLayout>
</template>

<script lang="ts" setup>
const { topics, bySection } = useHelpTopics()
const groups = computed(() => bySection(topics.value))
</script>
