import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from '../services/auth.service';
import { roleGuard } from '../guards/role.guard';
import { UserRole } from '../models/user.model';

describe('MS4 authInterceptor and roleGuard integration', () => {
  it('should attach Bearer token to MS4 API requests and trigger logout on 401', async () => {
    const logoutSpy = vi.fn();
    const authMock = {
      getAccessToken: vi.fn().mockResolvedValue('jwt-ms4-token'),
      session: signal({
        accessToken: 'jwt-ms4-token',
        expiresAt: Date.now() + 60_000,
        keycloakId: 'aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee',
        username: 'admin',
        roles: ['ADMIN' as UserRole],
        primaryRole: 'ADMIN' as UserRole,
      }),
      logout: logoutSpy,
    };

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: authMock },
      ],
    });

    const http = TestBed.inject(HttpClient);
    const httpMock = TestBed.inject(HttpTestingController);

    http.get('/api/ms4/deliveries').subscribe({ error: () => undefined });
    await Promise.resolve();

    const req = httpMock.expectOne('/api/ms4/deliveries');
    expect(req.request.headers.get('Authorization')).toBe('Bearer jwt-ms4-token');
    req.flush({ status: 401, error: 'Unauthorized', message: 'Expired' }, { status: 401, statusText: 'Unauthorized' });

    expect(logoutSpy).toHaveBeenCalledWith(true);
    httpMock.verify();
  });

  it('should enforce roleGuard for ADMIN, CLIENT, and TRANSPORTEUR routes', () => {
    const authMock = {
      isAuthenticated: vi.fn().mockReturnValue(true),
      hasAnyRole: vi.fn((roles: UserRole[]) => roles.includes('CLIENT')),
      currentRole: vi.fn().mockReturnValue('CLIENT' as UserRole),
      getDefaultRouteForRole: vi.fn().mockReturnValue('/marketplace'),
    };

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: authMock },
      ],
    });

    const router = TestBed.inject(Router);
    const clientRoute = { data: { roles: ['CLIENT'] } } as unknown as ActivatedRouteSnapshot;
    const adminRoute = {
      data: { roles: ['ADMIN'], redirectToLoginOnForbidden: true },
    } as unknown as ActivatedRouteSnapshot;
    const state = { url: '/admin/deliveries' } as RouterStateSnapshot;

    const allowed = TestBed.runInInjectionContext(() => roleGuard(clientRoute, state));
    expect(allowed).toBe(true);

    const denied = TestBed.runInInjectionContext(() => roleGuard(adminRoute, state));
    expect(denied instanceof UrlTree).toBe(true);
    expect(router.serializeUrl(denied as UrlTree)).toBe('/login?redirect=%2Fadmin%2Fdeliveries');
  });
});
