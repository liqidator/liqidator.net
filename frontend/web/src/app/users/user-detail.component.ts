import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { Component, OnInit, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { navigateTo } from '../page-navigation';
import { FormMemory } from './form-memory';
import { UserDetailPageResponse, UsersApi } from './users.api';

@Component({
  imports: [RouterLink],
  selector: 'app-user-detail',
  template: `
    <p><a routerLink="/">All users</a></p>
    @if (user(); as u) {
      <h1>User</h1>
      <dl>
        <dt>Id</dt><dd data-testid="id">{{ u.userId }}</dd>
        <dt>Email</dt><dd data-testid="email">{{ u.email }}</dd>
        <dt>First name</dt><dd data-testid="firstName">{{ u.firstName }}</dd>
        <dt>Last name</dt><dd data-testid="lastName">{{ u.lastName }}</dd>
      </dl>
      <button type="button" (click)="remove(u)" [disabled]="busy()">Delete</button>
    } @else if (notFound()) {
      <p role="alert">User not found.</p>
    } @else if (error()) {
      <p role="alert">Could not load the user. Try again.</p>
    }
  `,
})
export class UserDetailComponent implements OnInit {
  private readonly api = inject(UsersApi);
  private readonly router = inject(Router);
  private readonly memory = inject(FormMemory);

  /** The route's `:id`, bound by withComponentInputBinding. */
  readonly id = input.required<string>();

  readonly user = signal<UserDetailPageResponse | null>(null);
  readonly notFound = signal(false);
  readonly error = signal(false);
  readonly busy = signal(false);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.userDetailPage(this.id()).subscribe({
      next: (u) => this.user.set(u),
      error: (e: HttpErrorResponse) => {
        if (e.status === HttpStatusCode.NotFound || e.status === HttpStatusCode.BadRequest) this.notFound.set(true);
        else if (e.status !== HttpStatusCode.Unauthorized) this.error.set(true);
      },
    });
  }

  remove(u: UserDetailPageResponse): void {
    this.busy.set(true);
    this.api.userDetailDeleteRequested({ userId: u.userId }).subscribe({
      next: (response) => {
        this.memory.remember(
          { email: u.email, firstName: u.firstName ?? '', lastName: u.lastName ?? '' },
          'User deleted. The form holds the same values, so you can create it again.',
        );
        navigateTo(this.router, response.navigation);
      },
      error: (e: HttpErrorResponse) => {
        this.busy.set(false);
        if (e.status === HttpStatusCode.NotFound) this.notFound.set(true);
        else if (e.status !== HttpStatusCode.Unauthorized) this.error.set(true);
      },
    });
  }
}
