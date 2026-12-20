import {
  ForbiddenException,
  NotFoundException,
  ServiceUnavailableException,
  UnauthorizedException,
} from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { EurekaService } from '../eureka/eureka.service';
import { UserManagementService } from './user-management.service';

describe('UserManagementService', () => {
  const originalFetch = global.fetch;

  afterEach(() => {
    global.fetch = originalFetch;
    jest.restoreAllMocks();
  });

  function createService(options?: {
    eurekaUrl?: string | null;
    env?: Record<string, string>;
  }): {
    service: UserManagementService;
    getServiceBaseUrl: jest.Mock;
  } {
    const getServiceBaseUrl = jest
      .fn()
      .mockResolvedValue(
        options?.eurekaUrl === undefined
          ? 'http://localhost:8083'
          : options.eurekaUrl,
      );

    const eurekaService = { getServiceBaseUrl } as unknown as EurekaService;
    const env = options?.env ?? {};
    const configService = {
      get: jest.fn((key: string) => env[key]),
    } as unknown as ConfigService;

    return {
      service: new UserManagementService(eurekaService, configService),
      getServiceBaseUrl,
    };
  }

  it('résout MS1 via Eureka et récupère un utilisateur par keycloakId', async () => {
    const payload = {
      keycloakId: '1d61a4a5-b24b-4ef4-87e6-d9125c60f74c',
      firstName: 'Sami',
      lastName: 'Khelifi',
      phone: '22112233',
      address: 'Nabeul',
      userRole: 'AGRICULTEUR',
      status: 'ACTIVE',
    };

    const fetchMock = jest.fn().mockResolvedValue({
      ok: true,
      json: jest.fn().mockResolvedValue(payload),
    });
    global.fetch = fetchMock as unknown as typeof fetch;

    const { service, getServiceBaseUrl } = createService();
    const result = await service.getUserByKeycloakId(
      '1d61a4a5-b24b-4ef4-87e6-d9125c60f74c',
      'Bearer admin-jwt',
    );

    expect(getServiceBaseUrl).toHaveBeenCalledWith('USER-MANAGEMENT-SERVICE');
    expect(fetchMock).toHaveBeenCalledWith(
      'http://localhost:8083/api/ms1/users/keycloak/1d61a4a5-b24b-4ef4-87e6-d9125c60f74c',
      expect.objectContaining({
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer admin-jwt',
        },
      }),
    );
    expect(result).toEqual(payload);
  });

  it('appelle /api/ms1/users/me avec le jeton Bearer fourni', async () => {
    const profile = { id: 10, keycloakId: 'kc-10', userRole: 'CLIENT' };
    const fetchMock = jest.fn().mockResolvedValue({
      ok: true,
      json: jest.fn().mockResolvedValue(profile),
    });
    global.fetch = fetchMock as unknown as typeof fetch;

    const { service } = createService();
    const result = await service.getAuthenticatedProfile('Bearer user-jwt');

    expect(fetchMock).toHaveBeenCalledWith(
      'http://localhost:8083/api/ms1/users/me',
      expect.objectContaining({ method: 'GET' }),
    );
    expect(result).toEqual(profile);
  });

  it('refuse un appel sans en-tête Authorization Bearer', async () => {
    const { service } = createService();

    await expect(service.getUserByKeycloakId('kc-1')).rejects.toThrow(
      UnauthorizedException,
    );
  });

  it('propage 403 et 404 retournés par MS1', async () => {
    const { service } = createService();

    global.fetch = jest.fn().mockResolvedValue({
      ok: false,
      status: 403,
      text: jest.fn().mockResolvedValue(JSON.stringify({ message: 'Accès refusé' })),
    }) as unknown as typeof fetch;

    await expect(
      service.getUserByKeycloakId('kc-1', 'Bearer client-jwt'),
    ).rejects.toThrow(ForbiddenException);

    global.fetch = jest.fn().mockResolvedValue({
      ok: false,
      status: 404,
      text: jest.fn().mockResolvedValue(JSON.stringify({ message: 'Introuvable' })),
    }) as unknown as typeof fetch;

    await expect(
      service.getUserByKeycloakId('kc-404', 'Bearer admin-jwt'),
    ).rejects.toThrow(NotFoundException);
  });

  it('retourne 503 si MS1 est introuvable dans Eureka et sans fallback', async () => {
    const { service } = createService({ eurekaUrl: null });

    await expect(
      service.getUserByKeycloakId('kc-1', 'Bearer admin-jwt'),
    ).rejects.toThrow(ServiceUnavailableException);
  });

  it('retourne 503 si l’appel réseau vers MS1 échoue', async () => {
    const { service } = createService();
    global.fetch = jest
      .fn()
      .mockRejectedValue(new Error('ECONNREFUSED')) as unknown as typeof fetch;

    await expect(
      service.getUserByKeycloakId('kc-1', 'Bearer admin-jwt'),
    ).rejects.toThrow(ServiceUnavailableException);
  });
});
