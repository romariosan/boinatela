import { CommonModule } from '@angular/common';
import { NgModule } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular/lazy';
import { adminGuard } from '../guards/admin.guard';
import { AdminDashboardPage } from './admin-dashboard.page';
import { AdminLoginPage } from './admin-login.page';

@NgModule({
  imports: [
    CommonModule,
    FormsModule,
    IonicModule,
    RouterModule.forChild([
      {
        path: '',
        pathMatch: 'full',
        component: AdminLoginPage,
      },
      {
        path: 'painel',
        component: AdminDashboardPage,
        canActivate: [adminGuard],
      },
    ]),
  ],
  declarations: [AdminLoginPage, AdminDashboardPage],
})
export class AdminDashboardPageModule {}
