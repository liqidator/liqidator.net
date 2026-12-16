import { expect, test } from '@playwright/test';

const password = process.env['LIQIDATOR_TEST_USER_PASSWORD'];

test('create, show, delete and recreate a user', async ({ page }) => {
  expect(password, 'set LIQIDATOR_TEST_USER_PASSWORD (from .env)').toBeTruthy();

  // 1. Log in through Keycloak: the user list answers 401 and the app starts the login.
  await page.goto('/');
  await page.locator('#username').fill('tester');
  await page.locator('#password').fill(password!);
  await page.locator('#kc-login').click();

  await page.waitForURL('http://localhost:4200/');
  await page.getByLabel('Email').fill('ada@example.com');
  await page.getByLabel('First name').fill('Ada');
  await page.getByLabel('Last name').fill('Lovelace');
  await page.getByRole('button', { name: 'Create' }).click();

  // 2-3. The detail page shows the three values.
  await page.waitForURL(/\/users\/[0-9a-f-]{36}$/);
  const firstId = page.url().split('/').pop()!;
  await expect(page.getByTestId('email')).toHaveText('ada@example.com');
  await expect(page.getByTestId('firstName')).toHaveText('Ada');
  await expect(page.getByTestId('lastName')).toHaveText('Lovelace');

  // The new user is in the list under the form.
  await page.goto('/');
  await expect(page.getByRole('cell', { name: firstId })).toBeVisible();
  await page.goto(`/users/${firstId}`);

  // 4. Delete: back on the form with the same values and a notice.
  await page.getByRole('button', { name: 'Delete' }).click();
  await page.waitForURL('http://localhost:4200/');
  await expect(page.getByRole('status')).toContainText('User deleted');
  await expect(page.getByLabel('Email')).toHaveValue('ada@example.com');
  await expect(page.getByLabel('First name')).toHaveValue('Ada');
  await expect(page.getByLabel('Last name')).toHaveValue('Lovelace');

  await expect(page.getByRole('cell', { name: firstId })).toHaveCount(0);

  // 5. Recreate: a new id, the same values.
  await page.getByRole('button', { name: 'Create' }).click();
  await page.waitForURL(/\/users\/[0-9a-f-]{36}$/);
  const secondId = page.url().split('/').pop()!;
  expect(secondId).not.toBe(firstId);
  await expect(page.getByTestId('email')).toHaveText('ada@example.com');
  await expect(page.getByTestId('firstName')).toHaveText('Ada');
  await expect(page.getByTestId('lastName')).toHaveText('Lovelace');

  // 6. The first id is gone.
  await page.goto(`/users/${firstId}`);
  await expect(page.getByRole('alert')).toContainText('User not found');
});
