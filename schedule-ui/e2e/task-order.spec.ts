import { expect, test } from './support/test'

const base = {
  aircraftId: 'a1', aircraftLabel: 'ASK 21 · D-1234', aircraftType: 'ASK 21', aircraftCategory: 'AIRCRAFT', workshopId: null, templateId: null, description: null, templateDocuments: [], documents: [],
  level: 'BEGINNER', status: 'OPEN', durationMinutes: null, deadline: null, fromTemplate: false, defect: null, doneBy: null, doneAt: null, signedBy: null, signedAt: null,
  checklistTotal: 0, checklistDone: 0, noteCount: 0, checklist: [], notes: [], materials: [], history: [], taskCategory: null, prerequisites: []
}
const remove = { ...base, id: 'k1', title: 'Sitzwanne ausbauen' }
const install = { ...base, id: 'k2', title: 'Sitzwanne einbauen', prerequisites: [{ id: 'k1', title: 'Sitzwanne ausbauen', status: 'OPEN' }] }

test('Eine Aufgabe wartet auf ihre Vorbedingung, Wartungs-Admins legen sie fest', async ({ page, loginAs }) => {
  await loginAs('admin')
  let tasks: any[] = [remove, { ...install, prerequisites: [] }]
  let saved: any = null
  const moves: string[] = []
  await page.route(/\/maintenance\/aircraft\/a1\/tasks/, route => route.fulfill({ json: tasks }))
  await page.route(/\/api\/v1\/maintenance\/aircraft\/a1$/, route => route.fulfill({ json: { id: 'a1', category: 'AIRCRAFT', type: 'ASK 21', registration: 'D-1234', workshop: null, unscheduledTaskCount: 2, openDefectCount: 0 } }))
  await page.route(/\/maintenance\/aircraft\/a1\/defects/, route => route.fulfill({ json: [] }))
  await page.route(/\/maintenance\/workshop(\?|$)/, route => route.fulfill({ json: [] }))
  await page.route(/\/maintenance\/tasks\/k\d\/status$/, (route) => {
    moves.push(route.request().url())
    return route.fulfill({ json: install })
  })
  await page.route(/\/maintenance\/tasks\/k\d$/, (route) => {
    if (route.request().method() === 'PUT') {
      saved = route.request().postDataJSON()
      tasks = [remove, install]
    }
    return route.fulfill({ json: tasks.find(task => route.request().url().endsWith(task.id)) })
  })

  await page.goto('/maintenance/a1?task=k2')
  await page.getByRole('dialog').getByRole('button', { name: 'Aufgabe bearbeiten' }).click()
  const form = page.getByRole('dialog', { name: 'Aufgabe bearbeiten' })
  await form.getByTestId('task-prerequisites').click()
  // the task itself is not offered
  await expect(page.getByRole('option')).toHaveText(['Sitzwanne ausbauen'])
  await page.getByRole('option', { name: 'Sitzwanne ausbauen' }).click()
  await page.keyboard.press('Escape')
  await form.getByRole('button', { name: 'Speichern' }).click()
  await expect.poll(() => saved?.prerequisiteIds).toEqual(['k1'])

  // the detail opens after saving and is locked
  const detail = page.getByRole('dialog', { name: 'Sitzwanne einbauen' })
  await expect(detail.locator('[data-blocked]')).toBeVisible()
  await expect(detail.getByRole('button', { name: 'Arbeit starten' })).toBeDisabled()
  await detail.getByRole('link', { name: /Sitzwanne ausbauen/ }).click()
  await expect(page.getByRole('dialog', { name: 'Sitzwanne ausbauen' }).getByRole('button', { name: 'Arbeit starten' })).toBeEnabled()
  await page.getByRole('dialog').locator('[data-slot="close"]').click()

  const card = page.locator('li[data-task="k2"]')
  await expect(card.locator('[data-card-blocked]')).toHaveText('Wartet auf: Sitzwanne ausbauen')
  await card.dragTo(page.getByRole('region', { name: 'In Arbeit' }))
  await expect(page.getByText('Zuerst muss erledigt sein: Sitzwanne ausbauen').first()).toBeVisible()
  expect(moves).toEqual([])
})
