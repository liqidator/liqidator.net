import { expect, Page, test } from '@playwright/test';

import {
  confirmDetails,
  enterNewPassword,
  expectApp,
  fillInForm,
  logInWithPassword,
  openLink,
  recover,
  register,
  setPassword,
} from './keycloak';

/** Gives the page a device with its own passkeys and answers the question for a name. Returns how to change the device. */
async function useDevice(page: Page, name: string): Promise<(name: string) => Promise<void>> {
  let passkeyName = name;
  page.on('dialog', (dialog) => dialog.accept(passkeyName));
  const cdp = await page.context().newCDPSession(page);
  await cdp.send('WebAuthn.enable');
  const add = async () =>
    (
      await cdp.send('WebAuthn.addVirtualAuthenticator', {
        options: {
          protocol: 'ctap2',
          transport: 'internal',
          hasResidentKey: true,
          hasUserVerification: true,
          isUserVerified: true,
          automaticPresenceSimulation: true,
        },
      })
    ).authenticatorId;
  let authenticatorId = await add();
  return async (other) => {
    await cdp.send('WebAuthn.removeVirtualAuthenticator', { authenticatorId });
    authenticatorId = await add();
    passkeyName = other;
  };
}

async function createPasskey(page: Page): Promise<void> {
  await page.getByRole('button', { name: /^Create (a|another) passkey$/ }).click();
  await page.locator('#registerWebAuthn').click();
}

/** Chromium may offer the passkey by itself; otherwise the button does. */
async function logInWithPasskey(page: Page): Promise<void> {
  await page.context().clearCookies();
  await page.goto('/').catch(() => undefined); // the login can interrupt this navigation
  const button = page.locator('#authenticateWebAuthnButton');
  await button.click({ timeout: 3000 }).catch(() => undefined);
}

/** In a browser without a passkey: with one, Chromium may log in before the password is typed. */
async function expectPasswordLoginElsewhere(page: Page, address: string): Promise<void> {
  const context = await page.context().browser()!.newContext({ baseURL: 'http://localhost:4200' });
  const other = await context.newPage();
  await logInWithPassword(other, address);
  await expectApp(other, address);
  await context.close();
}

const newAddress = (name: string) => `${name}-${Date.now()}@example.com`;

test('register with passkeys only, manage the login methods, and keep the last one', async ({ page, request }) => {
  const address = newAddress('passkey');
  const useOtherDevice = await useDevice(page, 'Laptop');
  await register(page, request, address);
  await expect(page.getByRole('button', { name: 'Finish' })).toHaveCount(0);

  await page.getByRole('button', { name: 'Create a passkey' }).click();
  await page.getByRole('button', { name: 'Choose another way' }).click();
  await createPasskey(page);
  await expect(page.getByText('Passkey: Laptop')).toBeVisible();
  await page.getByRole('button', { name: 'Finish' }).click();
  await expectApp(page, address);

  await logInWithPasskey(page);
  await expectApp(page, address);

  // Keycloak's own page: the only passkey cannot be removed, one of two can.
  await page.getByRole('button', { name: 'Account security' }).click();
  await expect(page.getByText('Laptop')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Delete' })).toHaveCount(0);
  await expect(page.getByRole('link', { name: 'Personal info' })).toHaveCount(0);

  await useOtherDevice('Phone');
  await page.getByRole('button', { name: 'Set up Passkey' }).click();
  await page.locator('#registerWebAuthn').click();
  await expect(page.getByText('Phone')).toBeVisible();
  await page.getByRole('button', { name: 'Delete' }).first().click();
  await page.locator('#kc-accept').click();
  await expect(page.getByText('Phone')).toBeVisible();
  await expect(page.getByText('Laptop')).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Delete' })).toHaveCount(0);

  await page.getByRole('button', { name: 'Set up Password' }).click();
  await enterNewPassword(page);
  await expect(page.getByText('Phone')).toBeVisible(); // back on the page of the login methods

  await logInWithPasskey(page);
  await expectApp(page, address);
  await expectPasswordLoginElsewhere(page, address);
});

test('register with a password and two passkeys, and log in with either', async ({ page, request }) => {
  const address = newAddress('both');
  const useOtherDevice = await useDevice(page, 'Laptop');
  await register(page, request, address);
  await setPassword(page);
  await createPasskey(page);
  await expect(page.getByText('Passkey: Laptop')).toBeVisible();
  await useOtherDevice('Phone');
  await createPasskey(page);
  await expect(page.getByText('Passkey: Phone')).toBeVisible();
  await page.getByRole('button', { name: 'Finish' }).click();
  await expectApp(page, address);

  await logInWithPasskey(page);
  await expectApp(page, address);

  await expectPasswordLoginElsewhere(page, address);
});

test('recover from a lost passkey on another device', async ({ page, browser, request }) => {
  const address = newAddress('lost');
  await useDevice(page, 'Lost phone');
  await register(page, request, address);
  await createPasskey(page);
  await page.getByRole('button', { name: 'Finish' }).click();
  await expectApp(page, address);

  const context = await browser.newContext({ baseURL: 'http://localhost:4200' });
  const other = await context.newPage();
  await useDevice(other, 'New phone');
  await recover(other, request, address, 2);

  await expect(other.getByRole('button', { name: 'Finish' })).toHaveCount(0);
  await createPasskey(other);
  await other.getByRole('button', { name: 'Remove passkey Lost phone' }).click();
  await expect(other.getByText('Passkey: Lost phone')).toHaveCount(0);
  await other.getByRole('button', { name: 'Finish' }).click();
  await expectApp(other, address);
  await logInWithPasskey(other);
  await expectApp(other, address);
  await context.close();
});

test('open the link in another browser, then log in with the password', async ({ page, browser, request }) => {
  const address = newAddress('other-browser');
  await fillInForm(page, address);

  const context = await browser.newContext();
  const other = await context.newPage();
  await openLink(other, request, address);
  await other.getByRole('link', { name: /proceed/i }).click();
  await confirmDetails(other);
  await setPassword(other);
  await other.getByRole('button', { name: 'Finish' }).click();
  await expect(other.getByText('Your account has been updated.')).toBeVisible();
  await context.close();

  await logInWithPassword(page, address);
  await expectApp(page, address);
});

test('leave halfway, continue with a recovery and correct the date of birth', async ({ page, browser, request }) => {
  const address = newAddress('halfway');
  await register(page, request, address);
  await page.close();

  const context = await browser.newContext({ baseURL: 'http://localhost:4200' });
  const other = await context.newPage();
  await recover(other, request, address, 2);
  await confirmDetails(other, '1991-07-08');
  await setPassword(other);
  await other.getByRole('button', { name: 'Finish' }).click();
  await expectApp(other, address, '1991-07-08');
  await context.close();
});

test('register again before the link is used: the newly entered date counts', async ({ page, request }) => {
  test.setTimeout(120_000);
  const address = newAddress('again');
  await fillInForm(page, address, '1980-01-01');
  await page.waitForTimeout(61_000); // at most one email per address in a minute
  await page.context().clearCookies();
  await fillInForm(page, address);
  await openLink(page, request, address, 2);
  await confirmDetails(page);
  await setPassword(page);
  await page.getByRole('button', { name: 'Finish' }).click();
  await expectApp(page, address);
});
