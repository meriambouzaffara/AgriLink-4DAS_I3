import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import Keycloak, { KeycloakTokenParsed } from 'keycloak-js';
import { AuthSession, UserRole } from '../models/user.model';
import { MS1_API_CONFIG } from '../config/ms1-api.config';

const KNOWN_ROLES: UserRole[] = [
  'ADMIN',
  'RESPONSABLE_COOPERATIVE',
  'RESPONSABLE_QUALITE',
  'AGRICULTEUR',
  'TRANSPORTEUR',
  'CLIENT',
];

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly router = inject(Router);
  private readonly keycloak = new Keycloak({
    url: MS1_API_CONFIG.keycloak.baseUrl,
    realm: MS1_API_CONFIG.keycloak.realm,
    clientId: MS1_API_CONFIG.keycloak.clientId,
  });

  private readonly sessionSignal = signal<AuthSession | null>(null);
  readonly initializationError = signal<string | null>(null);
  readonly session = this.sessionSignal.asReadonly();
  readonly isAuthenticated = computed(() =>
    this.sessionSignal() !== null && this.keycloak.authenticated === true
  );
  readonly currentRole = computed(() => this.sessionSignal()?.primaryRole ?? null);
  readonly currentUsername = computed(() => this.sessionSignal()?.username ?? '');

  /** Initializes the Keycloak adapter before route guards run. */
  async initialize(): Promise<void> {
    // Drop tokens left by the previous localStorage-based login implementation.
    if (typeof localStorage !== 'undefined') {
      localStorage.removeItem('agrilink_auth_session');
    }
    try {
      await this.keycloak.init({
        onLoad: 'check-sso',
        pkceMethod: 'S256',
        checkLoginIframe: false,
      });
      this.refreshSessionView();
    } catch {
      this.initializationError.set(
        'Keycloak ne peut pas terminer l’authentification. Vérifiez le Realm agrilink et le client agrilink-frontend.'
      );
    }
  }

  login(redirect = '/'): void {
    const safeRedirect = redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/';
    void this.keycloak.login({
      redirectUri: `${window.location.origin}/login?redirect=${encodeURIComponent(safeRedirect)}`,
    });
  }

  logout(redirectToLogin = true): void {
    this.sessionSignal.set(null);
    if (this.keycloak.authenticated) {
      void this.keycloak.logout({
        redirectUri: redirectToLogin ? `${window.location.origin}/login` : window.location.origin,
      });
    } else if (redirectToLogin) {
      void this.router.navigate(['/login']);
    }
  }

  async getAccessToken(): Promise<string | null> {
    if (!this.keycloak.authenticated) {
      return null;
    }
    try {
      // Refresh before requests so the Gateway always receives a valid bearer token.
      await this.keycloak.updateToken(30);
      this.refreshSessionView();
      return this.keycloak.token ?? null;
    } catch {
      this.logout(true);
      return null;
    }
  }

  hasAnyRole(allowedRoles: UserRole[]): boolean {
    const roles = this.sessionSignal()?.roles ?? [];
    return allowedRoles.some((role) => roles.includes(role));
  }

  getDefaultRouteForRole(role: UserRole | null): string {
    switch (role) {
      case 'ADMIN': return '/admin/users';
      case 'CLIENT': return '/marketplace';
      case 'AGRICULTEUR': return '/espace-agriculteur';
      case 'TRANSPORTEUR': return '/marketplace';
      case 'RESPONSABLE_COOPERATIVE': return '/espace-cooperative';
      case 'RESPONSABLE_QUALITE': return '/espace-qualite';
      default: return '/marketplace';
    }
  }

  private refreshSessionView(): void {
    if (!this.keycloak.authenticated) {
      this.sessionSignal.set(null);
      return;
    }

    const payload = this.keycloak.tokenParsed;
    if (!payload) {
      this.sessionSignal.set(null);
      return;
    }
    this.sessionSignal.set(this.buildSession(payload));
  }

  private buildSession(payload: KeycloakTokenParsed): AuthSession {
    const realmRoles = Array.isArray(payload['realm_access']?.['roles'])
      ? payload['realm_access']?.['roles'] as string[]
      : [];
    const roles = KNOWN_ROLES.filter((role) => realmRoles.some((candidate) => candidate.toUpperCase() === role));
    const fullName = [payload['given_name'], payload['family_name']].filter(Boolean).join(' ').trim();

    return {
      keycloakId: String(payload['sub'] ?? ''),
      username: String(payload['preferred_username'] ?? ''),
      email: payload['email'] ? String(payload['email']) : undefined,
      fullName: fullName || undefined,
      roles,
      primaryRole: roles[0] ?? null,
    };
  }
}
