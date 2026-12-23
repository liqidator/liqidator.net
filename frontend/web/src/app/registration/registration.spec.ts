import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { vi } from 'vitest';
import { routes } from '../app.routes';
import { LOGIN_URL, NAVIGATE, authInterceptor } from '../auth.interceptor';

const PAGE = '/api/identity/v1/pages/registration';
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
  return { http, router, login, request, text };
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

  it('withoutAVerifiedEmailThePageSaysSo', async () => {
    const { http, request, text } = await open('/registration');
    (await request(PAGE)).flush({ state: 'EMAIL_REQUIRED' });
    expect(text()).toContain('no verified email address');
    http.expectNone(LOGIN_COMPLETED);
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
    expect(text()).toContain('no verified email address');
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
