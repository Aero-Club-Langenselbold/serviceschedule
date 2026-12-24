<template>
  <div class="overflow-hidden rounded-lg border border-default bg-elevated" :data-aircraft-photo="photoId">
    <img v-if="url" :src="url" :alt="alt" class="aspect-video w-full object-cover">
    <span v-else class="flex aspect-video w-full items-center justify-center text-muted">
      <UIcon :name="failed ? 'i-lucide-image-off' : 'i-lucide-image'" class="size-6" />
    </span>
  </div>
</template>

<script lang="ts" setup>
/** The photo of an aircraft or other equipment. It needs the token, so it is loaded as blob; a new photoId loads it anew. */
const props = defineProps<{ aircraftId: string, photoId: string, alt: string }>()

const url = ref<string | null>(null)
const failed = ref(false)

const release = () => {
  if (url.value) {
    URL.revokeObjectURL(url.value)
    url.value = null
  }
}

const load = async () => {
  const { data, error } = await useAPI<Blob>(aircraftPhotoPath(props.aircraftId, props.photoId), { method: 'GET', responseType: 'blob' })
  release()
  if (error.value || !(data.value instanceof Blob)) {
    failed.value = true
    return
  }
  failed.value = false
  try {
    url.value = URL.createObjectURL(data.value)
  } catch {
    failed.value = true
  }
}

onMounted(load)
watch(() => [props.aircraftId, props.photoId], load)
onBeforeUnmount(release)
</script>
