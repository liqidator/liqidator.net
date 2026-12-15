import { defineConfig } from '@playwright/test';

// Needs the backend of the root README's "Run locally" (compose, core, BFF) and LIQIDATOR_TEST_USER_PASSWORD.
export default defineConfig({
  testDir: './e2e',
  testMatch: '*.e2e.ts', // not *.spec.ts: the Angular unit-test builder collects those
  use: { baseURL: 'http://localhost:4200' },
  webServer: { command: 'npm start', url: 'http://localhost:4200', reuseExistingServer: true },
});
