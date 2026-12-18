import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { AuthService } from '../../../services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './login.html',
  styleUrl: './login.css',
})
export class Login implements OnInit {
  readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly adminLoginRequested = signal(false);
  readonly registrationComplete = signal(false);

  ngOnInit(): void {
    const redirect = this.route.snapshot.queryParamMap.get('redirect');
    this.adminLoginRequested.set(redirect === '/admin/users');
    this.registrationComplete.set(this.route.snapshot.queryParamMap.get('registered') === '1');

    if (this.authService.isAuthenticated()) {
      this.navigateAfterLogin(redirect);
    }
  }

  onSubmit(): void {
    this.authService.login(this.route.snapshot.queryParamMap.get('redirect') ?? '/');
  }

  private navigateAfterLogin(redirect: string | null): void {
    const role = this.authService.currentRole();
    if (redirect === '/admin/users' && role !== 'ADMIN') {
      void this.router.navigate([this.authService.getDefaultRouteForRole(role)]);
      return;
    }
    if (redirect?.startsWith('/') && redirect !== '/login') {
      void this.router.navigateByUrl(redirect);
      return;
    }
    void this.router.navigate([this.authService.getDefaultRouteForRole(role)]);
  }
}
