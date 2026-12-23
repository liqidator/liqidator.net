import { APIRequestContext, expect, test } from '@playwright/test';

const password = process.env['LIQIDATOR_TEST_USER_PASSWORD'];
const MAILPIT = 'http://localhost:8025/api/v1';

/** The code in the newest email to this address. */
async function codeSentTo(request: APIRequestContext, address: string): Promise<string> {
  let id = '';
  await expect
    .poll(async () => {
      const found = await (await request.get(`${MAILPIT}/search`, { params: { query: `to:"${address}"` } })).json();
      id = found.messages[0]?.ID ?? '';
      return id;
    }, { timeout: 15_000 })
    .not.toBe('');
  const { Text } = await (await request.get(`${MAILPIT}/message/${id}`)).json();
  return /code is (\d{6})/.exec(Text)![1];
}

test('a person without a verified email proves one with a code', async ({ page, request }) => {
  expect(password, 'set LIQIDATOR_TEST_USER_PASSWORD (from .env)').toBeTruthy();
  const address = `ada-${Date.now()}@example.com`;

  await page.goto('/');
  await page.locator('#username').fill('newcomer');
  await page.locator('#password').fill(password!);
  await page.locator('#kc-login').click();

  // Fails here on a second run: `newcomer` is registered already. See the README for a new start.
  await page.waitForURL('http://localhost:4200/registration');
  await expect(page.getByLabel('Email')).toHaveValue('newcomer@example.com');
  await page.getByLabel('Email').fill(address);
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.getByText(address)).toBeVisible();

  const code = await codeSentTo(request, address);
  await page.getByLabel('Code').fill(code === '000000' ? '000001' : '000000');
  await page.getByRole('button', { name: 'Finish registration' }).click();
  await expect(page.getByRole('alert')).toContainText('not right');

  // Reloading does not lose the step.
  await page.reload();
  await page.getByLabel('Code').fill(code);
  await page.getByRole('button', { name: 'Finish registration' }).click();

  await page.waitForURL('http://localhost:4200/');
  await expect(page.getByRole('cell', { name: address, exact: true })).toBeVisible();
});
