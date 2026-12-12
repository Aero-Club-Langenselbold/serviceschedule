import { describe, expect, it } from 'vitest'
import { parseBlocks, parseFrontmatter, parseInline, plainBlock } from '~/help/markdown'

describe('help markdown', () => {
  it('parses headings with their anchor', () => {
    expect(parseBlocks('## Mangel melden {#report}')).toEqual([{ type: 'heading', level: 2, id: 'report', children: [{ type: 'text', text: 'Mangel melden' }] }])
  })

  it('refuses a heading without anchor', () => {
    expect(() => parseBlocks('## Mangel melden')).toThrow()
    expect(() => parseBlocks('## Mangel melden {#report}\nText ohne Leerzeile')).toThrow()
  })

  it('parses inline markup, also nested', () => {
    expect(parseInline('Tippe auf {{t:common.save}}, **siehe [hier](help:a/b#c)**.')).toEqual([
      { type: 'text', text: 'Tippe auf ' }, { type: 'label', key: 'common.save' }, { type: 'text', text: ', ' },
      { type: 'strong', children: [{ type: 'text', text: 'siehe ' }, { type: 'link', to: 'help:a/b#c', children: [{ type: 'text', text: 'hier' }] }] },
      { type: 'text', text: '.' }
    ])
  })

  it('parses lists with a second level and wrapped lines', () => {
    const [list] = parseBlocks('1. eins\n   weiter\n2. zwei\n   - innen')
    expect(list).toMatchObject({ type: 'list', ordered: true, items: [
      { children: [{ type: 'text', text: 'eins weiter' }], list: null },
      { children: [{ type: 'text', text: 'zwei' }], list: { ordered: false, items: [{ children: [{ type: 'text', text: 'innen' }] }] } }
    ] })
  })

  it('parses hints and pictures', () => {
    expect(parseBlocks('> Achtung\n> genau\n\n![Ein Bild](bild.png)')).toEqual([
      { type: 'note', children: [{ type: 'text', text: 'Achtung genau' }] },
      { type: 'image', src: 'bild.png', alt: [{ type: 'text', text: 'Ein Bild' }] }
    ])
  })

  it('keeps HTML as text', () => {
    expect(parseBlocks('<b>fett</b>')).toEqual([{ type: 'paragraph', children: [{ type: 'text', text: '<b>fett</b>' }] }])
  })

  it('gives the plain text for the search', () => {
    const [list] = parseBlocks('- Tippe auf {{t:common.save}}\n  - **sofort**')
    expect(plainBlock(list!, key => `<${key}>`)).toBe('Tippe auf <common.save> sofort')
  })

  it('splits the attributes from the text', () => {
    expect(parseFrontmatter('---\ntitle: Kiosk: Anmelden\npublic: true\n---\nText')).toEqual({ attributes: { title: 'Kiosk: Anmelden', public: 'true' }, body: 'Text' })
    expect(() => parseFrontmatter('Text')).toThrow()
  })
})
