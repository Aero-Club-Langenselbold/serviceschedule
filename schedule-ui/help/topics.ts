import { parseBlocks, parseFrontmatter } from './markdown'
import { CLUB_MODULES, type ClubModule } from '~/composables/useModules'
import { HELP_AUDIENCES, HELP_SECTIONS, type HelpAudience, type HelpLanguage, type HelpSection, type HelpTopic } from '~/types/help'

// The topics are part of the build. Only the help pages, their middleware and the help panel import this file, so the
// texts are no part of the entry bundle.
const SOURCES = import.meta.glob<string>('./{de,en}/**/*.md', { query: '?raw', import: 'default', eager: true })

function parseTopic(id: string, source: string): HelpTopic {
  const { attributes, body } = parseFrontmatter(source)
  const { title, summary, section, order, audience } = attributes
  if (!title || !summary || !HELP_SECTIONS.includes(section as HelpSection) || !HELP_AUDIENCES.includes(audience as HelpAudience) || !Number(order)) {
    throw new Error(`Help topic ${id}: title, summary, section, order or audience is missing or unknown.`)
  }
  const modules = (attributes.modules?.split(',') ?? []).map(module => module.trim()) as ClubModule[]
  if (modules.some(module => !CLUB_MODULES.includes(module))) {
    throw new Error(`Help topic ${id}: unknown module.`)
  }
  return {
    id, title, summary, section: section as HelpSection, order: Number(order), audience: audience as HelpAudience,
    public: attributes.public === 'true', modules, blocks: parseBlocks(body)
  }
}

function load(language: HelpLanguage): HelpTopic[] {
  const prefix = `./${language}/`
  return Object.entries(SOURCES)
    .filter(([path]) => path.startsWith(prefix))
    .map(([path, source]) => parseTopic(path.slice(prefix.length, -'.md'.length), source))
    .sort((a, b) => HELP_SECTIONS.indexOf(a.section) - HELP_SECTIONS.indexOf(b.section) || a.order - b.order)
}

const cache: Partial<Record<HelpLanguage, HelpTopic[]>> = {}

/** Every topic of a language in the order of the table of contents. There is no fallback to the other language. */
export const helpTopics = (language: HelpLanguage): HelpTopic[] => cache[language] ??= load(language)

export const findHelpTopic = (language: HelpLanguage, id: string) => helpTopics(language).find(topic => topic.id === id)
