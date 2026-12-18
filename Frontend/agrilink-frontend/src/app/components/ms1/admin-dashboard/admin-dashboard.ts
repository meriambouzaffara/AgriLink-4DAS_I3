import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterModule } from '@angular/router';
import {
  AdminAssignableRole,
  PageResponse,
  UserResponse,
  UserRole,
  UserStatisticsResponse,
} from '../../../models/user.model';
import { UserApiService } from '../../../services/user-api.service';
import { AuthService } from '../../../services/auth.service';

@Component({
  selector: 'app-admin-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, ReactiveFormsModule, RouterModule],
  templateUrl: './admin-dashboard.html',
  styleUrl: './admin-dashboard.css',
})
export class AdminDashboard implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly userApi = inject(UserApiService);
  readonly authService = inject(AuthService);

  readonly stats = signal<UserStatisticsResponse | null>(null);
  readonly pageData = signal<PageResponse<UserResponse> | null>(null);
  readonly users = computed(() => this.pageData()?.content ?? []);

  readonly searchTerm = signal('');
  readonly selectedRoleFilter = signal<UserRole | ''>('');
  readonly currentPage = signal(0);
  readonly pageSize = 10;

  readonly loadingUsers = signal(false);
  readonly loadingStats = signal(false);
  readonly actionLoadingId = signal<number | null>(null);

  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  // Detail modal
  readonly selectedUser = signal<UserResponse | null>(null);
  readonly loadingDetails = signal(false);

  // Create managed user modal
  readonly showCreateModal = signal(false);
  readonly creatingUser = signal(false);
  readonly createError = signal<string | null>(null);

  // Link an account already present in the configured Keycloak realm.
  readonly showSynchronizeModal = signal(false);
  readonly synchronizingUser = signal(false);
  readonly synchronizeError = signal<string | null>(null);

  // Delete confirmation modal
  readonly userToDelete = signal<UserResponse | null>(null);

  readonly roleOptions: UserRole[] = [
    'CLIENT',
    'AGRICULTEUR',
    'TRANSPORTEUR',
    'RESPONSABLE_COOPERATIVE',
    'RESPONSABLE_QUALITE',
    'ADMIN',
  ];

  readonly createForm = this.fb.nonNullable.group({
    username: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(100)]],
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    phone: ['', [Validators.maxLength(20)]],
    address: ['', [Validators.maxLength(255)]],
    userRole: ['RESPONSABLE_COOPERATIVE' as AdminAssignableRole, [Validators.required]],
  });

  readonly synchronizeForm = this.fb.nonNullable.group({
    username: ['', [Validators.required, Validators.maxLength(100)]],
    phone: ['', [Validators.maxLength(20)]],
    address: ['', [Validators.maxLength(255)]],
  });

  ngOnInit(): void {
    this.refreshAll();
  }

  refreshAll(): void {
    this.loadStatistics();
    this.loadUsers(this.currentPage());
  }

  loadStatistics(): void {
    this.loadingStats.set(true);
    this.userApi.getStatistics().subscribe({
      next: (res) => {
        this.stats.set(res);
        this.loadingStats.set(false);
      },
      error: (err) => {
        this.loadingStats.set(false);
        this.errorMessage.set(this.userApi.formatErrorMessage(err));
      },
    });
  }

  loadUsers(page = 0): void {
    this.loadingUsers.set(true);
    this.errorMessage.set(null);
    this.currentPage.set(page);

    this.userApi
      .searchUsers(this.searchTerm(), this.selectedRoleFilter(), page, this.pageSize)
      .subscribe({
        next: (res) => {
          this.pageData.set(res);
          this.loadingUsers.set(false);
        },
        error: (err) => {
          this.loadingUsers.set(false);
          this.errorMessage.set(this.userApi.formatErrorMessage(err));
        },
      });
  }

  applyFilters(): void {
    this.loadUsers(0);
  }

  resetFilters(): void {
    this.searchTerm.set('');
    this.selectedRoleFilter.set('');
    this.loadUsers(0);
  }

  isFirstPage(): boolean {
    const p = this.pageData();
    if (!p) {
      return true;
    }
    return p.first ?? p.page <= 0;
  }

  isLastPage(): boolean {
    const p = this.pageData();
    if (!p) {
      return true;
    }
    return p.last ?? (p.totalPages <= 0 || p.page + 1 >= p.totalPages);
  }

  prevPage(): void {
    if (!this.isFirstPage()) {
      this.loadUsers(this.currentPage() - 1);
    }
  }

  nextPage(): void {
    if (!this.isLastPage()) {
      this.loadUsers(this.currentPage() + 1);
    }
  }

  viewUser(id: number): void {
    this.loadingDetails.set(true);
    this.errorMessage.set(null);
    this.userApi.getUserById(id).subscribe({
      next: (user) => {
        this.selectedUser.set(user);
        this.loadingDetails.set(false);
      },
      error: (err) => {
        this.loadingDetails.set(false);
        this.errorMessage.set(this.userApi.formatErrorMessage(err));
      },
    });
  }

  closeUserModal(): void {
    this.selectedUser.set(null);
  }

  activateUser(user: UserResponse): void {
    this.actionLoadingId.set(user.id);
    this.errorMessage.set(null);
    this.successMessage.set(null);

    this.userApi.activateUser(user.id).subscribe({
      next: (updated) => {
        this.actionLoadingId.set(null);
        this.successMessage.set(
          `Compte de ${updated.firstName} ${updated.lastName} activé avec succès.`
        );
        if (this.selectedUser()?.id === updated.id) {
          this.selectedUser.set(updated);
        }
        this.loadUsers(this.currentPage());
      },
      error: (err) => {
        this.actionLoadingId.set(null);
        this.errorMessage.set(this.userApi.formatErrorMessage(err));
      },
    });
  }

  deactivateUser(user: UserResponse): void {
    this.actionLoadingId.set(user.id);
    this.errorMessage.set(null);
    this.successMessage.set(null);

    this.userApi.deactivateUser(user.id).subscribe({
      next: (updated) => {
        this.actionLoadingId.set(null);
        this.successMessage.set(
          `Compte de ${updated.firstName} ${updated.lastName} désactivé avec succès.`
        );
        if (this.selectedUser()?.id === updated.id) {
          this.selectedUser.set(updated);
        }
        this.loadUsers(this.currentPage());
      },
      error: (err) => {
        this.actionLoadingId.set(null);
        this.errorMessage.set(this.userApi.formatErrorMessage(err));
      },
    });
  }

  openDeleteModal(user: UserResponse): void {
    this.errorMessage.set(null);
    this.successMessage.set(null);
    this.userToDelete.set(user);
  }

  closeDeleteModal(): void {
    if (this.actionLoadingId() === this.userToDelete()?.id) {
      return;
    }
    this.userToDelete.set(null);
  }

  confirmDeleteUser(): void {
    const user = this.userToDelete();
    if (!user) {
      return;
    }

    this.actionLoadingId.set(user.id);
    this.errorMessage.set(null);
    this.successMessage.set(null);

    this.userApi.deleteUser(user.id).subscribe({
      next: () => {
        this.actionLoadingId.set(null);
        this.userToDelete.set(null);
        this.successMessage.set(
          `Utilisateur ${user.firstName} ${user.lastName} supprimé de Keycloak et H2.`
        );
        if (this.selectedUser()?.id === user.id) {
          this.selectedUser.set(null);
        }
        this.refreshAll();
      },
      error: (err) => {
        this.actionLoadingId.set(null);
        this.userToDelete.set(null);
        this.errorMessage.set(this.userApi.formatErrorMessage(err));
      },
    });
  }

  openCreateModal(): void {
    this.createError.set(null);
    this.createForm.reset({
      username: '',
      email: '',
      password: '',
      firstName: '',
      lastName: '',
      phone: '',
      address: '',
      userRole: 'RESPONSABLE_COOPERATIVE',
    });
    this.showCreateModal.set(true);
  }

  closeCreateModal(): void {
    this.showCreateModal.set(false);
  }

  submitCreateUser(): void {
    if (this.createForm.invalid) {
      this.createForm.markAllAsTouched();
      return;
    }

    this.creatingUser.set(true);
    this.createError.set(null);
    const v = this.createForm.getRawValue();

    this.userApi
      .adminCreateUser({
        username: v.username.trim(),
        email: v.email.trim(),
        password: v.password,
        firstName: v.firstName.trim(),
        lastName: v.lastName.trim(),
        phone: v.phone.trim() || undefined,
        address: v.address.trim() || undefined,
        userRole: v.userRole,
      })
      .subscribe({
        next: (created) => {
          this.creatingUser.set(false);
          this.showCreateModal.set(false);
          this.successMessage.set(
            `Responsable ${created.firstName} ${created.lastName} (${created.userRole}) créé avec succès.`
          );
          this.refreshAll();
        },
        error: (err) => {
          this.creatingUser.set(false);
          this.createError.set(this.userApi.formatErrorMessage(err));
        },
      });
  }

  openSynchronizeModal(): void {
    this.synchronizeError.set(null);
    this.synchronizeForm.reset({ username: '', phone: '', address: '' });
    this.showSynchronizeModal.set(true);
  }

  submitSynchronizeUser(): void {
    if (this.synchronizeForm.invalid) {
      this.synchronizeForm.markAllAsTouched();
      return;
    }

    this.synchronizingUser.set(true);
    this.synchronizeError.set(null);
    const values = this.synchronizeForm.getRawValue();
    this.userApi.synchronizeExistingUser({
      username: values.username.trim(),
      phone: values.phone.trim() || undefined,
      address: values.address.trim() || undefined,
    }).subscribe({
      next: (profile) => {
        this.synchronizingUser.set(false);
        this.showSynchronizeModal.set(false);
        this.successMessage.set(
          `Compte Keycloak ${profile.firstName} ${profile.lastName} lié à MS1 avec le rôle ${profile.userRole}.`
        );
        this.refreshAll();
      },
      error: (err) => {
        this.synchronizingUser.set(false);
        this.synchronizeError.set(this.userApi.formatErrorMessage(err));
      },
    });
  }

  roleCount(role: UserRole): number {
    return this.stats()?.byRole?.[role] ?? 0;
  }

  formatRoleLabel(role: UserRole): string {
    switch (role) {
      case 'RESPONSABLE_COOPERATIVE':
        return 'Resp. Coopérative';
      case 'RESPONSABLE_QUALITE':
        return 'Resp. Qualité';
      case 'AGRICULTEUR':
        return 'Agriculteur';
      case 'TRANSPORTEUR':
        return 'Transporteur';
      case 'CLIENT':
        return 'Client';
      case 'ADMIN':
        return 'Admin';
    }
  }
}
