import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { vi } from 'vitest';
import { routes } from '../app.routes';
import { LOGIN_URL, NAVIGATE, authInterceptor } from '../auth.interceptor';

const PAGE = '/api/identity/v1/pages/registration';
const EMAIL_SUBMITTED = `${PAGE}/actions/emailSubmitted`;
const CODE_SUBMITTED = `${PAGE}/actions/codeSubmitted`;
const LOGIN_COMPLETED = `${PAGE}/actions/loginCompleted`;

async function open(url: string) {
  const login = vi.fn();
  TestBed.configureTestingModule({
    providers: [
      provideRouter(routes),
      provideHttpClient(withInterceptors([authInterceptor])),
      provideHttpClientTesting(),
      { provide: NAVIGATE, useValue: login },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const harness = await RouterTestingHarness.create();
  const router = TestBed.inject(Router);
  void router.navigateByUrl(url);
  const request = (path: string) => vi.waitFor(() => http.expectOne(path));
  const text = () => {
    harness.detectChanges();
    return harness.routeNativeElement?.textContent ?? '';
  };
  const element = () => {
    harness.detectChanges();
    return harness.routeNativeElement!;
  };
  const type = (name: string, value: string) => {
    const input = element().querySelector<HTMLInputElement>(`input[name=${name}]`)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  };
  const click = (label: string) => {
    const button = [...element().querySelectorAll('button')].find((b) => b.textContent?.trim() === label)!;
    expect(button.disabled).toBe(false);
    button.click();
  };
  const submit = () => element().querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
  return { http, router, login, request, text, element, type, click, submit };
}

describe('first login', () => {
  it('aNewPersonIsRegisteredAndSentToTheApp', async () => {
    const { router, request } = await open('/');
    (await request(PAGE)).flush({ state: 'NOT_STARTED' });
    (await request(PAGE)).flush({ state: 'NOT_STARTED' });
    expect(router.url).toBe('/registration');

    const action = await request(LOGIN_COMPLETED);
    expect(action.request.method).toBe('POST');
    action.flush({ status: 'COMPLETED', refresh: 'NONE', navigation: { page: 'user-management' } });

    (await request(PAGE)).flush({ state: 'REGISTERED' });
    await vi.waitFor(() => expect(router.url).toBe('/'));
  });

  it('aRegisteredPersonOpensTheRequestedPageAndIsAskedOnce', async () => {
    const { http, router, request } = await open('/users/7');
    (await request(PAGE)).flush({ state: 'REGISTERED' });
    await vi.waitFor(() => expect(router.url).toBe('/users/7'));

    await router.navigateByUrl('/');
    expect(router.url).toBe('/');
    http.expectNone(PAGE);
  });

  it('anEnteredEmailIsVerifiedWithTheCode', async () => {
    const { http, router, request, text, element, type, submit } = await open('/registration');
    (await request(PAGE)).flush({ state: 'EMAIL_REQUIRED', email: 'token@example.com' });
    http.expectNone(LOGIN_COMPLETED);
    expect(element().querySelector<HTMLInputElement>('input[name=email]')!.value).toBe('token@example.com');

    type('email', ' ada@example.com ');
    submit();
    const email = await request(EMAIL_SUBMITTED);
    expect(email.request.body).toEqual({ email: 'ada@example.com' });
    expect(element().querySelector('button')!.disabled).toBe(true);
    email.flush({ status: 'ACCEPTED', refresh: 'PAGE' }, { status: 202, statusText: 'Accepted' });
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'ada@example.com' });
    expect(text()).toContain('ada@example.com');
    await vi.waitFor(() => expect(document.activeElement).toBe(element().querySelector('input[name=code]')));

    type('code', ' 012 345 ');
    submit();
    const code = await request(CODE_SUBMITTED);
    expect(code.request.body).toEqual({ code: '012345' });
    code.flush({ status: 'COMPLETED', refresh: 'NONE', navigation: { page: 'user-management' } });
    (await request(PAGE)).flush({ state: 'REGISTERED' });
    await vi.waitFor(() => expect(router.url).toBe('/'));
  });

  it.each([
    ['codeWrong', 'not right'],
    ['codeExpired', 'has expired'],
    ['tooManyAttempts', 'wrong too often'],
    ['requestInProgress', 'still being processed'],
    ['somethingNew', 'did not work'],
  ])('aRefusedCodeKeepsTheFormAndSaysWhy: %s', async (code, message) => {
    const { request, element, type, submit } = await open('/registration');
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'ada@example.com' });
    type('code', '111111');
    submit();
    (await request(CODE_SUBMITTED)).flush({ code }, { status: 409, statusText: 'Conflict' });

    expect(element().querySelector('[role=alert]')!.textContent).toContain(message);
    expect(element().querySelector<HTMLInputElement>('input[name=code]')!.value).toBe('111111');
  });

  it('aNewCodeGoesToTheSameAddress', async () => {
    const { request, text, click } = await open('/registration');
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'ada@example.com' });

    click('Send a new code');
    const first = await request(EMAIL_SUBMITTED);
    expect(first.request.body).toEqual({ email: 'ada@example.com' });
    first.flush({ code: 'tooManyCodes' }, { status: 409, statusText: 'Conflict' });
    expect(text()).toContain('Try again tomorrow');

    click('Send a new code');
    (await request(EMAIL_SUBMITTED)).flush({ status: 'ACCEPTED', refresh: 'PAGE' });
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'ada@example.com' });
    expect(text()).toContain('at most one code a minute');
    expect(text()).not.toContain('Try again tomorrow');
  });

  it('aWrongAddressCanBeCorrected', async () => {
    const { request, text, type, click, submit } = await open('/registration');
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'typo@example.com' });

    click('Use another address');
    type('email', 'nonsense');
    submit();
    (await request(EMAIL_SUBMITTED)).flush({}, { status: 400, statusText: 'Bad Request' });
    expect(text()).toContain('valid email address');

    type('email', 'ada@example.com');
    submit();
    (await request(EMAIL_SUBMITTED)).flush({ code: 'resendTooSoon' }, { status: 409, statusText: 'Conflict' });
    expect(text()).toContain('less than a minute ago');

    submit();
    (await request(EMAIL_SUBMITTED)).flush({ status: 'ACCEPTED', refresh: 'PAGE' });
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'ada@example.com' });
    expect(text()).toContain('We sent a 6-digit code to ada@example.com');
  });

  it('thePersonCanGoBackToAValidCode', async () => {
    const { router, request, element, text, type, click, submit } = await open('/registration');
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'ada@example.com' });

    click('Use another address');
    await vi.waitFor(() => expect(document.activeElement).toBe(element().querySelector('input[name=email]')));
    type('email', 'other@example.com');
    submit();
    (await request(EMAIL_SUBMITTED)).flush({ code: 'tooManyCodes' }, { status: 409, statusText: 'Conflict' });
    click('Back to the code');

    expect(text()).not.toContain('Try again tomorrow');
    type('code', '012345');
    submit();
    (await request(CODE_SUBMITTED)).flush({}, { status: 504, statusText: 'Gateway Timeout' });
    expect(text()).toContain('did not work');

    // The answer was lost, but the code was accepted.
    submit();
    const again = await request(CODE_SUBMITTED);
    expect(again.request.body).toEqual({ code: '012345' });
    again.flush({ status: 'COMPLETED', refresh: 'NONE', navigation: { page: 'user-management' } });
    (await request(PAGE)).flush({ state: 'REGISTERED' });
    await vi.waitFor(() => expect(router.url).toBe('/'));
  });

  it('withoutASessionASubmitStartsTheLogin', async () => {
    const { login, request, element, type, submit } = await open('/registration');
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'ada@example.com' });
    type('code', '012345');
    submit();
    (await request(CODE_SUBMITTED)).flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(login).toHaveBeenCalledWith(LOGIN_URL);
    expect(element().querySelector('[role=alert]')).toBeNull();
  });

  it('aFailedReloadAfterASentCodeOffersAnotherTry', async () => {
    const { request, text, click } = await open('/registration');
    (await request(PAGE)).flush({ state: 'EMAIL_REQUIRED', email: 'ada@example.com' });
    click('Send code');
    (await request(EMAIL_SUBMITTED)).flush({ status: 'ACCEPTED', refresh: 'PAGE' });
    (await request(PAGE)).flush({}, { status: 502, statusText: 'Bad Gateway' });
    click('Try again');
    (await request(PAGE)).flush({ state: 'CODE_SENT', email: 'ada@example.com' });
    expect(text()).toContain('We sent a 6-digit code');
  });

  it('aDeletedUserIsToldSo', async () => {
    const { http, request, text } = await open('/registration');
    (await request(PAGE)).flush({ state: 'USER_DELETED' });
    expect(text()).toContain('was deleted');
    http.expectNone(LOGIN_COMPLETED);
  });

  it('aChangedStateReloadsThePage', async () => {
    const { request, text } = await open('/registration');
    (await request(PAGE)).flush({ state: 'NOT_STARTED' });
    (await request(LOGIN_COMPLETED)).flush({ status: 'COMPLETED', refresh: 'PAGE' });
    (await request(PAGE)).flush({ state: 'EMAIL_REQUIRED' });
    expect(text()).toContain('we need an email address');
  });

  it('aFailureOffersAnotherTry', async () => {
    const { request, text } = await open('/registration');
    (await request(PAGE)).flush({ state: 'COMPLETING' });
    (await request(LOGIN_COMPLETED)).flush({}, { status: 502, statusText: 'Bad Gateway' });
    expect(text()).toContain('Try again');
  });

  it('aFailingCheckDoesNotLockTheApp', async () => {
    const { router, request } = await open('/users/7');
    (await request(PAGE)).flush({}, { status: 502, statusText: 'Bad Gateway' });
    await vi.waitFor(() => expect(router.url).toBe('/users/7'));
  });

  it('withoutASessionTheLoginStarts', async () => {
    const { login, request } = await open('/users/7');
    (await request(PAGE)).flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(login).toHaveBeenCalledWith(LOGIN_URL);
  });
});
