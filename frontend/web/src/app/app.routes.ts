import { Routes } from '@angular/router';
import { RegistrationComponent } from './registration/registration.component';
import { registrationGuard } from './registration/registration.guard';
import { UserCreateComponent } from './users/user-create.component';
import { UserDetailComponent } from './users/user-detail.component';

export const routes: Routes = [
  { path: 'registration', component: RegistrationComponent },
  { path: '', component: UserCreateComponent, canActivate: [registrationGuard] },
  { path: 'users/:id', component: UserDetailComponent, canActivate: [registrationGuard] },
];
