import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { SelfRegisterRole } from '../../../models/user.model';
import { UserApiService } from '../../../services/user-api.service';
import { AuthService } from '../../../services/auth.service';

interface RoleOption {
  role: SelfRegisterRole;
  label: string;
  icon: string;
  subtitle: string;
  addressLabel: string;
  addressPlaceholder: string;
  phonePlaceholder: string;
}

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterModule],
  templateUrl: './register.html',
  styleUrl: './register.css',
})
export class Register {
  private readonly fb = inject(FormBuilder);
  private readonly userApi = inject(UserApiService);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  readonly roleOptions: RoleOption[] = [
    {
      role: 'CLIENT',
      label: 'Client',
      icon: 'fa-shopping-basket',
      subtitle: 'Achetez des produits agricoles frais sur la Marketplace.',
      addressLabel: 'Adresse de livraison principale',
      addressPlaceholder: 'Ex: 15 Avenue Habib Bourguiba, Tunis',
      phonePlaceholder: 'Ex: 22111222',
    },
    {
      role: 'AGRICULTEUR',
      label: 'Agriculteur',
      icon: 'fa-tractor',
      subtitle: 'Publiez vos récoltes et vos offres aux acheteurs.',
      addressLabel: "Adresse de l'exploitation agricole",
      addressPlaceholder: 'Ex: Route de Korba Km 4, Nabeul',
      phonePlaceholder: 'Ex: 22123456',
    },
    {
      role: 'TRANSPORTEUR',
      label: 'Transporteur',
      icon: 'fa-truck',
      subtitle: 'Assurez la livraison des commandes AgriLink.',
      addressLabel: 'Adresse / Zone de rattachement',
      addressPlaceholder: 'Ex: Zone Logistique, Sousse',
      phonePlaceholder: 'Ex: 22999888',
    },
  ];

  readonly selectedRole = signal<SelfRegisterRole>('CLIENT');
  readonly activeRoleMeta = computed(
    () => this.roleOptions.find((r) => r.role === this.selectedRole()) ?? this.roleOptions[0]
  );

  readonly loading = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    username: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(100)]],
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    phone: ['', [Validators.maxLength(20)]],
    address: ['', [Validators.maxLength(255)]],
  });

  selectRole(role: SelfRegisterRole): void {
    this.selectedRole.set(role);
  }

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);

    const v = this.form.getRawValue();
    const role = this.selectedRole();

    this.userApi
      .register({
        username: v.username.trim(),
        email: v.email.trim(),
        password: v.password,
        firstName: v.firstName.trim(),
        lastName: v.lastName.trim(),
        phone: v.phone.trim() || undefined,
        address: v.address.trim() || undefined,
        userRole: role,
      })
      .subscribe({
        next: () => {
          this.successMessage.set(
            'Compte créé avec succès dans Keycloak et MS1. Connexion en cours...'
          );
          // Tentative de connexion automatique via Keycloak pour rediriger selon le rôle
          this.authService.login(v.username.trim(), v.password).subscribe({
            next: (session) => {
              this.loading.set(false);
              this.router.navigate([this.authService.getDefaultRouteForRole(session.primaryRole)]);
            },
            error: () => {
              this.loading.set(false);
              this.router.navigate(['/login']);
            },
          });
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(this.userApi.formatErrorMessage(err));
        },
      });
  }
}
