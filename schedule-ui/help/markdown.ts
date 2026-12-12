import type { HelpBlock, HelpInline, HelpList } from '~/types/help'

/**
 * The small part of Markdown the help topics use. Everything becomes data that components/help/content.vue renders as
 * elements, so nothing in a topic ends up as raw HTML.
 *
 *   ## Heading {#anchor}     sections; the anchor is required and the same in every language
 *   - item / 1. item         lists, one more level indented by two or more spaces
 *   > text                   a hint
 *   ![text](picture.png)     a screenshot, public/help/<language>/picture.png
 *   **bold**, `code`, [text](help:maintenance/defects#report), [text](/plan/mine)
 *   {{t:nav.plan.mine}}      a text of the user interface, taken from the i18n files
 */
const INLINE = /\*\*(.+?)\*\*|\[((?:[^\][]|\[[^\]]*\])+)\]\(([^)\s]+)\)|`([^`]+)`|\{\{t:([\w.]+)\}\}/g

export function parseInline(text: string): HelpInline[] {
  const parts: HelpInline[] = []
  let position = 0
  for (const match of text.matchAll(INLINE)) {
    if (match.index > position) {
      parts.push({ type: 'text', text: text.slice(position, match.index) })
    }
    const [whole, strong, linkText, to, code, key] = match
    if (strong !== undefined) parts.push({ type: 'strong', children: parseInline(strong) })
    else if (linkText !== undefined) parts.push({ type: 'link', to: to!, children: parseInline(linkText) })
    else if (code !== undefined) parts.push({ type: 'code', text: code })
    else parts.push({ type: 'label', key: key! })
    position = match.index + whole.length
  }
  if (position < text.length) {
    parts.push({ type: 'text', text: text.slice(position) })
  }
  return parts
}

const HEADING = /^(#{2,3})\s+(.+?)\s*\{#([a-z0-9-]+)\}$/
const IMAGE = /^!\[(.+)\]\(([^)\s]+)\)$/
const ITEM = /^(\s*)(-|\d+\.)\s+(.+)$/

function parseList(lines: string[]): HelpList {
  const entries: { indent: number, ordered: boolean, text: string }[] = []
  for (const line of lines) {
    const match = line.match(ITEM)
    if (match) {
      entries.push({ indent: match[1]!.length, ordered: match[2] !== '-', text: match[3]! })
    } else {
      // a wrapped line belongs to the item before
      entries.at(-1)!.text += ` ${line.trim()}`
    }
  }
  const list: HelpList = { type: 'list', ordered: entries[0]!.ordered, items: [] }
  for (const entry of entries) {
    const parent = list.items.at(-1)
    if (entry.indent >= 2 && parent) {
      parent.list ??= { type: 'list', ordered: entry.ordered, items: [] }
      parent.list.items.push({ children: parseInline(entry.text), list: null })
    } else {
      list.items.push({ children: parseInline(entry.text), list: null })
    }
  }
  return list
}

/** Blocks are separated by blank lines. Throws on anything the renderer does not know, so a typo fails the tests. */
export function parseBlocks(markdown: string): HelpBlock[] {
  return markdown.replace(/\r/g, '').split(/\n\s*\n/).map(block => block.replace(/^\n+|\s+$/g, '')).filter(Boolean).map((block): HelpBlock => {
    const lines = block.split('\n')
    if (block.startsWith('#')) {
      const match = lines.length === 1 ? block.match(HEADING) : null
      if (!match) {
        throw new Error(`Not a heading with an anchor on a line of its own: ${block}`)
      }
      return { type: 'heading', level: match[1]!.length as 2 | 3, id: match[3]!, children: parseInline(match[2]!) }
    }
    const image = block.match(IMAGE)
    if (image) {
      return { type: 'image', src: image[2]!, alt: parseInline(image[1]!) }
    }
    if (block.startsWith('>')) {
      return { type: 'note', children: parseInline(lines.map(line => line.replace(/^>\s?/, '')).join(' ')) }
    }
    if (ITEM.test(lines[0]!)) {
      return parseList(lines)
    }
    return { type: 'paragraph', children: parseInline(lines.map(line => line.trim()).join(' ')) }
  })
}

/** Splits the attributes between the two --- lines from the text. */
export function parseFrontmatter(source: string): { attributes: Record<string, string>, body: string } {
  const match = source.replace(/\r/g, '').match(/^---\n([\s\S]*?)\n---\n([\s\S]*)$/)
  if (!match) {
    throw new Error('The topic has no attributes (--- … ---).')
  }
  const attributes: Record<string, string> = {}
  for (const line of match[1]!.split('\n').filter(Boolean)) {
    const separator = line.indexOf(':')
    attributes[line.slice(0, separator).trim()] = line.slice(separator + 1).trim()
  }
  return { attributes, body: match[2]! }
}

/** The text of inline parts, with the texts of the user interface filled in (search, page title). */
export function plainInline(parts: HelpInline[], label: (key: string) => string): string {
  return parts.map(part => {
    switch (part.type) {
      case 'label': return label(part.key)
      case 'strong':
      case 'link': return plainInline(part.children, label)
      default: return part.text
    }
  }).join('')
}

export function plainBlock(block: HelpBlock, label: (key: string) => string): string {
  switch (block.type) {
    case 'image': return plainInline(block.alt, label)
    case 'list': return block.items.map(item => `${plainInline(item.children, label)}${item.list ? ` ${plainBlock(item.list, label)}` : ''}`).join(' ')
    default: return plainInline(block.children, label)
  }
}
