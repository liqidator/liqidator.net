import { HttpClient, HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { NAVIGATE } from './auth.interceptor';

const ACCOUNT_SECURITY = '/api/identity/v1/pages/account-security';

/** contracts/external/identity-v1.yaml */
interface AccountSecurityPageResponse {
  url: string;
}

@Component({
  imports: [RouterOutlet],
  selector: 'app-root',
  template: `
    <header>
      <button type="button" (click)="openAccountSecurity()">Account security</button>
      <!-- A plain form POST: the browser follows the redirect to the identity provider's end-session page. -->
      <form method="post" action="/logout">
        <input type="hidden" name="_csrf" [value]="csrf()" />
        <button type="submit">Log out</button>
      </form>
    </header>
    @if (failed()) {
      <p role="alert" class="error">Could not open your account security. Try again.</p>
    }
    <main><router-outlet /></main>
  `,
  styles: `
    :host { display: block; font-family: system-ui, sans-serif; max-width: 32rem; margin: 2rem auto; }
    header { display: flex; justify-content: flex-end; gap: 0.75rem; }
    form { display: grid; gap: 0.75rem; }
    label { display: grid; gap: 0.25rem; }
    .notice { background: #eef6ff; padding: 0.5rem; }
    .error { background: #fdecea; padding: 0.5rem; }
  `,
})
export class App {
  private readonly http = inject(HttpClient);
  private readonly navigate = inject(NAVIGATE);
  readonly failed = signal(false);

  /** Passkeys and the password are managed at the identity provider; only the BFF knows where that is. */
  openAccountSecurity(): void {
    this.failed.set(false);
    this.http.get<AccountSecurityPageResponse>(ACCOUNT_SECURITY).subscribe({
      next: ({ url }) => this.navigate(url),
      // After a 401 the interceptor has already started the login.
      error: (e: HttpErrorResponse) => this.failed.set(e.status !== HttpStatusCode.Unauthorized),
    });
  }

  csrf(): string {
    return document.cookie.split('; ').find((c) => c.startsWith('XSRF-TOKEN='))?.split('=')[1] ?? '';
  }
}
