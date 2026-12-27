import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { RegistrationApi } from './registration.api';

/** Remembers, until the page is reloaded, that the registration is done. */
@Injectable({ providedIn: 'root' })
export class RegistrationMemory {
  registered = false;
}

/**
 * Leads a person whose registration is not finished to the registration page. It guides only: the core does not
 * refuse other calls (BUSINESS/IDENTITY-005), so an error here lets the page open and report its own problem.
 */
export const registrationGuard: CanActivateFn = () => {
  const memory = inject(RegistrationMemory);
  const router = inject(Router);
  if (memory.registered) return true;
  return inject(RegistrationApi)
    .registrationPage()
    .pipe(
      map(({ state }) => {
        memory.registered = state === 'REGISTERED';
        return memory.registered || router.createUrlTree(['/registration']);
      }),
      // After a 401 the interceptor has already started the login.
      catchError((e: HttpErrorResponse) => of(e.status !== HttpStatusCode.Unauthorized)),
    );
};
