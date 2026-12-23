import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { navigateTo } from '../page-navigation';
import { RegistrationApi, RegistrationState } from './registration.api';

/** Finishes the first login (BUSINESS/IDENTITY-005). */
@Component({
  selector: 'app-registration',
  template: `
    <h1>Welcome</h1>
    @if (error()) {
      <p role="alert">Could not finish your registration.</p>
      <button type="button" (click)="load()">Try again</button>
    } @else {
      @switch (state()) {
        @case ('EMAIL_REQUIRED') {
          <p role="alert">Your account has no verified email address. Signing up without one is not supported yet.</p>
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
})
export class RegistrationComponent implements OnInit {
  private readonly api = inject(RegistrationApi);
  private readonly router = inject(Router);

  readonly state = signal<RegistrationState | null>(null);
  readonly error = signal(false);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.error.set(false);
    this.api.registrationPage().subscribe({
      next: ({ state }) => {
        this.state.set(state);
        if (state === 'REGISTERED') navigateTo(this.router, { page: 'user-management' });
        else if (state === 'NOT_STARTED' || state === 'COMPLETING') this.complete();
      },
      error: (e: HttpErrorResponse) => this.fail(e),
    });
  }

  private complete(): void {
    this.api.registrationLoginCompleted().subscribe({
      next: (response) => {
        if (response.refresh === 'PAGE') this.load();
        else if (!navigateTo(this.router, response.navigation)) this.error.set(true);
      },
      error: (e: HttpErrorResponse) => this.fail(e),
    });
  }

  private fail(e: HttpErrorResponse): void {
    if (e.status !== 401) this.error.set(true);
  }
}
