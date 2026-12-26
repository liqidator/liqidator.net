import { expect, Page, test } from '@playwright/test';

import { expectApp, KEYCLOAK, openLink, PASSWORD, register, setPassword } from './keycloak';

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

const newAddress = (name: string) => `${name}-${Date.now()}@example.com`;

test('register with passkeys only, manage them, and keep the last one', async ({ page, request }) => {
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
  const signingIn = `${KEYCLOAK}/account/account-security/signing-in`;
  await page.goto(signingIn);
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

  const elsewhere = await page.context().browser()!.newContext({ baseURL: 'http://localhost:4200' });
  const other = await elsewhere.newPage();
  await other.goto('/');
  await other.locator('#username').fill(address);
  await other.locator('#password').fill(PASSWORD);
  await other.locator('#kc-login').click();
  await expectApp(other, address);
  await elsewhere.close();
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
  await other.goto('/');
  await other.getByRole('link', { name: 'Forgot password or lost passkey?' }).click();
  await other.getByLabel('Email').fill(address);
  await other.getByRole('button', { name: 'Submit' }).click();
  await expect(other.getByRole('heading', { name: 'Check your email' })).toBeVisible();
  await openLink(other, request, address, 2);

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
