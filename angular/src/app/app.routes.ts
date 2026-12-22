import { Routes } from '@angular/router';
import { Login } from './pages/login/login';
import { Shell } from './pages/shell/shell';
import { Dashboard } from './pages/dashboard/dashboard';
import { FormPage } from './pages/form/form';
import { History } from './pages/history/history';
import { CustomerPage } from './pages/customer/customer';
import { OrderEditPage } from './pages/order-edit/order-edit-page';
import { authGuard, loginPageGuard } from './guards/auth.guard';
import { roleGuard } from './guards/role.guard';
import { StaffListPage } from './pages/admin/staff/staff-list/staff-list';
import { StaffCreatePage } from './pages/admin/staff/staff-create/staff-create';
import { StaffEditPage } from './pages/admin/staff/staff-edit/staff-edit';
import { adminGuard } from './guards/admin.guard';

export const routes: Routes = [
  { path: 'login', component: Login, canActivate: [loginPageGuard] },
  {
    path: '',
    component: Shell,
    canActivate: [authGuard],
    children: [
      { path: 'dashboard', component: Dashboard, canActivate: [roleGuard], data: { page: 'dashboard' } },
      { path: 'form', component: FormPage, canActivate: [roleGuard], data: { page: 'form' } },
      { path: 'history', component: History, canActivate: [roleGuard], data: { page: 'history' } },
      { path: 'customers', component: CustomerPage, canActivate: [roleGuard], data: { page: 'customer' } },
      { path: 'admin/staff', component: StaffListPage, canActivate: [adminGuard] },
      { path: 'admin/staff/new', component: StaffCreatePage, canActivate: [adminGuard] },
      { path: 'admin/staff/:id/edit', component: StaffEditPage, canActivate: [adminGuard] },
      { path: 'orders/:id/edit', component: OrderEditPage, canActivate: [roleGuard], data: { page: 'form' } },
      { path: '', redirectTo: 'login', pathMatch: 'full' }
    ]
  },
  { path: '**', redirectTo: 'login' }
];
