import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { vi } from 'vitest';
import { LOGIN_URL, NAVIGATE, authInterceptor } from '../auth.interceptor';
import { FormMemory } from './form-memory';
import { UserCreateComponent } from './user-create.component';
import { UserDetailComponent } from './user-detail.component';
import { UsersApi } from './users.api';

function setup() {
  const navigate = vi.fn();
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      provideHttpClient(withInterceptors([authInterceptor])),
      provideHttpClientTesting(),
      { provide: NAVIGATE, useValue: navigate },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const router = TestBed.inject(Router);
  const routerNavigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
  return { http, navigate, routerNavigate };
}

function input(value: string): Event {
  return { target: { value } } as unknown as Event;
}

function fill(c: UserCreateComponent) {
  c.edit('email', input('ada@example.com'));
  c.edit('firstName', input('Ada'));
  c.edit('lastName', input('Lovelace'));
}

describe('create form', () => {
  it('registrationIdStaysTheSameOnResubmitOfUnchangedForm', () => {
    const { http } = setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);

    c.submit();
    const first = http.expectOne('/api/v1/users');
    first.flush({}, { status: 502, statusText: 'Bad Gateway' });
    c.submit();
    const second = http.expectOne('/api/v1/users');

    expect(second.request.body.registrationId).toBe(first.request.body.registrationId);
    expect(second.request.body.email).toBe('ada@example.com');
  });

  it('registrationIdChangesWhenAFieldChanges', () => {
    setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);
    const before = c.registrationId;
    c.edit('lastName', input('Byron'));
    expect(c.registrationId).not.toBe(before);
  });

  it('conflictStartsAFreshForm', () => {
    const { http } = setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);
    const before = c.registrationId;

    c.submit();
    http.expectOne('/api/v1/users').flush({}, { status: 409, statusText: 'Conflict' });

    expect(c.registrationId).not.toBe(before);
    expect(c.notice()).toContain('deleted');
    expect(c.email()).toBe('ada@example.com');
  });

  it('createdUserOpensItsDetail', () => {
    const { http, routerNavigate } = setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);
    c.submit();
    http.expectOne('/api/v1/users').flush({ userId: 'u-1' }, { status: 201, statusText: 'Created' });
    expect(routerNavigate).toHaveBeenCalledWith(['/users', 'u-1']);
  });
});

describe('user list', () => {
  function form() {
    const fixture = TestBed.createComponent(UserCreateComponent);
    fixture.detectChanges();
    return fixture;
  }

  it('showsTheUsersBelowTheForm', () => {
    const { http } = setup();
    const fixture = form();
    http.expectOne({ method: 'GET', url: '/api/v1/users' }).flush({
      users: [{ userId: 'u-1', email: 'ada@example.com', firstName: 'Ada' }],
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('tbody').textContent).toContain('ada@example.com');
  });

  it('deleteButtonRemovesTheRowOnlyWhenTheServerAgrees', () => {
    const { http } = setup();
    const fixture = form();
    http.expectOne('/api/v1/users').flush({ users: [{ userId: 'u-1', email: 'ada@example.com' }] });
    fixture.detectChanges();
    const click = () => {
      fixture.nativeElement.querySelector('tbody button').click();
      return http.expectOne({ method: 'DELETE', url: '/api/v1/users/u-1' });
    };

    click().flush({}, { status: 502, statusText: 'Bad Gateway' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not delete the user');
    expect(fixture.nativeElement.textContent).toContain('ada@example.com');

    click().flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No users yet');
    expect(fixture.nativeElement.textContent).not.toContain('Could not delete');
  });

  it('saysWhenThereAreNoUsersOrTheyCannotBeLoaded', () => {
    const { http } = setup();
    const empty = form();
    http.expectOne('/api/v1/users').flush({ users: [] });
    empty.detectChanges();
    expect(empty.nativeElement.textContent).toContain('No users yet');

    const failed = form();
    http.expectOne('/api/v1/users').flush({}, { status: 502, statusText: 'Bad Gateway' });
    failed.detectChanges();
    expect(failed.nativeElement.textContent).toContain('Could not load the users');
  });
});

describe('detail', () => {
  function detail(id: string) {
    const fixture = TestBed.createComponent(UserDetailComponent);
    fixture.componentRef.setInput('id', id);
    fixture.detectChanges();
    return fixture;
  }

  it('detailOfMissingOrMalformedIdShowsNotFound', async () => {
    const { http } = setup();
    for (const status of [404, 400]) {
      const fixture = detail('nope');
      http.expectOne('/api/v1/users/nope').flush({}, { status, statusText: 'x' });
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('User not found');
    }
  });

  it('deleteReturnsToCreateWithValuesPrefilledAndNotice', () => {
    const { http, routerNavigate } = setup();
    const fixture = detail('u-1');
    http.expectOne('/api/v1/users/u-1').flush({
      userId: 'u-1', email: 'ada@example.com', firstName: 'Ada', lastName: 'Lovelace',
    });
    fixture.detectChanges();

    fixture.componentInstance.remove(fixture.componentInstance.user()!);
    http.expectOne({ method: 'DELETE', url: '/api/v1/users/u-1' }).flush(null, { status: 204, statusText: 'No Content' });
    expect(routerNavigate).toHaveBeenCalledWith(['/']);

    const form = TestBed.createComponent(UserCreateComponent).componentInstance;
    expect(form.email()).toBe('ada@example.com');
    expect(form.firstName()).toBe('Ada');
    expect(form.lastName()).toBe('Lovelace');
    expect(form.notice()).toContain('User deleted');
    expect(TestBed.inject(FormMemory).take().prefill).toBeNull();
  });
});

describe('auth', () => {
  it('unauthorizedRedirectsToLogin', () => {
    const { http, navigate } = setup();
    TestBed.inject(UsersApi).get('u-1').subscribe({ error: () => undefined });
    http.expectOne('/api/v1/users/u-1').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(navigate).toHaveBeenCalledWith(LOGIN_URL);
  });
});
