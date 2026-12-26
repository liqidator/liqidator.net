import { expect, test } from '@playwright/test';

import { expectApp, openLink } from './keycloak';

const password = process.env['LIQIDATOR_TEST_USER_PASSWORD'];

test('an account without a verified email proves it before the first login', async ({ page, request }) => {
  expect(password, 'set LIQIDATOR_TEST_USER_PASSWORD (from .env)').toBeTruthy();

  await page.goto('/');
  await page.locator('#username').fill('newcomer');
  await page.locator('#password').fill(password!);
  await page.locator('#kc-login').click();

  // Fails here on a second run: the email is verified already. frontend/web/README.md says how to start anew.
  await expect(page.getByText('You need to verify your email address')).toBeVisible();
  await openLink(page, request, 'newcomer@example.com');

  await expectApp(page, 'newcomer@example.com', ''); // no date of birth: the account is not self-registered
});
