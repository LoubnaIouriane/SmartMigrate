import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { expect, test } from '@playwright/test'

test('runs the migration through the React screens and downloads the real ZIP', async ({ page }, testInfo) => {
  const archive = testInfo.outputPath('postal.zip')
  execFileSync(process.env.SMARTMIGRATE_E2E_PYTHON || 'python', ['../scripts/archive-demo.py', archive])

  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Du monolithe aux microservices.' })).toBeVisible()
  await page.getByRole('link', { name: 'Importer un projet' }).click()
  await expect(page.getByRole('heading', { name: 'Importer un monolithe' })).toBeVisible()
  await page.locator('input[type=file]').setInputFiles({
    name: 'broken.zip',
    mimeType: 'application/zip',
    buffer: Buffer.from('invalid ZIP'),
  })
  await page.getByRole('button', { name: 'Importer l’archive' }).click()
  await expect(page.getByRole('alert')).toContainText('Un projet Maven unique')

  await page.locator('input[type=file]').setInputFiles(archive)
  await page.getByRole('button', { name: 'Importer l’archive' }).click()
  await expect(page.getByRole('heading', { name: 'postal.zip' })).toBeVisible()
  await page.getByRole('button', { name: 'Lancer l’analyse' }).click()
  await expect(page.getByRole('tab', { name: 'Composants (8)' })).toBeVisible()
  await page.getByRole('textbox', { name: 'Filtrer les composants' }).fill('BillingService')
  await expect(page.getByRole('cell', { name: 'BillingService', exact: true })).toBeVisible()
  await expect(page.getByRole('cell', { name: 'ShipmentService', exact: true })).toHaveCount(0)
  await page.getByRole('tab', { name: 'Graphe', exact: true }).click()
  await expect(page.getByLabel('Graphe des dépendances')).toBeVisible()
  await expect(page.locator('.react-flow__node')).toHaveCount(8)
  await page.getByRole('tab', { name: /Relations/ }).click()
  await expect(page.getByRole('cell', { name: 'com.smartpostal.demo.shipment.persistence.ShipmentLookup' }).first()).toBeVisible()

  await page.getByRole('link', { name: 'Découpage', exact: true }).first().click()
  await page.getByRole('button', { name: 'Proposer un découpage' }).click()
  const names = page.getByRole('textbox', { name: 'Nom du service' })
  await expect(names).toHaveCount(2)
  await names.first().fill('invoice-service')
  const billingComponent = page.getByRole('combobox', { name: 'Service de com.smartpostal.demo.billing.BillingService' })
  await billingComponent.selectOption({ label: 'shipment-service' })
  await page.getByRole('button', { name: 'Enregistrer', exact: true }).click()
  await expect(page.getByText('Modifications enregistrées.')).toBeVisible()
  await page.reload()
  await expect(names.first()).toHaveValue('invoice-service')
  await expect(billingComponent).toHaveValue('1')
  await billingComponent.selectOption({ label: 'invoice-service' })
  await page.getByRole('button', { name: 'Valider le découpage' }).click()
  await expect(page.getByText('Découpage validé.')).toBeVisible()

  await page.getByRole('navigation', { name: 'Étapes du projet' }).getByRole('link', { name: 'Résultats' }).click()
  await page.getByRole('button', { name: 'Générer les services' }).click()
  await expect(page.getByRole('heading', { name: 'Services générés' })).toBeVisible({ timeout: 20_000 })
  await expect(page.getByText('invoice-service', { exact: true })).toBeVisible()
  await expect(page.getByText(/REST \| .*BillingService.*ShipmentLookup/)).toBeVisible()
  await page.getByRole('button', { name: 'Compiler les services' }).click()
  const downloadLink = page.getByRole('link', { name: 'Télécharger le ZIP' })
  await expect(downloadLink).toBeVisible({ timeout: 270_000 })
  const acceptable = process.env.SMARTMIGRATE_REQUIRE_DOCKER === '1'
    ? /Compilation réussie/ : /Compilation réussie|Compilateur indisponible/
  await expect(page.getByText(acceptable)).toHaveCount(2)
  await page.getByText('Journal Maven').first().click()
  await expect(page.locator('pre').first()).toBeVisible()
  const pending = page.waitForEvent('download')
  await downloadLink.click()
  const download = await pending
  const path = await download.path()
  expect(download.suggestedFilename()).toMatch(/^migration-.+\.zip$/)
  expect(readFileSync(path).subarray(0, 4)).toEqual(Buffer.from([80, 75, 3, 4]))

  await page.getByRole('navigation', { name: 'Navigation principale' }).getByRole('link', { name: 'Projets' }).click()
  await expect(page.getByRole('row', { name: /postal.zip.*ZIP.*Rapport disponible/ })).toBeVisible()
})

test('shows the Git form and a server-side validation error on mobile', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/import')
  await page.getByRole('tab', { name: 'Dépôt Git' }).click()
  await page.getByRole('textbox', { name: 'Adresse d’un dépôt GitHub public' }).fill('https://example.org/org/repo')
  await page.getByRole('button', { name: 'Importer le dépôt' }).click()
  await expect(page.getByRole('alert')).toContainText('Adresse attendue')
  await expect(page.getByRole('tab', { name: 'Dépôt Git' })).toBeInViewport()
})
test('imports a public GitHub repository from the browser', async ({ page }) => {
  test.skip(process.env.SMARTMIGRATE_TEST_PUBLIC_GIT !== '1', 'Requires access to GitHub.')
  await page.goto('/import')
  await page.getByRole('tab', { name: 'Dépôt Git' }).click()
  await page.getByRole('textbox', { name: /dépôt GitHub public/ }).fill('https://github.com/spring-projects/spring-petclinic')
  await page.getByRole('button', { name: 'Importer le dépôt' }).click()
  await expect(page.getByRole('heading', { name: 'spring-petclinic' })).toBeVisible({ timeout: 65_000 })
  await expect(page.getByRole('button', { name: 'Lancer l’analyse' })).toBeVisible()
})
