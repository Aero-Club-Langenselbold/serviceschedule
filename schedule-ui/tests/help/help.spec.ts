import { describe, expect, it } from 'vitest'
import { helpTopics } from '~/help/topics'
import { parseFrontmatter } from '~/help/markdown'
import type { HelpBlock, HelpInline, HelpLanguage } from '~/types/help'
import de from '~/i18n/locales/de-DE'
import en from '~/i18n/locales/en-US'

const LANGUAGES: HelpLanguage[] = ['de', 'en']
const pages = import.meta.glob<string>('../../pages/**/*.vue', { query: '?raw', import: 'default', eager: true })
const components = import.meta.glob<string>('../../{components,pages,layouts}/**/*.vue', { query: '?raw', import: 'default', eager: true })
const pictures = Object.keys(import.meta.glob('../../public/help/**/*.png', { query: '?url' })).map(path => path.replace('../../public/help/', ''))
const sources = import.meta.glob<string>('../../help/{de,en}/**/*.md', { query: '?raw', import: 'default', eager: true })

/** Pages without a topic of their own. */
const WITHOUT_HELP = [
  'help/index.vue', 'help/[...topic].vue',
  // the print views have no header, the last one only redirects
  'operations/print/[aircraftId]/[kind].vue', 'flight-preparation/print.vue', 'maintenance/winch/settings.vue'
]

const inlines = (parts: HelpInline[]): HelpInline[] => parts.flatMap(part => [part, ...('children' in part ? inlines(part.children) : [])])
const inlinesOf = (block: HelpBlock): HelpInline[] => {
  if (block.type === 'image') return inlines(block.alt)
  if (block.type === 'list') return block.items.flatMap(item => [...inlines(item.children), ...(item.list ? inlinesOf(item.list) : [])])
  return inlines(block.children)
}
const anchors = (language: HelpLanguage, id: string) => helpTopics(language).find(topic => topic.id === id)?.blocks
  .flatMap(block => block.type === 'heading' ? [`${block.level}:${block.id}`] : [])

/** null if topic and section exist in both languages, else the problem. */
const problemOf = (target: string) => {
  const { topic, anchor } = parseHelpTarget(target)
  for (const language of LANGUAGES) {
    const found = anchors(language, topic)
    if (!found) return `${target}: no topic (${language})`
    if (anchor && !found.some(entry => entry.endsWith(`:${anchor}`))) return `${target}: no section (${language})`
  }
  return null
}

const load = async (locale: unknown) => {
  const messages = await (locale as (code: string) => Promise<Record<string, any>>)('')
  return (key: string) => key.split('.').reduce<any>((value, part) => value?.[part], messages)
}

describe('help', () => {
  it('has the same topics, attributes and sections in both languages', () => {
    const outline = (language: HelpLanguage) => helpTopics(language).map(topic => ({
      id: topic.id, section: topic.section, order: topic.order, audience: topic.audience, public: topic.public, modules: topic.modules, anchors: anchors(language, topic.id),
      pictures: topic.blocks.flatMap(block => block.type === 'image' ? [block.src] : [])
    }))
    expect(outline('en')).toEqual(outline('de'))
    expect(outline('de').length).toBeGreaterThan(30)
  })

  it('uses every anchor and every position only once', () => {
    for (const topic of helpTopics('de')) {
      const ids = anchors('de', topic.id)!.map(entry => entry.slice(2))
      expect(new Set(ids).size, topic.id).toBe(ids.length)
    }
    const positions = helpTopics('de').map(topic => `${topic.section} ${topic.order}`)
    expect(new Set(positions).size).toBe(positions.length)
  })

  it('has a topic for every page', () => {
    const problems = Object.entries(pages).flatMap(([path, source]) => {
      const name = path.replace('../../pages/', '')
      const target = source.match(/definePageMeta\(\{[\s\S]*?\bhelp: '([^']+)'/)?.[1]
      if (WITHOUT_HELP.includes(name)) return target ? [`${name}: listed as page without help`] : []
      return target ? [problemOf(target)].filter(Boolean) : [`${name}: no help`]
    })
    expect(problems).toEqual([])
  })

  it('belongs to the modules of its pages', () => {
    // a topic is only left out for clubs that use none of its pages
    const wanted = new Map<string, Set<string> | null>()
    for (const [path, source] of Object.entries(pages)) {
      const meta = source.match(/definePageMeta\(\{[\s\S]*?\n\s*\}\)/)?.[0] ?? ''
      const target = meta.match(/\bhelp: '([^'#]+)/)?.[1]
      // the target of the QR code checks the module itself, it may lead to another club first
      if (!target || path.endsWith('/events/join.vue')) continue
      const modules = [...(meta.match(/\bmodules: \[([^\]]*)\]/)?.[1] ?? '').matchAll(/'([A-Z_]+)'/g)].map(match => match[1]!)
      const before = wanted.get(target)
      wanted.set(target, !modules.length || before === null ? null : new Set([...before ?? [], ...modules]))
    }
    expect(wanted.size).toBeGreaterThan(25)
    for (const [topic, modules] of wanted) {
      expect([...helpTopics('de').find(item => item.id === topic)!.modules].sort(), topic).toEqual([...modules ?? []].sort())
    }
  })

  it('knows the topic and section of every "?"', () => {
    const targets = Object.values(components).flatMap(source => [
      ...[...source.matchAll(/<HelpButton[^>]*? topic="([^"]+)"/g)].map(match => match[1]!),
      // chosen by what the component is used for
      ...[...source.matchAll(/<HelpButton[^>]*? :topic="([^"]+)"/g)].flatMap(match => [...match[1]!.matchAll(/'([a-z-]+\/[^']+)'/g)].map(target => target[1]!)),
      ...[...source.matchAll(/useHelpTopic\((.+)\)/g)].flatMap(match => [...match[1]!.matchAll(/'([a-z-]+\/[^']+)'/g)].map(target => target[1]!))
    ])
    expect(targets.length).toBeGreaterThan(30)
    expect(targets.map(problemOf).filter(Boolean)).toEqual([])
  })

  it('links only to existing topics, sections and pages', () => {
    const routes = Object.keys(pages).map(path => new RegExp(`^${path.replace('../../pages', '').replace(/\.vue$/, '').replace(/\/index$/, '').replace(/\[[^\]]+\]/g, '[^/]+') || '/'}$`))
    const problems = LANGUAGES.flatMap(language => helpTopics(language).flatMap(topic => topic.blocks.flatMap(inlinesOf).flatMap((part) => {
      if (part.type !== 'link') return []
      if (part.to.startsWith('help:')) return [problemOf(part.to.slice('help:'.length))].filter(Boolean).map(problem => `${language}/${topic.id} → ${problem}`)
      return routes.some(route => route.test(part.to)) ? [] : [`${language}/${topic.id} → ${part.to}`]
    })))
    expect(problems).toEqual([])
  })

  it('names only texts of the user interface that exist and need no values', async () => {
    const texts = { de: await load(de), en: await load(en) }
    const problems = LANGUAGES.flatMap(language => helpTopics(language).flatMap(topic => topic.blocks.flatMap(inlinesOf).flatMap((part) => {
      if (part.type !== 'label') return []
      const text = texts[language](part.key)
      return typeof text === 'string' && text && !/[{|]/.test(text) ? [] : [`${language}/${topic.id}: ${part.key}`]
    })))
    expect(problems).toEqual([])
  })

  it('has every picture in both languages and no unused ones', () => {
    const used = LANGUAGES.flatMap(language => helpTopics(language).flatMap(topic => topic.blocks.flatMap(block => block.type === 'image' ? [`${language}/${block.src}`] : [])))
    expect([...new Set(used)].sort()).toEqual([...pictures].sort())
  })

  it('leaves no markup unparsed', () => {
    const texts = LANGUAGES.flatMap(language => helpTopics(language).flatMap(topic => topic.blocks.flatMap(inlinesOf)
      .flatMap(part => part.type === 'text' && /\*\*|\{\{|\}\}|\]\(|\{#|^#/.test(part.text) ? [`${language}/${topic.id}: ${part.text}`] : [])))
    expect(texts).toEqual([])
  })

  it('has no German text in the English topics and does not name the club', () => {
    for (const [path, source] of Object.entries(sources)) {
      const { attributes, body } = parseFrontmatter(source)
      const text = `${attributes.title} ${attributes.summary} ${body}`.replace(/\{\{[^}]*\}\}/g, '')
      if (path.includes('/en/')) {
        expect(text.match(/[äöüÄÖÜß„]|\b(und|oder|nicht|der|das|ist|wird|eine?)\b/g), path).toBeNull()
      }
      expect(text, path).not.toMatch(/Langenselbold|\bACL\b/)
    }
  })
})
