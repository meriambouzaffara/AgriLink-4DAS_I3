import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthSession } from '../../../models/user.model';
import { AuthService } from '../../../services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterModule],
  templateUrl: './login.html',
  styleUrl: './login.css',
})
export class Login implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly loading = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly showPassword = signal(false);
  readonly adminLoginRequested = signal(false);
  readonly registrationComplete = signal(false);

  readonly form = this.fb.nonNullable.group({
    username: ['', [Validators.required, Validators.minLength(2)]],
    password: ['', [Validators.required, Validators.minLength(4)]],
  });

  ngOnInit(): void {
    const redirect = this.route.snapshot.queryParamMap.get('redirect');
    this.adminLoginRequested.set(redirect === '/admin/users');
    this.registrationComplete.set(this.route.snapshot.queryParamMap.get('registered') === '1');

    const session = this.authService.session();
    if (this.authService.isAuthenticated() && session) {
      this.navigateAfterLogin(session, redirect);
    }
  }

  togglePassword(): void {
    this.showPassword.update((v) => !v);
  }

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const { username, password } = this.form.getRawValue();
    const redirect = this.route.snapshot.queryParamMap.get('redirect');

    this.authService.login(username, password).subscribe({
      next: (session) => {
        this.loading.set(false);
        this.navigateAfterLogin(session, redirect);
      },
      error: (err: unknown) => {
        this.loading.set(false);
        this.errorMessage.set(this.mapLoginError(err));
      },
    });
  }

  private navigateAfterLogin(session: AuthSession, redirect: string | null): void {
    if (redirect === '/admin/users' && !session.roles.includes('ADMIN')) {
      this.errorMessage.set(
        'Ce compte ne possède pas le rôle ADMIN. Connectez-vous avec un compte administrateur.'
      );
      return;
    }

    if (redirect?.startsWith('/') && !redirect.startsWith('//') && redirect !== '/login') {
      void this.router.navigateByUrl(redirect);
      return;
    }

    void this.router.navigate([this.authService.getDefaultRouteForRole(session.primaryRole)]);
  }

  private mapLoginError(err: unknown): string {
    if (err instanceof HttpErrorResponse) {
      if (err.status === 0) {
        return "Impossible de joindre le serveur d'authentification (http://localhost:8081). Vérifiez qu'il est démarré.";
      }
      if (err.status === 401 || err.status === 400) {
        const desc = err.error?.error_description || '';
        if (String(desc).toLowerCase().includes('disabled')) {
          return 'Votre compte est désactivé. Contactez un administrateur AgriLink.';
        }
        return 'Nom d’utilisateur ou mot de passe incorrect.';
      }
      if (err.status === 403) {
        return 'Accès refusé par le serveur d’authentification.';
      }
    }
    return 'Échec de la connexion. Veuillez réessayer.';
  }
}
