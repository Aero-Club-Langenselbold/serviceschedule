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
