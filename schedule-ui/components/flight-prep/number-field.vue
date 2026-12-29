<template>
  <UFormField :label="label" :help="help" :error="invalid ? $t('flightPrep.sheet.range', { min: min.toLocaleString(locale), max: max.toLocaleString(locale) }) : undefined">
    <UInput
      :model-value="modelValue ?? ''" type="number" inputmode="decimal" :min="min" :max="max" step="any" autocomplete="off" class="w-full" :placeholder="placeholder"
      @update:model-value="value => emit('update:modelValue', value === '' || value === null || Number.isNaN(Number(value)) ? null : whole ? Math.round(Number(value)) : Number(value))"
    >
      <template v-if="unit" #trailing><span class="text-xs text-muted">{{ unit }}</span></template>
    </UInput>
  </UFormField>
</template>

<script lang="ts" setup>
/** A number that may be missing (null). `placeholder`: what applies without it. */
const props = withDefaults(defineProps<{ modelValue: number | null, label: string, unit?: string, help?: string, placeholder?: string, min?: number, max: number, whole?: boolean }>(), { min: 0 })
const emit = defineEmits<{ 'update:modelValue': [value: number | null] }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const invalid = computed(() => props.modelValue !== null && (props.modelValue < props.min || props.modelValue > props.max))
</script>
