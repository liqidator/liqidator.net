import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { FormMemory } from './form-memory';
import { UsersApi } from './users.api';

type Field = 'email' | 'firstName' | 'lastName';

@Component({
  selector: 'app-user-create',
  template: `
    <h1>Create a user</h1>
    @if (notice()) {
      <p role="status" class="notice">{{ notice() }}</p>
    }
    @if (error()) {
      <p role="alert" class="error">{{ error() }}</p>
    }
    <form (submit)="$event.preventDefault(); submit()">
      <label>Email <input name="email" type="email" required [value]="email()" (input)="edit('email', $event)" /></label>
      <label>First name <input name="firstName" [value]="firstName()" (input)="edit('firstName', $event)" /></label>
      <label>Last name <input name="lastName" [value]="lastName()" (input)="edit('lastName', $event)" /></label>
      <button type="submit" [disabled]="busy()">Create</button>
    </form>
  `,
})
export class UserCreateComponent {
  private readonly api = inject(UsersApi);
  private readonly router = inject(Router);

  readonly email = signal('');
  readonly firstName = signal('');
  readonly lastName = signal('');
  readonly notice = signal('');
  readonly error = signal('');
  readonly busy = signal(false);

  /** One id per form: a retry of the same form is safe, an edited form is a new registration. */
  registrationId = crypto.randomUUID();

  constructor() {
    const { prefill, notice } = inject(FormMemory).take();
    if (prefill) {
      this.email.set(prefill.email);
      this.firstName.set(prefill.firstName);
      this.lastName.set(prefill.lastName);
    }
    this.notice.set(notice);
  }

  edit(field: Field, event: Event): void {
    this[field].set((event.target as HTMLInputElement).value);
    this.registrationId = crypto.randomUUID();
  }

  submit(): void {
    this.error.set('');
    this.busy.set(true);
    this.api
      .create({
        registrationId: this.registrationId,
        email: this.email(),
        firstName: this.firstName(),
        lastName: this.lastName(),
      })
      .subscribe({
        next: (created) => this.router.navigate(['/users', created.userId]),
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          if (e.status === 409) {
            this.registrationId = crypto.randomUUID();
            this.notice.set('That user was deleted. The form is ready to create it again.');
          } else if (e.status === 400) {
            this.error.set('The email must be an address, and the names at most 100 characters.');
          } else if (e.status !== 401) {
            this.error.set('Could not create the user. Try again.');
          }
        },
      });
  }
}
