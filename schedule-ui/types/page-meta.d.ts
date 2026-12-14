declare module '#app' {
  interface PageMeta {
    /** help topic of the page (help/<language>/<topic>.md), optionally with a section: 'maintenance/defects#report' */
    help?: string
    /** the page belongs to these modules, the club has to use one of them (middleware/modules.global.ts); none = always there */
    modules?: import('~/composables/useModules').ClubModule[]
  }
}

export {}
