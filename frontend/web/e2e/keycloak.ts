import { execFileSync } from 'node:child_process';

import { APIRequestContext, expect, Page } from '@playwright/test';

export const PASSWORD = 'a-Quite-uncommon-1';
const BORN = '1990-05-06';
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

/** Fills in the registration form. The link is in the email. */
export async function fillInForm(page: Page, address: string, born = BORN): Promise<void> {
  await page.goto('/');
  await page.getByRole('link', { name: 'Register' }).click();
  await page.getByLabel('Email').fill(address);
  await page.getByLabel('First name').fill('Ada');
  await page.getByLabel('Last name').fill('Lovelace');
  await expect(page.getByLabel('Date of birth')).toHaveAttribute('type', 'date'); // the browser's calendar
  await page.getByLabel('Date of birth').fill(born);
  await page.getByRole('button', { name: 'Register' }).click();
  await expect(page.getByRole('heading', { name: 'Check your email' })).toBeVisible();
}

/** Confirms the details as they are, or with another date of birth. */
export async function confirmDetails(page: Page, born?: string): Promise<void> {
  await expect(page.getByRole('heading', { name: 'Are these your details?' })).toBeVisible();
  await expect(page.getByLabel('Date of birth')).toHaveValue(BORN);
  if (born) await page.getByLabel('Date of birth').fill(born);
  await page.getByRole('button', { name: 'Continue' }).click();
}

/** Registers up to the choice of login methods. */
export async function register(page: Page, request: APIRequestContext, address: string): Promise<void> {
  await fillInForm(page, address);
  await openLink(page, request, address);
  await confirmDetails(page);
}

/** Asks for a recovery link and opens it; `count` is the number of emails this address then has. */
export async function recover(page: Page, request: APIRequestContext, address: string, count: number): Promise<void> {
  await page.goto('/');
  await page.getByRole('link', { name: 'Forgot password or lost passkey?' }).click();
  await page.getByLabel('Email').fill(address);
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByRole('heading', { name: 'Check your email' })).toBeVisible();
  await openLink(page, request, address, count);
}

export async function logInWithPassword(page: Page, address: string): Promise<void> {
  await page.goto('/');
  await page.locator('#username').fill(address);
  await page.locator('#password').fill(PASSWORD);
  await page.locator('#kc-login').click();
}

export async function setPassword(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Set a password' }).click();
  await enterNewPassword(page);
}

export async function enterNewPassword(page: Page): Promise<void> {
  await page.locator('#password-new').fill(PASSWORD);
  await page.locator('#password-confirm').fill(PASSWORD);
  await page.getByRole('button', { name: 'Submit' }).click();
}

/** The app is open and lists the person, and the database has exactly one user with this date of birth. */
export async function expectApp(page: Page, address: string, born = BORN): Promise<void> {
  await page.waitForURL('http://localhost:4200/');
  await expect(page.getByRole('cell', { name: address, exact: true })).toHaveCount(1);
  expect(usersInDatabase(address)).toBe(`1|${born}`);
}

/** Number of users and their date of birth. No page shows the date (USERS-003), so this asks PostgreSQL. */
function usersInDatabase(address: string): string {
  const psql = ['compose', 'exec', '-T', 'postgres', 'psql', '-U', 'postgres', '-d', 'liqidator', '-tA'];
  return execFileSync('docker', [...psql, '-v', `address=${address}`], {
    input: "SELECT count(*), min(date_of_birth) FROM users.app_user WHERE email = :'address'",
    encoding: 'utf8',
  }).trim();
}
