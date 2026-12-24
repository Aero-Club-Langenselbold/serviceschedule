<template>
  <span
    class="inline-flex shrink-0 items-center justify-center overflow-hidden rounded bg-elevated text-muted" :class="sizeClass"
    :data-inventory-thumbnail="photoId ?? ''"
  >
    <img v-if="url" :src="url" :alt="alt" class="size-full object-cover" loading="lazy">
    <UIcon v-else :name="photoId ? 'i-lucide-image' : 'i-lucide-package'" class="size-1/2" />
  </span>
</template>

<script lang="ts" setup>
/**
 * The small photo of an inventory item (selection lists, inventory list); a package icon without photo. Loaded once per
 * photo for the whole session (loadInventoryThumbnail).
 */
const props = withDefaults(defineProps<{ itemId: string, photoId?: string | null, alt?: string, size?: 'sm' | 'md' | 'lg' }>(), { photoId: null, alt: '', size: 'sm' })

const url = ref<string | null>(null)
const sizeClass = computed(() => ({ sm: 'size-6', md: 'size-10', lg: 'size-14' })[props.size])

const load = async () => {
  url.value = null
  if (!props.photoId) {
    return
  }
  const photoId = props.photoId
  const loaded = await loadInventoryThumbnail(props.itemId, photoId)
  if (props.photoId === photoId) {
    url.value = loaded
  }
}

onMounted(load)
watch(() => [props.itemId, props.photoId], load)
</script>
