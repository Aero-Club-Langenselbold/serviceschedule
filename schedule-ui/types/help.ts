import type { ClubModule } from '~/composables/useModules'

/** Blocks and inline parts of a help topic, see help/markdown.ts. */
export type HelpInline =
  | { type: 'text', text: string }
  | { type: 'strong', children: HelpInline[] }
  | { type: 'code', text: string }
  // a text of the user interface: {{t:maintenance.defect.add}}
  | { type: 'label', key: string }
  // help:<topic>[#anchor] or the path of a page of the application
  | { type: 'link', to: string, children: HelpInline[] }

export type HelpListItem = { children: HelpInline[], list: HelpList | null }
export type HelpList = { type: 'list', ordered: boolean, items: HelpListItem[] }

export type HelpBlock =
  | { type: 'heading', level: 2 | 3, id: string, children: HelpInline[] }
  | { type: 'paragraph', children: HelpInline[] }
  | { type: 'note', children: HelpInline[] }
  | { type: 'image', src: string, alt: HelpInline[] }
  | HelpList

export const HELP_SECTIONS = ['login', 'start', 'schedules', 'members', 'maintenance', 'operations', 'events', 'alarm', 'statistics', 'settings'] as const
export type HelpSection = typeof HELP_SECTIONS[number]

/** Who can use what a topic describes; everybody may read every topic once signed in. */
export const HELP_AUDIENCES = ['member', 'winch', 'schedule', 'members', 'maintenance', 'checklists', 'approval', 'operations', 'flight', 'winchBook', 'training', 'events', 'flightPreparation', 'alarm', 'statistics', 'admin', 'super'] as const
export type HelpAudience = typeof HELP_AUDIENCES[number]

export type HelpLanguage = 'de' | 'en'

export type HelpTopic = {
  /** path below help/<language>/, e.g. maintenance/defects */
  id: string
  title: string
  summary: string
  section: HelpSection
  order: number
  audience: HelpAudience
  /** readable without signing in */
  public: boolean
  /** what it is about, one of them is enough; empty: for every club */
  modules: ClubModule[]
  blocks: HelpBlock[]
}
