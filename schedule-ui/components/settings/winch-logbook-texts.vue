<template>
  <section class="min-w-0 rounded-xl border border-default bg-default p-4" data-logbook-texts>
    <div class="flex items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('winch.settings.logbookTexts.title') }}</h2>
      <HelpButton topic="operations/winch-settings#texts" />
    </div>
    <p class="mt-1 text-sm text-muted">{{ $t('winch.settings.logbookTexts.hint') }}</p>
    <ul class="mt-3 list-disc space-y-1 pl-5 text-sm text-default" data-logbook-syntax>
      <li><code class="font-mono">{name}</code> – {{ $t('winch.settings.logbookTexts.syntax.value') }}</li>
      <li>
        <code class="break-all font-mono">{name|{{ $t('winch.settings.logbookTexts.syntax.one') }}|{{ $t('winch.settings.logbookTexts.syntax.many') }}}</code> –
        {{ $t('winch.settings.logbookTexts.syntax.plural', { example: pluralExample }) }}
      </li>
      <li><code class="font-mono">[ … ]</code> – {{ $t('winch.settings.logbookTexts.syntax.optional', { example: '[ ({driver})]' }) }}</li>
      <li>{{ $t('winch.settings.logbookTexts.syntax.brackets') }}</li>
    </ul>

    <div class="mt-4 flex flex-wrap gap-1" role="group" :aria-label="$t('winch.settings.logbookTexts.groupsLabel')" data-logbook-groups>
      <UButton
        v-for="item in groups" :key="item" :label="$t(`winch.settings.logbookTexts.groups.${item}`)" size="sm" :color="hasError(item) ? 'error' : 'neutral'"
        :icon="hasError(item) ? 'i-lucide-circle-alert' : undefined" :variant="item === group ? 'soft' : 'ghost'" :aria-pressed="item === group"
        :data-logbook-group="item" @click="group = item"
      />
    </div>
    <ul class="mt-3 divide-y divide-default rounded-lg border border-default">
      <li v-for="text in texts" v-show="groupOf(text.key) === group" :key="text.key" class="space-y-2 p-3" :data-logbook-text="text.key">
        <div>
          <p class="font-medium text-highlighted">{{ $t(`winch.settings.logbookTexts.keys.${text.key}.label`) }}</p>
          <p class="text-xs text-muted">{{ $t(`winch.settings.logbookTexts.keys.${text.key}.hint`) }}</p>
        </div>
        <UFormField :error="errorOf(text) ?? false">
          <UInput
            v-model="drafts[text.key]" class="w-full" :ui="{ base: 'font-mono' }" :maxlength="MAX_LOGBOOK_TEMPLATE"
            :aria-label="$t(`winch.settings.logbookTexts.keys.${text.key}.label`)" :data-logbook-text-input="text.key"
            @click="remember(text.key, $event)" @keyup="remember(text.key, $event)" @input="remember(text.key, $event)" @blur="remember(text.key, $event)"
          />
        </UFormField>
        <!-- what may be written: required and optional placeholders, a click inserts them -->
        <div v-if="text.required.length || text.optional.length" class="flex flex-wrap gap-x-4 gap-y-1 text-xs" data-placeholders>
          <span v-for="name in [...text.required, ...text.optional]" :key="name" class="inline-flex items-center gap-1" :data-placeholder="name">
            <UButton
              :label="`{${name}}`" size="xs" :color="text.required.includes(name) ? 'primary' : 'neutral'"
              :variant="text.required.includes(name) ? 'soft' : 'outline'" class="font-mono"
              :aria-label="$t('winch.settings.logbookTexts.insert', { name: `{${name}}` })" @click="insert(text.key, `{${name}}`)"
            />
            <span class="text-muted">
              {{ $t(`winch.settings.logbookTexts.placeholders.${name}`) }}
              ·
              <span :class="text.required.includes(name) ? 'font-medium text-primary' : ''" data-placeholder-kind>
                {{ text.required.includes(name) ? $t('winch.settings.logbookTexts.required') : $t('winch.settings.logbookTexts.optional') }}
              </span>
              <template v-if="text.numbers.includes(name)"> · {{ $t('winch.settings.logbookTexts.number') }}</template>
            </span>
          </span>
        </div>
        <p v-else class="text-xs text-muted" data-placeholders>{{ $t('winch.settings.logbookTexts.noPlaceholders') }}</p>
        <div v-if="previews[text.key]" class="rounded-md bg-elevated px-2 py-1 text-xs" data-logbook-preview>
          <span class="text-muted">{{ $t('winch.settings.logbookTexts.preview') }}:</span>
          <span class="whitespace-pre-wrap break-words font-mono text-default">{{ previews[text.key]!.full }}</span>
          <template v-if="previews[text.key]!.short !== null">
            <br><span class="text-muted">{{ $t('winch.settings.logbookTexts.previewShort') }}:</span>
            <span class="whitespace-pre-wrap break-words font-mono text-default" data-logbook-preview-short>{{ previews[text.key]!.short || '–' }}</span>
          </template>
        </div>
      </li>
    </ul>

    <!-- always in reach, the texts are long -->
    <div class="sticky bottom-0 -mx-4 -mb-4 mt-4 flex flex-wrap justify-end gap-2 rounded-b-xl border-t border-default bg-default p-4">
      <UButton
        :label="$t('winch.settings.logbookTexts.discard')" color="neutral" variant="ghost" :disabled="!changed || saving" data-discard-logbook-texts
        @click="discard"
      />
      <UButton
        :label="$t('winch.settings.logbookTexts.save')" icon="i-lucide-save" :loading="saving" :disabled="!changed || invalid"
        data-save-logbook-texts @click="save"
      />
    </div>
  </section>
</template>

<script lang="ts" setup>
import type { LogbookValues, ParsedLogbookTemplate } from '~/composables/useLogbookTemplate'
import type { WinchLogbookText, WinchLogbookTextKey, WinchSettings } from '~/types/winch'

/**
 * The templates of the texts the winch book writes into the logbook of the winch: one per line of the entry, with the
 * placeholders each must or may contain, the error at the field and a preview with sample values. Saving sends all of
 * them; the backend writes every logbook entry of the winch book again.
 */
const props = defineProps<{ texts: WinchLogbookText[] }>()
const emit = defineEmits<{ update: [settings: WinchSettings] }>()

const { t } = useI18n()
const toast = useToast()

const drafts = reactive<Record<string, string>>({})
const cursors: Record<string, number> = {}
const saving = ref(false)

watch(() => props.texts, (texts) => {
  texts.forEach((text) => { drafts[text.key] = text.template })
}, { immediate: true })

const pluralExample = computed(() => `{launches|${t('winch.settings.logbookTexts.syntax.exampleOne')}|${t('winch.settings.logbookTexts.syntax.exampleMany')}}`)

const parsed = computed(() => Object.fromEntries(props.texts.map(text => [text.key, parseLogbookTemplate(drafts[text.key] ?? '', text)])))
const template = (key: WinchLogbookTextKey): ParsedLogbookTemplate | null => {
  const result = parsed.value[key]
  return result && 'template' in result ? result.template : null
}

const errorOf = (text: WinchLogbookText) => {
  const result = parsed.value[text.key]
  return result && 'error' in result ? t(`winch.settings.logbookTexts.errors.${result.error.code}`, { name: result.error.name ?? '' }) : null
}

/** The texts by what they are about; only one group is shown. */
type TextGroup = 'day' | 'incidents' | 'training' | 'retirement'
const GROUPS: TextGroup[] = ['day', 'incidents', 'training', 'retirement']
const groupOf = (key: WinchLogbookTextKey): TextGroup => {
  if (key.startsWith('ROPE_RETIRED')) {
    return 'retirement'
  }
  if (key.startsWith('TRAINING')) {
    return 'training'
  }
  return /^(INCIDENT|ANSWER|INCOMPATIBLE)/.test(key) ? 'incidents' : 'day'
}
const groups = computed(() => GROUPS.filter(item => props.texts.some(text => groupOf(text.key) === item)))
const selected = ref<TextGroup>('day')
const group = computed({
  get: () => groups.value.includes(selected.value) ? selected.value : groups.value[0]!,
  set: (value) => { selected.value = value }
})
const hasError = (item: TextGroup) => props.texts.some(text => groupOf(text.key) === item && errorOf(text) !== null)

const invalid = computed(() => Object.values(parsed.value).some(result => 'error' in result))
const changed = computed(() => props.texts.some(text => drafts[text.key] !== text.template))

/** Sample values of a day for the preview; the summary parts and the yes answer come from the drafts themselves. */
const samples = computed<LogbookValues>(() => {
  const render = (key: WinchLogbookTextKey, values: LogbookValues) => {
    const parsedTemplate = template(key)
    return parsedTemplate ? renderLogbookTemplate(parsedTemplate, values) : ''
  }
  const base: LogbookValues = {
    launches: 2, incidents: 1, photos: 3, days: 4, time: '14:35',
    ...Object.fromEntries(['types', 'remark', 'rope', 'type', 'driver', 'comment', 'question', 'material', 'student', 'instructor', 'from', 'to']
      .map(name => [name, t(`winch.settings.logbookTexts.samples.${name}`)]))
  }
  const parts = [render('SUMMARY_LAUNCHES', base), render('SUMMARY_INCIDENTS', base)].filter(part => part.trim()).join(', ')
  return { ...base, parts, answer: render('ANSWER_YES', base) }
})

/**
 * Values the winch book may leave empty: no driver, comment or launch count, a day without launches and incidents, a
 * retired rope without known start or entries.
 */
const MAY_BE_EMPTY = ['parts', 'launches', 'driver', 'comment', 'from', 'days']

/**
 * The text with every sample value, and with the values that may be missing left empty (only if the template has an
 * optional part and such a value).
 */
const previews = computed(() => Object.fromEntries(props.texts.map((text) => {
  const parsedTemplate = template(text.key)
  if (!parsedTemplate) {
    return [text.key, null]
  }
  const emptiable = (text.key === 'SUMMARY' ? ['parts'] : text.optional).filter(name => MAY_BE_EMPTY.includes(name))
  const empty = Object.fromEntries(emptiable.map(name => [name, null]))
  return [text.key, {
    full: renderLogbookTemplate(parsedTemplate, samples.value),
    short: parsedTemplate.hasSection && emptiable.length ? renderLogbookTemplate(parsedTemplate, { ...samples.value, ...empty }) : null
  }]
})) as Record<string, { full: string, short: string | null } | null>)

const remember = (key: string, event: Event) => {
  const input = event.target as HTMLInputElement | null
  if (input && typeof input.selectionStart === 'number') {
    cursors[key] = input.selectionStart
  }
}

/** Inserts a placeholder where the cursor was last, else at the end. */
const insert = (key: string, placeholder: string) => {
  const text = drafts[key] ?? ''
  const at = Math.min(cursors[key] ?? text.length, text.length)
  drafts[key] = text.slice(0, at) + placeholder + text.slice(at)
  cursors[key] = at + placeholder.length
}

const discard = () => props.texts.forEach((text) => { drafts[text.key] = text.template })

const save = async () => {
  saving.value = true
  const { data, error } = await useAPI<WinchSettings>('/maintenance/winch/settings/logbook-texts', {
    method: 'PUT', body: { texts: Object.fromEntries(props.texts.map(text => [text.key, drafts[text.key]])) }
  })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('winch.settings.logbookTexts.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  emit('update', data.value)
  toast.add({ title: t('winch.settings.logbookTexts.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
}
</script>
