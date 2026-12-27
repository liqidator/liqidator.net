import { HttpErrorResponse, HttpInterceptorFn, HttpStatusCode } from '@angular/common/http';
import { InjectionToken, inject } from '@angular/core';
import { tap } from 'rxjs';

export const LOGIN_URL = '/oauth2/authorization/oidc';

/** Navigates the browser; replaced in tests. */
export const NAVIGATE = new InjectionToken<(url: string) => void>('NAVIGATE', {
  factory: () => (url) => window.location.assign(url),
});

/** A 401 from the BFF means no session: start the login. The tokens stay in the BFF (ARCHITECTURE-012). */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const navigate = inject(NAVIGATE);
  return next(req).pipe(
    tap({
      error: (e) => {
        if (e instanceof HttpErrorResponse && e.status === HttpStatusCode.Unauthorized) navigate(LOGIN_URL);
      },
    }),
  );
};
