import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { SelfRegisterRole, UserResponse, UserRole } from '../../../models/user.model';
import { UserApiService } from '../../../services/user-api.service';
import { AuthService } from '../../../services/auth.service';

interface RoleWorkspaceLink {
  label: string;
  route: string;
  icon: string;
}

interface RoleProfileMeta {
  title: string;
  subtitle: string;
  badge: string;
  icon: string;
  addressLabel: string;
  workspaceLinks: RoleWorkspaceLink[];
}

const ROLE_META_MAP: Record<UserRole, RoleProfileMeta> = {
  CLIENT: {
    title: 'MON PROFIL CLIENT',
    subtitle: 'Espace Acheteur & Commandes AgriLink',
    badge: 'Client Vérifié',
    icon: 'fa-shopping-basket',
    addressLabel: 'Adresse de livraison',
    workspaceLinks: [
      { label: 'Explorer la Marketplace', route: '/marketplace', icon: 'fa-store' },
      { label: 'Mon Panier', route: '/panier', icon: 'fa-shopping-cart' },
      { label: 'Mes Commandes', route: '/commandes', icon: 'fa-receipt' },
    ],
  },
  AGRICULTEUR: {
    title: 'MON PROFIL AGRICULTEUR',
    subtitle: 'Portail Producteur & Exploitations',
    badge: 'Agriculteur',
    icon: 'fa-tractor',
    addressLabel: "Adresse de l'exploitation",
    workspaceLinks: [
      { label: 'Tableau de bord Agriculteur', route: '/espace-agriculteur', icon: 'fa-chart-pie' },
      { label: 'Mes Offres', route: '/espace-agriculteur/offres', icon: 'fa-tags' },
      { label: 'Mes Récoltes', route: '/espace-agriculteur/recoltes', icon: 'fa-seedling' },
    ],
  },
  TRANSPORTEUR: {
    title: 'MON PROFIL TRANSPORTEUR',
    subtitle: 'Logistique & Acheminement des Livraisons',
    badge: 'Transporteur',
    icon: 'fa-truck',
    addressLabel: 'Zone / Adresse de base',
    workspaceLinks: [
      { label: 'Voir la Marketplace', route: '/marketplace', icon: 'fa-store' },
    ],
  },
  RESPONSABLE_COOPERATIVE: {
    title: 'PROFIL RESPONSABLE COOPÉRATIVE',
    subtitle: 'Pilotage des Coopératives & Partenariats',
    badge: 'Responsable Coopérative',
    icon: 'fa-building',
    addressLabel: 'Adresse de la coopérative',
    workspaceLinks: [
      { label: 'Espace Coopérative', route: '/espace-cooperative', icon: 'fa-chart-line' },
      { label: 'Annonces', route: '/espace-cooperative/annonces', icon: 'fa-bullhorn' },
      { label: 'Propositions', route: '/espace-cooperative/propositions', icon: 'fa-handshake' },
    ],
  },
  RESPONSABLE_QUALITE: {
    title: 'PROFIL RESPONSABLE QUALITÉ',
    subtitle: 'Contrôles Sanitaires & Certifications',
    badge: 'Responsable Qualité',
    icon: 'fa-award',
    addressLabel: 'Adresse de rattachement',
    workspaceLinks: [
      { label: 'Espace Qualité', route: '/espace-qualite', icon: 'fa-clipboard-check' },
      { label: 'Contrôles', route: '/espace-qualite/controles', icon: 'fa-microscope' },
      { label: 'Certifications', route: '/espace-qualite/certifications', icon: 'fa-certificate' },
    ],
  },
  ADMIN: {
    title: 'MON PROFIL ADMINISTRATEUR',
    subtitle: 'Administration Centrale AgriLink',
    badge: 'Administrateur',
    icon: 'fa-shield-alt',
    addressLabel: 'Adresse',
    workspaceLinks: [
      { label: 'Dashboard Utilisateurs', route: '/admin/users', icon: 'fa-users-cog' },
    ],
  },
};

@Component({
  selector: 'app-user-profile',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterModule],
  templateUrl: './profile.html',
  styleUrl: './profile.css',
})
export class UserProfile implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly userApi = inject(UserApiService);
  readonly authService = inject(AuthService);

  readonly profile = signal<UserResponse | null>(null);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly editing = signal(false);
  readonly missingProfile = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  readonly activeRole = computed<UserRole>(() => {
    const p = this.profile();
    if (p) {
      return p.userRole;
    }
    const routeRole = this.route.snapshot.data?.['profileRole'] as UserRole | undefined;
    return routeRole ?? this.authService.currentRole() ?? 'CLIENT';
  });

  readonly roleMeta = computed<RoleProfileMeta>(() => ROLE_META_MAP[this.activeRole()]);

  readonly initials = computed(() => {
    const p = this.profile();
    if (!p) {
      return (this.authService.currentUsername().slice(0, 2) || 'AG').toUpperCase();
    }
    return `${p.firstName.charAt(0)}${p.lastName.charAt(0)}`.toUpperCase();
  });

  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    phone: ['', [Validators.maxLength(20)]],
    address: ['', [Validators.maxLength(255)]],
  });

  ngOnInit(): void {
    this.loadProfile();
  }

  loadProfile(): void {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.missingProfile.set(false);

    this.userApi.getMyProfile().subscribe({
      next: (user) => {
        this.profile.set(user);
        this.patchForm(user);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.loading.set(false);
        if (err instanceof HttpErrorResponse && err.status === 404) {
          this.missingProfile.set(true);
          this.editing.set(this.activeRole() !== 'ADMIN');
        } else {
          this.errorMessage.set(this.userApi.formatErrorMessage(err));
        }
      },
    });
  }

  startEdit(): void {
    const p = this.profile();
    if (p) {
      this.patchForm(p);
    }
    this.successMessage.set(null);
    this.errorMessage.set(null);
    this.editing.set(true);
  }

  cancelEdit(): void {
    const p = this.profile();
    if (p) {
      this.patchForm(p);
      this.editing.set(false);
    }
    this.errorMessage.set(null);
  }

  saveProfile(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.saving.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);

    const v = this.form.getRawValue();

    if (this.missingProfile()) {
      const role = this.activeRole();
      if (role !== 'CLIENT' && role !== 'AGRICULTEUR' && role !== 'TRANSPORTEUR') {
        this.saving.set(false);
        this.errorMessage.set(
          'Ce rôle doit être créé par un administrateur via le tableau de bord.'
        );
        return;
      }

      this.userApi
        .createMyProfile({
          firstName: v.firstName.trim(),
          lastName: v.lastName.trim(),
          phone: v.phone.trim() || undefined,
          address: v.address.trim() || undefined,
          userRole: role as SelfRegisterRole,
        })
        .subscribe({
          next: (created) => {
            this.profile.set(created);
            this.missingProfile.set(false);
            this.editing.set(false);
            this.saving.set(false);
            this.successMessage.set('Profil créé avec succès.');
          },
          error: (err) => {
            this.saving.set(false);
            this.errorMessage.set(this.userApi.formatErrorMessage(err));
          },
        });
      return;
    }

    this.userApi
      .updateMyProfile({
        firstName: v.firstName.trim(),
        lastName: v.lastName.trim(),
        phone: v.phone.trim() || undefined,
        address: v.address.trim() || undefined,
      })
      .subscribe({
        next: (updated) => {
          this.profile.set(updated);
          this.patchForm(updated);
          this.editing.set(false);
          this.saving.set(false);
          this.successMessage.set('Informations personnelles mises à jour avec succès.');
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMessage.set(this.userApi.formatErrorMessage(err));
        },
      });
  }

  private patchForm(user: UserResponse): void {
    this.form.patchValue({
      firstName: user.firstName,
      lastName: user.lastName,
      phone: user.phone ?? '',
      address: user.address ?? '',
    });
  }
}
