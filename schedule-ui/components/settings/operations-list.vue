<template>
  <UCard :ui="{ root: 'rounded-xl' }" :data-operations-list="name">
    <template #header>
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ title }}</h2>
          <!-- the topic comes from the caller --><HelpButton v-if="help" v-bind="{ topic: help }" />
        </div>
        <p v-if="hint" class="text-sm text-muted">{{ hint }}</p>
      </div>
    </template>
    <form class="space-y-4" @submit.prevent="save">
      <p v-if="rows.length === 0" class="text-sm text-muted">{{ empty }}</p>
      <ul v-else class="divide-y divide-default rounded-lg border border-default">
        <li v-for="(row, index) in rows" :key="row.key" class="flex flex-wrap items-start gap-2 p-3" data-operations-list-row>
          <template v-for="field in fields" :key="field.key">
            <USelect
              v-if="field.options" v-model="row.values[field.key]" :items="field.options" :aria-label="field.label"
              class="w-full sm:w-44" :data-field="field.key"
            />
            <UInput
              v-else v-model="row.values[field.key]" :aria-label="field.label" :placeholder="field.label" :maxlength="field.max"
              :type="field.type ?? 'text'" :class="field.wide ? 'min-w-48 flex-[2]' : 'min-w-32 flex-1'" :data-field="field.key"
            />
          </template>
          <div class="flex gap-1">
            <UButton
              color="neutral" variant="ghost" icon="i-lucide-arrow-up" :disabled="index === 0" :aria-label="$t('settings.operations.up')"
              data-operations-list-up @click="move(index, -1)"
            />
            <UButton
              color="neutral" variant="ghost" icon="i-lucide-arrow-down" :disabled="index === rows.length - 1" :aria-label="$t('settings.operations.down')"
              data-operations-list-down @click="move(index, 1)"
            />
            <UButton
              color="error" variant="ghost" icon="i-lucide-trash" :aria-label="$t('settings.operations.remove')"
              data-operations-list-remove @click="rows.splice(index, 1)"
            />
          </div>
        </li>
      </ul>
      <p v-if="invalid" class="text-sm text-error" data-operations-list-invalid>{{ invalid }}</p>
      <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-between">
        <UButton color="neutral" variant="outline" icon="i-lucide-plus" :label="addLabel" data-operations-list-add @click="add" />
        <UButton type="submit" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" :disabled="!!invalid" data-operations-list-save />
      </div>
    </form>
  </UCard>
</template>

<script lang="ts" setup>
/**
 * A list of the operations settings (directions, sectors, contacts, positions of the ropes): rows with their fields, in
 * order, saved as a whole. Rows keep their id, so what refers to them stays; the first field is the name, required and
 * (with `unique`) once only, ignoring case.
 */
type Field = { key: string, label: string, max?: number, wide?: boolean, type?: string, pattern?: RegExp, options?: { label: string, value: string }[] }
type Item = { id?: string | null } & Record<string, unknown>
type Row = { key: number, id: string | null, values: Record<string, string> }

const props = defineProps<{
  name: string
  title: string
  hint?: string
  help?: string
  empty: string
  addLabel: string
  fields: Field[]
  items: Item[]
  unique?: boolean
  saving?: boolean
}>()
const emit = defineEmits<{ save: [items: Record<string, string | null>[]] }>()

const { t } = useI18n()
const rows = ref<Row[]>([])
let nextKey = 0

const fromItems = (items: Item[]) => {
  rows.value = items.map(item => ({
    key: nextKey++,
    id: item.id ?? null,
    values: Object.fromEntries(props.fields.map(field => [field.key, (item[field.key] as string | null) ?? '']))
  }))
}
watch(() => props.items, fromItems, { immediate: true })

const add = () => {
  rows.value.push({ key: nextKey++, id: null, values: Object.fromEntries(props.fields.map(field => [field.key, field.options?.[0]?.value ?? ''])) })
}

const move = (index: number, by: number) => {
  const [row] = rows.value.splice(index, 1)
  rows.value.splice(index + by, 0, row!)
}

/** The same rules as the backend: a name, at most once, the patterns of the fields. */
const invalid = computed(() => {
  const nameField = props.fields[0]!.key
  const names = rows.value.map(row => row.values[nameField]!.trim().toLowerCase())
  if (names.some(name => !name)) {
    return t('settings.operations.nameRequired')
  }
  if (props.unique && new Set(names).size !== names.length) {
    return t('settings.operations.nameTwice')
  }
  const wrong = props.fields.find(field => field.pattern && rows.value.some(row => !field.pattern!.test(row.values[field.key]!)))
  return wrong ? t('settings.operations.invalidField', { field: wrong.label }) : null
})

const save = () => {
  if (invalid.value) {
    return
  }
  emit('save', rows.value.map(row => ({
    id: row.id,
    ...Object.fromEntries(props.fields.map(field => [field.key, row.values[field.key]!.trim() || null]))
  })))
}
</script>
