import { readdirSync, readFileSync } from 'node:fs'
import { expect, it } from 'vitest'

/** Nuxt silently takes one of two composables with the same name, in every page that uses the other one, too. */
it('exports every name of the composables only once', () => {
  const files = new Map<string, string[]>()
  for (const file of readdirSync('composables').filter(name => name.endsWith('.ts'))) {
    for (const [, name] of readFileSync(`composables/${file}`, 'utf8').matchAll(/^export (?:async )?(?:const|let|function|class) (\w+)/gm)) {
      files.set(name!, [...(files.get(name!) ?? []), file])
    }
  }
  expect(files.size).toBeGreaterThan(50)
  expect([...files].filter(([, found]) => found.length > 1)).toEqual([])
})
