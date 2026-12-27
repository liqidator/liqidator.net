import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { Component, ElementRef, Injector, OnInit, afterNextRender, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { CODE_DIGITS, CODE_VALID_MINUTES, MAX_EMAIL_LENGTH } from '../limits';
import { ActionResponse, navigateTo } from '../page-navigation';
import { problemCode } from '../problem';
import { RegistrationApi, RegistrationState } from './registration.api';

const REFUSALS = new Map([
  ['codeWrong', 'That code is not right. Check the newest email and try again.'],
  ['codeExpired', 'That code has expired. Ask for a new one.'],
  ['tooManyAttempts', 'The code was wrong too often. Ask for a new one.'],
  ['resendTooSoon', 'We sent a code less than a minute ago. Wait a moment, then try again.'],
  ['tooManyCodes', 'We have sent too many codes today. Try again tomorrow.'],
  ['requestInProgress', 'Your registration is still being processed. Try again in a moment.'],
]);

/** Finishes the first login (BUSINESS/IDENTITY-005). */
@Component({
  selector: 'app-registration',
  template: `
    <h1>Welcome</h1>
    <!-- Always there, so that screen readers announce a new text. -->
    <p role="status">{{ view() === 'CODE_SENT' ? notice() : '' }}</p>
    @if (failed()) {
      <p role="alert" class="error">Could not finish your registration.</p>
      <button type="button" (click)="load()">Try again</button>
    } @else {
      @if (error()) {
        <p role="alert" class="error">{{ error() }}</p>
      }
      @switch (view()) {
        @case ('EMAIL_REQUIRED') {
          <p>To finish your registration we need an email address that belongs to you. We will send a code to it.</p>
          <form (submit)="$event.preventDefault(); submitEmail()">
            <label>
              Email
              <input name="email" type="email" autocomplete="email" required [attr.maxlength]="maxEmailLength" [value]="email()" (input)="email.set(value($event))" />
            </label>
            <button type="submit" [disabled]="busy()">Send code</button>
          </form>
          @if (state() === 'CODE_SENT') {
            <button type="button" [disabled]="busy()" (click)="keepEmail()">Back to the code</button>
          }
        }
        @case ('CODE_SENT') {
          <p>
            We sent a {{ codeDigits }}-digit code to <strong>{{ sentTo() }}</strong>. It is valid for {{ codeValidMinutes }} minutes. If it does not arrive, check
            the address and your spam folder.
          </p>
          <form (submit)="$event.preventDefault(); submitCode()">
            <label>
              Code
              <input name="code" inputmode="numeric" autocomplete="one-time-code" required [value]="code()" (input)="code.set(value($event))" />
            </label>
            <button type="submit" [disabled]="busy()">Finish registration</button>
          </form>
          <p>
            <button type="button" [disabled]="busy()" (click)="submitEmail()">Send a new code</button>
            <button type="button" [disabled]="busy()" (click)="changeEmail()">Use another address</button>
          </p>
        }
        @case ('USER_DELETED') {
          <p role="alert">Your user was deleted. You cannot sign up again with this account.</p>
        }
        @default {
          <p role="status">Finishing your registration…</p>
        }
      }
    }
  `,
  styles: `
    form { display: grid; gap: 0.75rem; }
    label { display: grid; gap: 0.25rem; }
  `,
})
export class RegistrationComponent implements OnInit {
  private readonly api = inject(RegistrationApi);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injector = inject(Injector);

  protected readonly maxEmailLength = MAX_EMAIL_LENGTH;
  protected readonly codeDigits = CODE_DIGITS;
  protected readonly codeValidMinutes = CODE_VALID_MINUTES;

  readonly state = signal<RegistrationState | null>(null);
  /** The page or the last step could not be loaded; there is nothing to correct in the form. */
  readonly failed = signal(false);
  readonly error = signal('');
  readonly notice = signal('');
  readonly busy = signal(false);
  readonly email = signal('');
  readonly sentTo = signal('');
  readonly code = signal('');
  private readonly changingEmail = signal(false);
  readonly view = computed(() => (this.state() === 'CODE_SENT' && this.changingEmail() ? 'EMAIL_REQUIRED' : this.state()));

  ngOnInit(): void {
    this.load();
  }

  load(nextStep = false): void {
    this.failed.set(false);
    this.api.registrationPage().subscribe({
      next: ({ state, email }) => {
        this.busy.set(false);
        this.changingEmail.set(false);
        this.state.set(state);
        this.email.set(email ?? '');
        this.sentTo.set(email ?? '');
        if (nextStep) this.focusField();
        if (state === 'REGISTERED') navigateTo(this.router, { page: 'user-management' }, { replaceUrl: true });
        else if (state === 'NOT_STARTED' || state === 'COMPLETING') this.complete();
      },
      error: (e: HttpErrorResponse) => this.fail(e),
    });
  }

  value(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }

  changeEmail(): void {
    this.clearMessages();
    this.changingEmail.set(true);
    this.focusField();
  }

  keepEmail(): void {
    this.clearMessages();
    this.email.set(this.sentTo());
    this.changingEmail.set(false);
    this.focusField();
  }

  submitEmail(): void {
    this.start();
    this.api.registrationEmailSubmitted({ email: this.email().trim() }).subscribe({
      next: () => {
        this.code.set('');
        // Within a minute the core sends no second code, and its answer does not tell.
        this.notice.set('Check your inbox and use the newest code. We send at most one code a minute.');
        this.load(true);
      },
      error: (e: HttpErrorResponse) => this.refuse(e, 'Enter a valid email address, such as name@example.com.'),
    });
  }

  submitCode(): void {
    this.start();
    this.api.registrationCodeSubmitted({ code: this.code().replace(/\s/g, '') }).subscribe({
      next: (response) => this.proceed(response),
      error: (e: HttpErrorResponse) => this.refuse(e, `The code has ${CODE_DIGITS} digits.`),
    });
  }

  private complete(): void {
    this.api.registrationLoginCompleted().subscribe({
      next: (response) => this.proceed(response),
      error: (e: HttpErrorResponse) => this.fail(e),
    });
  }

  private proceed(response: ActionResponse): void {
    if (response.refresh === 'PAGE') this.load();
    else if (!navigateTo(this.router, response.navigation, { replaceUrl: true })) this.failed.set(true);
  }

  /** The button that had the focus is gone with its step. */
  private focusField(): void {
    afterNextRender(() => this.host.nativeElement.querySelector('input')?.focus(), { injector: this.injector });
  }

  private start(): void {
    this.clearMessages();
    this.busy.set(true);
  }

  private clearMessages(): void {
    this.error.set('');
    this.notice.set('');
  }

  /** The person can correct the form or try again; what they typed stays. */
  private refuse(e: HttpErrorResponse, invalid: string): void {
    this.busy.set(false);
    if (e.status === HttpStatusCode.Unauthorized) return;
    this.error.set(e.status === HttpStatusCode.BadRequest ? invalid : (REFUSALS.get(problemCode(e) ?? '') ?? 'That did not work. Try again.'));
  }

  private fail(e: HttpErrorResponse): void {
    this.busy.set(false);
    if (e.status !== HttpStatusCode.Unauthorized) this.failed.set(true);
  }
}
