import type { WinchLogbookText } from '~/types/winch'

/**
 * The templates of the winch book's logbook texts, mirrored from the backend (LogbookTemplate/WinchLogbookText) for
 * the error at the field and the preview in the settings; the backend checks again when saving.
 *
 * {name} = value, {name|one|many} = plural form (numbers only), [ … ] = optional part, left out when a placeholder in
 * it is empty or 0 (not nested).
 */

/** Longest template, as the backend accepts it. */
export const MAX_LOGBOOK_TEMPLATE = 300

type Part =
  | { kind: 'text', text: string }
  | { kind: 'value', name: string }
  | { kind: 'plural', name: string, one: string, many: string }
  | { kind: 'section', parts: Part[] }

export type LogbookTemplateError = {
  code: 'empty' | 'tooLong' | 'lineBreak' | 'unclosedBrace' | 'unexpectedBrace' | 'nestedBracket' | 'unexpectedBracket' | 'unclosedBracket'
    | 'unknown' | 'pluralWords' | 'pluralNumber' | 'missing'
  /** The placeholder(s) concerned, e.g. "{rope}" or "{question}, {answer}". */
  name?: string
}

export type ParsedLogbookTemplate = { parts: Part[], values: Set<string>, hasSection: boolean }

export type LogbookValues = Record<string, string | number | null | undefined>

const fail = (code: LogbookTemplateError['code'], name?: string): { error: LogbookTemplateError } => ({ error: { code, name } })

export const parseLogbookTemplate = (
  template: string, text: Pick<WinchLogbookText, 'required' | 'optional' | 'numbers'>
): { template: ParsedLogbookTemplate } | { error: LogbookTemplateError } => {
  if (!template.trim()) {
    return fail('empty')
  }
  if (template.length > MAX_LOGBOOK_TEMPLATE) {
    return fail('tooLong')
  }
  if (/[\r\n]/.test(template)) {
    return fail('lineBreak')
  }
  const allowed = new Set([...text.required, ...text.optional])
  const numbers = new Set(text.numbers)
  const top: Part[] = []
  let section: Part[] | null = null
  const values = new Set<string>()
  let buffer = ''
  const flush = (into: Part[]) => {
    if (buffer) {
      into.push({ kind: 'text', text: buffer })
      buffer = ''
    }
  }
  let i = 0
  while (i < template.length) {
    const c = template[i]!
    if (c === '{') {
      const end = template.indexOf('}', i)
      if (end < 0) {
        return fail('unclosedBrace')
      }
      const inner = template.substring(i + 1, end)
      if (/[{[\]]/.test(inner)) {
        return fail('unclosedBrace')
      }
      const target: Part[] = section ?? top
      flush(target)
      const pieces = inner.split('|')
      const name = pieces[0]!.trim()
      if (!allowed.has(name)) {
        return fail('unknown', `{${name}}`)
      }
      if (pieces.length === 1) {
        values.add(name)
        target.push({ kind: 'value', name })
      } else if (pieces.length !== 3) {
        return fail('pluralWords', `{${name}}`)
      } else if (!numbers.has(name)) {
        return fail('pluralNumber', `{${name}}`)
      } else {
        target.push({ kind: 'plural', name, one: pieces[1]!, many: pieces[2]! })
      }
      i = end + 1
      continue
    }
    if (c === '}') {
      return fail('unexpectedBrace')
    }
    if (c === '[') {
      if (section) {
        return fail('nestedBracket')
      }
      flush(top)
      section = []
    } else if (c === ']') {
      if (!section) {
        return fail('unexpectedBracket')
      }
      flush(section)
      top.push({ kind: 'section', parts: section })
      section = null
    } else {
      buffer += c
    }
    i++
  }
  if (section) {
    return fail('unclosedBracket')
  }
  flush(top)
  const missing = text.required.filter(name => !values.has(name))
  if (missing.length) {
    return fail('missing', missing.map(name => `{${name}}`).join(', '))
  }
  return { template: { parts: top, values, hasSection: top.some(part => part.kind === 'section') } }
}

const isEmpty = (part: Part, values: LogbookValues) => {
  if (part.kind !== 'value' && part.kind !== 'plural') {
    return false
  }
  const value = values[part.name]
  return value === null || value === undefined || value === 0 || String(value).trim() === ''
}

const append = (part: Part, values: LogbookValues): string => {
  switch (part.kind) {
    case 'text': return part.text
    case 'value': return String(values[part.name] ?? '')
    case 'plural': return values[part.name] === 1 ? part.one : part.many
    case 'section': return part.parts.map(inner => append(inner, values)).join('')
  }
}

/** The text with the values; optional parts with an empty or 0 placeholder are left out. */
export const renderLogbookTemplate = (template: ParsedLogbookTemplate, values: LogbookValues) =>
  template.parts.map((part) => {
    if (part.kind === 'section') {
      return part.parts.some(inner => isEmpty(inner, values)) ? '' : append(part, values)
    }
    return append(part, values)
  }).join('')
