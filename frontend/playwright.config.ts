import { defineConfig, devices } from '@playwright/test';

// En local, le mot de passe des comptes de démonstration vient du fichier .env du projet.
try {
  process.loadEnvFile('../.env');
} catch {
  // Pas de fichier .env : la CI fournit les variables d'environnement.
}

/**
 * Tests de bout en bout sur l'application réelle : JAR Spring Boot, front embarqué et PostgreSQL.
 * L'application doit tourner avant le lancement, par défaut sur http://localhost:8080.
 */
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.e2e.ts',
  fullyParallel: true,
  forbidOnly: !!process.env['CI'],
  retries: process.env['CI'] ? 1 : 0,
  reporter: process.env['CI']
    ? [
        ['list'],
        ['html', { open: 'never' }],
        ['junit', { outputFile: 'test-results/e2e-junit.xml' }],
      ]
    : [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env['E2E_BASE_URL'] ?? 'http://localhost:8080',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    locale: 'fr-FR',
    timezoneId: 'Europe/Paris',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
