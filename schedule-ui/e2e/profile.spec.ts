import { expect, test } from './support/test'

test('Mitglieder schalten Nachrichten per WhatsApp ab', async ({ page, api, loginAs }) => {
  await loginAs('user')
  await page.goto('/profile')
  const toggle = page.getByRole('switch', { name: 'Benachrichtigungen per WhatsApp erhalten' })
  await expect(toggle).toBeChecked()
  await toggle.click()
  await expect(toggle).not.toBeChecked()
  expect(api.state.whatsAppNotifications).toBe(false)
  await page.reload()
  await expect(toggle).not.toBeChecked()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
})

test('Browser übersetzen das Wort „PIN“ nicht', async ({ page, loginAs }) => {
  await loginAs('user')
  await page.goto('/profile')
  await expect(page.locator('[data-pin-label]')).toHaveText('PIN')
  await expect(page.locator('[data-pin-label]')).toHaveAttribute('translate', 'no')
})

test('Dialoge schließen nur über ihre Knöpfe', async ({ page, loginAs }) => {
  await loginAs('user')
  await page.goto('/maintenance/defects')
  await page.getByRole('button', { name: 'Mangel melden' }).first().click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('textbox', { name: 'Titel' }).fill('Haube klemmt')
  await page.mouse.click(3, 3)
  await page.keyboard.press('Escape')
  // a closing dialog would still be there for the time of its animation
  await page.waitForTimeout(500)
  await expect(dialog.getByRole('textbox', { name: 'Titel' })).toHaveValue('Haube klemmt')
  await dialog.getByRole('button', { name: 'Abbrechen' }).click()
  await expect(dialog).toHaveCount(0)
})

test('„Alle als gelesen markieren“ bleibt in der Liste der Benachrichtigungen', async ({ page, api, loginAs }) => {
  api.state.notifications.push({ id: 'n-box', type: 'DEFECT_REPORTED', actor: null, read: false, createdAt: new Date().toISOString(), defect: null, checklist: null, request: null, event: null } as any)
  await loginAs('user')
  await page.goto('/profile')
  await page.locator('[data-notification-bell]').click()
  const list = (await page.locator('[data-notification-list]').boundingBox())!
  const button = (await page.locator('[data-mark-all-read]').boundingBox())!
  expect(button.x).toBeGreaterThanOrEqual(list.x)
  expect(button.x + button.width).toBeLessThanOrEqual(list.x + list.width)
})
