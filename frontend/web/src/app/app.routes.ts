import { Routes } from '@angular/router';
import { UserCreateComponent } from './users/user-create.component';
import { UserDetailComponent } from './users/user-detail.component';

export const routes: Routes = [
  { path: '', component: UserCreateComponent },
  { path: 'users/:id', component: UserDetailComponent },
];
