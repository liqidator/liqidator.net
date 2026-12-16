import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

// Hand-written against contracts/external/users-v1.yaml (TECHNOLOGY-017).
export interface CreateUserRequest {
  registrationId: string;
  email: string;
  firstName: string;
  lastName: string;
}
export interface CreateUserResponse {
  userId: string;
}
export interface User {
  userId: string;
  email: string;
  firstName?: string;
  lastName?: string;
}

@Injectable({ providedIn: 'root' })
export class UsersApi {
  private readonly http = inject(HttpClient);

  create(request: CreateUserRequest): Observable<CreateUserResponse> {
    return this.http.post<CreateUserResponse>('/api/v1/users', request);
  }

  list(): Observable<{ users: User[] }> {
    return this.http.get<{ users: User[] }>('/api/v1/users');
  }

  get(userId: string): Observable<User> {
    return this.http.get<User>(`/api/v1/users/${encodeURIComponent(userId)}`);
  }

  delete(userId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/users/${encodeURIComponent(userId)}`);
  }
}
