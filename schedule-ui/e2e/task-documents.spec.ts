import { expect, test } from './support/test'

const manual = { title: 'Wartungshandbuch', url: 'https://docs.example.com/handbuch.pdf' }
const template = { id: 't1', title: 'Rumpf reinigen', description: null, documents: [manual], level: 'BEGINNER', durationMinutes: 60, category: 'AIRCRAFT', aircraftTypes: [], checklist: ['Innen'], prerequisites: [] }
const task = {
  id: 'k1', aircraftId: 'a1', aircraftLabel: 'ASK 21 · D-1234', aircraftType: 'ASK 21', aircraftCategory: 'AIRCRAFT', workshopId: null, templateId: 't1', title: 'Rumpf reinigen',
  description: 'Mit viel Wasser.', templateDocuments: [manual], documents: [{ title: null, url: 'https://docs.example.com/eigenes.pdf' }], level: 'BEGINNER', status: 'OPEN',
  durationMinutes: 60, deadline: null, fromTemplate: true, defect: null, doneBy: null, doneAt: null, signedBy: null, signedAt: null,
  checklistTotal: 0, checklistDone: 0, noteCount: 0, checklist: [], notes: [], materials: [], history: [], prerequisites: []
}

test.describe('Dokumente an Aufgaben', () => {
  test('Wartungs-Admins verlinken in einer Vorlage mehrere Dokumente', async ({ page, loginAs }) => {
    await loginAs('admin')
    let saved: any = null
    await page.route(/\/maintenance\/templates(\/t1)?$/, async (route) => {
      if (route.request().resourceType() === 'document') {
        return route.fallback()
      }
      if (route.request().method() === 'PUT') {
        saved = route.request().postDataJSON()
        return route.fulfill({ json: { ...template, ...saved } })
      }
      return route.request().method() === 'GET' ? route.fulfill({ json: [saved ? { ...template, ...saved } : template] }) : route.fallback()
    })
    await page.goto('/maintenance/templates')
    await page.getByRole('button', { name: 'Vorlage bearbeiten' }).click()
    const dialog = page.getByRole('dialog')
    await dialog.getByRole('button', { name: 'Link hinzufügen' }).click()
    await dialog.getByRole('textbox', { name: 'Bezeichnung' }).nth(1).fill('Checkliste des Herstellers')
    await expect(dialog.getByRole('button', { name: 'Speichern' })).toBeDisabled()
    await dialog.getByRole('textbox', { name: 'Webadresse' }).nth(1).fill('docs.example.com/liste.pdf')
    await dialog.getByRole('button', { name: 'Speichern' }).click()
    await expect(page.getByRole('link', { name: 'Checkliste des Herstellers' })).toBeVisible()
    expect(saved.documents).toEqual([manual, { title: 'Checkliste des Herstellers', url: 'docs.example.com/liste.pdf' }])
  })

  test('jedes Dokument der Aufgabe öffnet sich in einem neuen Tab', async ({ page, context, loginAs }) => {
    await loginAs('user')
    await context.route('https://docs.example.com/**', route => route.fulfill({ contentType: 'text/html', body: 'Dokument' }))
    await page.route(/\/maintenance\/aircraft\/a1\/tasks/, route => route.fulfill({ json: [task] }))
    await page.route(/\/api\/v1\/maintenance\/aircraft\/a1$/, route => route.fulfill({ json: { id: 'a1', category: 'AIRCRAFT', type: 'ASK 21', registration: 'D-1234', workshop: null, unscheduledTaskCount: 1, openDefectCount: 0 } }))
    await page.route(/\/maintenance\/aircraft\/a1\/defects/, route => route.fulfill({ json: [] }))
    await page.route(/\/maintenance\/tasks\/k1$/, route => route.fulfill({ json: task }))
    await page.route(/\/maintenance\/workshop(\?|$)/, route => route.fulfill({ json: [] }))
    await page.goto('/maintenance/a1?task=k1')
    const dialog = page.getByRole('dialog')
    await expect(dialog.getByRole('link', { name: /Wartungshandbuch/ })).toBeVisible()
    for (const [name, url] of [[/Wartungshandbuch/, manual.url], [/Dokument öffnen/, 'https://docs.example.com/eigenes.pdf']] as const) {
      const opened = context.waitForEvent('page')
      await dialog.getByRole('link', { name }).click()
      const tab = await opened
      await expect(tab).toHaveURL(url)
      await tab.close()
    }
    await expect(dialog).toBeVisible()
  })
})
