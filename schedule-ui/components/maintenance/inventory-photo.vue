<template>
  <div class="overflow-hidden rounded-lg border border-default bg-elevated" :data-inventory-photo="photoId ?? 'new'">
    <img v-if="url" :src="url" :alt="alt" class="max-h-[60vh] w-full object-contain">
    <span v-else class="flex aspect-video w-full items-center justify-center text-muted">
      <UIcon :name="failed ? 'i-lucide-image-off' : 'i-lucide-image'" class="size-6" />
    </span>
  </div>
</template>

<script lang="ts" setup>
/**
 * The photo of an inventory item in full size, or a file chosen but not uploaded yet. The stored one needs the token, so
 * it is loaded as blob; a new photoId loads it anew.
 */
const props = defineProps<{ itemId?: string | null, photoId?: string | null, file?: File | null, alt: string }>()

const url = ref<string | null>(null)
const failed = ref(false)

const release = () => {
  if (url.value) {
    URL.revokeObjectURL(url.value)
    url.value = null
  }
}

const load = async () => {
  release()
  failed.value = false
  if (props.file) {
    try {
      url.value = URL.createObjectURL(props.file)
    } catch {
      failed.value = true
    }
    return
  }
  if (!props.itemId || !props.photoId) {
    return
  }
  const { data, error } = await useAPI<Blob>(inventoryPhotoPath(props.itemId, props.photoId), { method: 'GET', responseType: 'blob' })
  if (error.value || !(data.value instanceof Blob)) {
    failed.value = true
    return
  }
  try {
    url.value = URL.createObjectURL(data.value)
  } catch {
    failed.value = true
  }
}

onMounted(load)
watch(() => [props.itemId, props.photoId, props.file], load)
onBeforeUnmount(release)
</script>
