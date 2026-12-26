import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';
import { App } from './app';
import { LOGIN_URL, NAVIGATE, authInterceptor } from './auth.interceptor';

function clickAccountSecurity() {
  const navigate = vi.fn();
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      provideHttpClient(withInterceptors([authInterceptor])),
      provideHttpClientTesting(),
      { provide: NAVIGATE, useValue: navigate },
    ],
  });
  const app = TestBed.createComponent(App);
  app.detectChanges();
  const host: HTMLElement = app.nativeElement;
  [...host.querySelectorAll('button')].find((b) => b.textContent === 'Account security')!.click();
  const request = TestBed.inject(HttpTestingController).expectOne('/api/identity/v1/pages/account-security');
  const alert = () => {
    app.detectChanges();
    return host.querySelector('[role=alert]')?.textContent;
  };
  return { navigate, request, alert };
}

describe('account security', () => {
  it('opensThePageTheBffNames', () => {
    const { navigate, request, alert } = clickAccountSecurity();
    request.flush({ url: 'https://idp.example/account' });
    expect(navigate).toHaveBeenCalledWith('https://idp.example/account');
    expect(alert()).toBeUndefined();
  });

  it('saysWhenItCouldNotBeOpened', () => {
    const { navigate, request, alert } = clickAccountSecurity();
    request.flush({}, { status: 502, statusText: 'Bad Gateway' });
    expect(navigate).not.toHaveBeenCalled();
    expect(alert()).toContain('Could not open');
  });

  it('startsTheLoginWithoutASession', () => {
    const { navigate, request, alert } = clickAccountSecurity();
    request.flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(navigate).toHaveBeenCalledExactlyOnceWith(LOGIN_URL);
    expect(alert()).toBeUndefined();
  });
});
