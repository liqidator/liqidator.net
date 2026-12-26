import { APIRequestContext, expect, Page } from '@playwright/test';

export const KEYCLOAK = 'http://localhost:8180/realms/liqidator';
export const PASSWORD = 'a-Quite-uncommon-1';
const MAILPIT = 'http://localhost:8025/api/v1';

/** Opens the link in the newest email to this address, once `count` emails have arrived. */
export async function openLink(page: Page, request: APIRequestContext, address: string, count = 1): Promise<void> {
  let id = '';
  await expect
    .poll(async () => {
      const found = await (await request.get(`${MAILPIT}/search`, { params: { query: `to:"${address}"` } })).json();
      id = found.messages[0]?.ID ?? '';
      return found.messages.length;
    }, { timeout: 15_000 })
    .toBeGreaterThanOrEqual(count);
  const { Text } = await (await request.get(`${MAILPIT}/message/${id}`)).json();
  await page.goto(/http\S+action-token\S+/.exec(Text)![0]);
}

/** Fills in the registration form, opens the link and confirms the details: the choice of login methods is next. */
export async function register(page: Page, request: APIRequestContext, address: string): Promise<void> {
  await page.goto('/');
  await page.getByRole('link', { name: 'Register' }).click();
  await page.getByLabel('Email').fill(address);
  await page.getByLabel('First name').fill('Ada');
  await page.getByLabel('Last name').fill('Lovelace');
  await expect(page.getByLabel('Date of birth')).toHaveAttribute('type', 'date'); // the browser's calendar
  await page.getByLabel('Date of birth').fill('1990-05-06');
  await page.getByRole('button', { name: 'Register' }).click();
  await expect(page.getByRole('heading', { name: 'Check your email' })).toBeVisible();

  await openLink(page, request, address);
  await expect(page.getByRole('heading', { name: 'Are these your details?' })).toBeVisible();
  await expect(page.getByLabel('Date of birth')).toHaveValue('1990-05-06');
  await page.getByRole('button', { name: 'Continue' }).click();
}

export async function setPassword(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Set a password' }).click();
  await page.locator('#password-new').fill(PASSWORD);
  await page.locator('#password-confirm').fill(PASSWORD);
  await page.getByRole('button', { name: 'Submit' }).click();
}

/** The app is open and lists the person, so the core knows them as well. */
export async function expectApp(page: Page, address: string): Promise<void> {
  await page.waitForURL('http://localhost:4200/');
  await expect(page.getByRole('cell', { name: address, exact: true })).toHaveCount(1);
}
