import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { MAX_NAME_LENGTH } from '../limits';
import { navigateTo } from '../page-navigation';
import { problemCode } from '../problem';
import { FormMemory } from './form-memory';
import { UserSummary, UsersApi } from './users.api';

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

    <h2>All users</h2>
    @if (deleteFailed()) {
      <p role="alert" class="error">Could not delete the user. Try again.</p>
    }
    @if (listFailed()) {
      <p role="alert" class="error">Could not load the users. Reload the page to try again.</p>
    } @else if (users(); as list) {
      @if (list.length) {
        <table>
          <thead>
            <tr><th>Email</th><th>First name</th><th>Last name</th><th>Id</th><th>Delete</th></tr>
          </thead>
          <tbody>
            @for (u of list; track u.userId) {
              <tr>
                <td>{{ u.email }}</td>
                <td>{{ u.firstName }}</td>
                <td>{{ u.lastName }}</td>
                <td>{{ u.userId }}</td>
                <td>
                  <button type="button" [attr.aria-label]="'Delete ' + u.email" [disabled]="deleting()" (click)="remove(u)">
                    Delete
                  </button>
                </td>
              </tr>
            }
          </tbody>
        </table>
      } @else {
        <p>No users yet.</p>
      }
    }
  `,
  styles: `
    table { width: 100%; border-collapse: collapse; font-size: 0.85rem; }
    th, td { text-align: left; padding: 0.25rem; border-bottom: 1px solid #ddd; overflow-wrap: anywhere; }
  `,
})
export class UserCreateComponent implements OnInit {
  private readonly api = inject(UsersApi);
  private readonly router = inject(Router);

  readonly email = signal('');
  readonly firstName = signal('');
  readonly lastName = signal('');
  readonly notice = signal('');
  readonly error = signal('');
  readonly busy = signal(false);
  readonly users = signal<UserSummary[] | null>(null);
  readonly listFailed = signal(false);
  readonly deleting = signal(false);
  readonly deleteFailed = signal(false);

  /** One key per form: sending the same form again is safe, an edited form is a new request. */
  idempotencyKey = crypto.randomUUID();

  constructor() {
    const { prefill, notice } = inject(FormMemory).take();
    if (prefill) {
      this.email.set(prefill.email);
      this.firstName.set(prefill.firstName);
      this.lastName.set(prefill.lastName);
    }
    this.notice.set(notice);
  }

  ngOnInit(): void {
    this.load();
  }

  private load(): void {
    this.api.userManagementPage().subscribe({
      next: (response) => this.users.set(response.users),
      error: (e: HttpErrorResponse) => {
        if (e.status !== HttpStatusCode.Unauthorized) this.listFailed.set(true);
      },
    });
  }

  remove(user: UserSummary): void {
    this.deleting.set(true);
    this.deleteFailed.set(false);
    const reload = () => {
      this.deleting.set(false);
      this.load();
    };
    this.api.userManagementDeleteRequested({ userId: user.userId }).subscribe({
      next: (response) => (response.refresh === 'PAGE' ? reload() : this.deleting.set(false)),
      error: (e: HttpErrorResponse) => {
        if (e.status === HttpStatusCode.NotFound) return reload(); // already gone
        this.deleting.set(false);
        if (e.status !== HttpStatusCode.Unauthorized) this.deleteFailed.set(true);
      },
    });
  }

  edit(field: Field, event: Event): void {
    this[field].set((event.target as HTMLInputElement).value);
    this.idempotencyKey = crypto.randomUUID();
  }

  submit(): void {
    this.error.set('');
    this.busy.set(true);
    this.api
      .userManagementUserSubmitted(
        { email: this.email(), firstName: this.firstName(), lastName: this.lastName() },
        this.idempotencyKey,
      )
      .subscribe({
        next: (response) => {
          if (!navigateTo(this.router, response.navigation)) this.busy.set(false);
        },
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          if (problemCode(e) === 'userDeleted') {
            this.idempotencyKey = crypto.randomUUID();
            this.notice.set('That user was deleted. The form is ready to create it again.');
          } else if (e.status === HttpStatusCode.BadRequest) {
            this.error.set(`The email must be an address, and the names at most ${MAX_NAME_LENGTH} characters.`);
          } else if (e.status !== HttpStatusCode.Unauthorized) {
            this.error.set('Could not create the user. Try again.');
          }
        },
      });
  }
}
