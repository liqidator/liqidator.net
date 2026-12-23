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

const LIST = '/api/users/v1/pages/user-management';
const SUBMITTED = `${LIST}/actions/userSubmitted`;
const LIST_DELETE = `${LIST}/actions/deleteRequested`;
const DETAIL = '/api/users/v1/pages/user-detail';

function detailUrl(id: string) {
  return `${DETAIL}?userId=${id}`;
}

function done(refresh: string, navigation?: object) {
  return { status: 'COMPLETED', refresh, navigation };
}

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
  it('theKeyStaysTheSameOnResubmitOfUnchangedForm', () => {
    const { http } = setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);

    c.submit();
    const first = http.expectOne(SUBMITTED);
    first.flush({}, { status: 502, statusText: 'Bad Gateway' });
    c.submit();
    const second = http.expectOne(SUBMITTED);

    const key = first.request.headers.get('Idempotency-Key');
    expect(key).toBeTruthy();
    expect(second.request.headers.get('Idempotency-Key')).toBe(key);
    expect(second.request.body.registrationId).toBeUndefined();
    expect(second.request.body.email).toBe('ada@example.com');
  });

  it('theKeyChangesWhenAFieldChanges', () => {
    setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);
    const before = c.idempotencyKey;
    c.edit('lastName', input('Byron'));
    expect(c.idempotencyKey).not.toBe(before);
  });

  it('aDeletedUserStartsAFreshForm', () => {
    const { http } = setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);
    const before = c.idempotencyKey;

    c.submit();
    http.expectOne(SUBMITTED).flush({ code: 'userDeleted' }, { status: 409, statusText: 'Conflict' });

    expect(c.idempotencyKey).not.toBe(before);
    expect(c.notice()).toContain('deleted');
    expect(c.email()).toBe('ada@example.com');
  });

  it('aRequestInProgressKeepsTheKey', () => {
    const { http } = setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);
    const before = c.idempotencyKey;

    c.submit();
    http.expectOne(SUBMITTED).flush({ code: 'requestInProgress' }, { status: 409, statusText: 'Conflict' });

    expect(c.idempotencyKey).toBe(before);
    expect(c.error()).toContain('Try again');
  });

  it('submittingFollowsTheNavigationOfTheResponse', () => {
    const { http, routerNavigate } = setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);
    c.submit();
    http.expectOne(SUBMITTED).flush(done('NONE', { page: 'user-detail', params: { userId: 'u-1' } }));
    expect(routerNavigate).toHaveBeenCalledWith(['/users', 'u-1']);
  });

  it('anUnknownPageKeepsTheFormUsable', () => {
    const { http, routerNavigate } = setup();
    const c = TestBed.createComponent(UserCreateComponent).componentInstance;
    fill(c);
    for (const page of ['somewhere-else', 'toString']) {
      c.submit();
      http.expectOne(SUBMITTED).flush(done('NONE', { page }));
      expect(c.busy()).toBe(false);
    }
    expect(routerNavigate).not.toHaveBeenCalled();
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
    http.expectOne({ method: 'GET', url: LIST }).flush({
      users: [{ userId: 'u-1', email: 'ada@example.com', firstName: 'Ada' }],
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('tbody').textContent).toContain('ada@example.com');
  });

  it('deleteReloadsThePageOnlyWhenTheServerAgrees', () => {
    const { http } = setup();
    const fixture = form();
    http.expectOne(LIST).flush({ users: [{ userId: 'u-1', email: 'ada@example.com' }] });
    fixture.detectChanges();
    const click = () => {
      fixture.nativeElement.querySelector('tbody button').click();
      const request = http.expectOne({ method: 'POST', url: LIST_DELETE });
      expect(request.request.body).toEqual({ userId: 'u-1' });
      return request;
    };

    click().flush({}, { status: 502, statusText: 'Bad Gateway' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not delete the user');
    expect(fixture.nativeElement.textContent).toContain('ada@example.com');

    click().flush(done('PAGE'));
    http.expectOne(LIST).flush({ users: [] });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No users yet');
    expect(fixture.nativeElement.textContent).not.toContain('Could not delete');
  });

  it('aUserDeletedElsewhereDisappearsOnReload', () => {
    const { http } = setup();
    const fixture = form();
    http.expectOne(LIST).flush({ users: [{ userId: 'u-1', email: 'ada@example.com' }] });
    fixture.detectChanges();

    fixture.nativeElement.querySelector('tbody button').click();
    http.expectOne(LIST_DELETE).flush({}, { status: 404, statusText: 'Not Found' });
    http.expectOne(LIST).flush({ users: [] });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No users yet');
    expect(fixture.nativeElement.textContent).not.toContain('Could not delete');
  });

  it('saysWhenThereAreNoUsersOrTheyCannotBeLoaded', () => {
    const { http } = setup();
    const empty = form();
    http.expectOne(LIST).flush({ users: [] });
    empty.detectChanges();
    expect(empty.nativeElement.textContent).toContain('No users yet');

    const failed = form();
    http.expectOne(LIST).flush({}, { status: 502, statusText: 'Bad Gateway' });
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
      http.expectOne(detailUrl('nope')).flush({}, { status, statusText: 'x' });
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('User not found');
    }
  });

  it('deleteReturnsToCreateWithValuesPrefilledAndNotice', () => {
    const { http, routerNavigate } = setup();
    const fixture = detail('u-1');
    http.expectOne(detailUrl('u-1')).flush({
      userId: 'u-1', email: 'ada@example.com', firstName: 'Ada', lastName: 'Lovelace',
    });
    fixture.detectChanges();

    fixture.componentInstance.remove(fixture.componentInstance.user()!);
    const request = http.expectOne({ method: 'POST', url: `${DETAIL}/actions/deleteRequested` });
    expect(request.request.body).toEqual({ userId: 'u-1' });
    request.flush(done('NONE', { page: 'user-management' }));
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
    TestBed.inject(UsersApi).userDetailPage('u-1').subscribe({ error: () => undefined });
    http.expectOne(detailUrl('u-1')).flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(navigate).toHaveBeenCalledWith(LOGIN_URL);
  });
});
