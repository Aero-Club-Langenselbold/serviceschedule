import { describe, expect, it } from 'vitest'
import { parseLogbookTemplate, renderLogbookTemplate } from '~/composables/useLogbookTemplate'

const rope = { required: ['rope'], optional: ['launches', 'driver'], numbers: ['launches'] }

const render = (template: string, values: Record<string, string | number | null>) => {
  const result = parseLogbookTemplate(template, rope)
  if ('error' in result) {
    throw new Error(result.error.code)
  }
  return renderLogbookTemplate(result.template, values)
}

const error = (template: string, text = rope) => {
  const result = parseLogbookTemplate(template, text)
  return 'error' in result ? result.error : null
}

describe('logbook templates', () => {
  it ('Inserts values and plural forms', () => {
    expect(render('{rope} – {launches} {launches|Start|Starts}', { rope: 'Seil 1', launches: 1 })).toBe('Seil 1 – 1 Start')
    expect(render('{rope} – {launches} {launches|Start|Starts}', { rope: 'Seil 1', launches: 3 })).toBe('Seil 1 – 3 Starts')
    expect(render('{ rope }: {driver}', { rope: 'Seil 1', driver: null })).toBe('Seil 1: ')
  })

  it ('Leaves optional parts out when a placeholder in them is empty or 0', () => {
    const template = '{rope}[ – {launches} {launches|Start|Starts}][ ({driver})]'
    expect(render(template, { rope: 'Seil 1', launches: 2, driver: 'Uta' })).toBe('Seil 1 – 2 Starts (Uta)')
    expect(render(template, { rope: 'Seil 1', launches: 0, driver: ' ' })).toBe('Seil 1')
    expect(render('{rope}[ !]', { rope: 'Seil 1' })).toBe('Seil 1 !')
    const parsed = parseLogbookTemplate(template, rope)
    expect('template' in parsed && parsed.template.hasSection).toBe(true)
  })

  it ('Names what is wrong, like the backend', () => {
    expect(error('{rope} {launches}')).toBeNull()
    expect(error(' ')).toEqual({ code: 'empty', name: undefined })
    expect(error('{rope}'.padEnd(301, 'x'))?.code).toBe('tooLong')
    expect(error('{rope}\n')?.code).toBe('lineBreak')
    expect(error('{rope')?.code).toBe('unclosedBrace')
    expect(error('{rope[}]')?.code).toBe('unclosedBrace')
    expect(error('{rope}}')?.code).toBe('unexpectedBrace')
    expect(error('[[{rope}]]')?.code).toBe('nestedBracket')
    expect(error('{rope}]')?.code).toBe('unexpectedBracket')
    expect(error('[{rope}')?.code).toBe('unclosedBracket')
    expect(error('{rope} {type}')).toEqual({ code: 'unknown', name: '{type}' })
    expect(error('{rope} {launches|Start}')).toEqual({ code: 'pluralWords', name: '{launches}' })
    expect(error('{rope|a|b}')).toEqual({ code: 'pluralNumber', name: '{rope}' })
    // a plural form does not count as the required value
    expect(error('{launches|a|b}', { required: ['launches', 'rope'], optional: [], numbers: ['launches'] }))
      .toEqual({ code: 'missing', name: '{launches}, {rope}' })
  })
})
