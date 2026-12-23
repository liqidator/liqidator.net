import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ActionResponse } from '../page-navigation';

// Hand-written against contracts/external/identity-v1.yaml (TECHNOLOGY-017, ARCHITECTURE-014).
export type RegistrationState = 
  | 'NOT_STARTED'
  | 'EMAIL_REQUIRED'
  | 'CODE_SENT'
  | 'COMPLETING'
  | 'REGISTERED'
  | 'USER_DELETED';

export interface RegistrationPageResponse {
  state: RegistrationState;
  email?: string;
}
export type RegistrationLoginCompletedResponse = ActionResponse;
export interface RegistrationEmailSubmittedRequest {
  email: string;
}
export type RegistrationEmailSubmittedResponse = ActionResponse;
export interface RegistrationCodeSubmittedRequest {
  code: string;
}
export type RegistrationCodeSubmittedResponse = ActionResponse;

const REGISTRATION = '/api/identity/v1/pages/registration';

/** One method per page and action of the BFF. */
@Injectable({ providedIn: 'root' })
export class RegistrationApi {
  private readonly http = inject(HttpClient);

  registrationPage(): Observable<RegistrationPageResponse> {
    return this.http.get<RegistrationPageResponse>(REGISTRATION);
  }

  registrationLoginCompleted(): Observable<RegistrationLoginCompletedResponse> {
    return this.http.post<RegistrationLoginCompletedResponse>(`${REGISTRATION}/actions/loginCompleted`, null);
  }

  registrationEmailSubmitted(request: RegistrationEmailSubmittedRequest): Observable<RegistrationEmailSubmittedResponse> {
    return this.http.post<RegistrationEmailSubmittedResponse>(`${REGISTRATION}/actions/emailSubmitted`, request);
  }

  registrationCodeSubmitted(request: RegistrationCodeSubmittedRequest): Observable<RegistrationCodeSubmittedResponse> {
    return this.http.post<RegistrationCodeSubmittedResponse>(`${REGISTRATION}/actions/codeSubmitted`, request);
  }
}
