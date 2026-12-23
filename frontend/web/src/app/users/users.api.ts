import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ActionResponse } from '../page-navigation';

// Hand-written against contracts/external/users-v1.yaml (TECHNOLOGY-017, ARCHITECTURE-014).
export type ImmutableIdentifier = string;

export interface UserSummary {
  readonly userId: ImmutableIdentifier;
  email: string;
  firstName?: string;
  lastName?: string;
}
export type UserDetailPageResponse = UserSummary;
export interface UserManagementPageResponse {
  users: UserSummary[];
}
export interface UserManagementUserSubmittedRequest {
  email: string;
  firstName: string;
  lastName: string;
}
export type UserManagementUserSubmittedResponse = ActionResponse;
export interface UserManagementDeleteRequestedRequest {
  readonly userId: ImmutableIdentifier;
}
export type UserManagementDeleteRequestedResponse = ActionResponse;
export type UserDetailDeleteRequestedRequest = UserManagementDeleteRequestedRequest;
export type UserDetailDeleteRequestedResponse = ActionResponse;

const MANAGEMENT = '/api/users/v1/pages/user-management';
const DETAIL = '/api/users/v1/pages/user-detail';

/** One method per page and action of the BFF. */
@Injectable({ providedIn: 'root' })
export class UsersApi {
  private readonly http = inject(HttpClient);

  userManagementPage(): Observable<UserManagementPageResponse> {
    return this.http.get<UserManagementPageResponse>(MANAGEMENT);
  }

  userManagementUserSubmitted(
    request: UserManagementUserSubmittedRequest,
    idempotencyKey: string,
  ): Observable<UserManagementUserSubmittedResponse> {
    return this.http.post<UserManagementUserSubmittedResponse>(`${MANAGEMENT}/actions/userSubmitted`, request, {
      headers: { 'Idempotency-Key': idempotencyKey },
    });
  }

  userManagementDeleteRequested(
    request: UserManagementDeleteRequestedRequest,
  ): Observable<UserManagementDeleteRequestedResponse> {
    return this.http.post<UserManagementDeleteRequestedResponse>(`${MANAGEMENT}/actions/deleteRequested`, request);
  }

  userDetailPage(userId: ImmutableIdentifier): Observable<UserDetailPageResponse> {
    return this.http.get<UserDetailPageResponse>(DETAIL, { params: new HttpParams().set('userId', userId) });
  }

  userDetailDeleteRequested(
    request: UserDetailDeleteRequestedRequest,
  ): Observable<UserDetailDeleteRequestedResponse> {
    return this.http.post<UserDetailDeleteRequestedResponse>(`${DETAIL}/actions/deleteRequested`, request);
  }
}
