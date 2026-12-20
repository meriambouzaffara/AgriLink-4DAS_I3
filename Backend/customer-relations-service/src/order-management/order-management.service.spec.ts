import {
  BadRequestException,
  NotFoundException,
  ServiceUnavailableException,
  UnauthorizedException,
} from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { EurekaService } from '../eureka/eureka.service';
import { OrderManagementService } from './order-management.service';

describe('OrderManagementService', () => {
  let service: OrderManagementService;
  let eureka: { getServiceBaseUrl: jest.Mock };
  let fetchMock: jest.Mock;
  const originalFetch = global.fetch;
  const bearer = 'Bearer genuine.test.token';

  beforeEach(() => {
    eureka = {
      getServiceBaseUrl: jest.fn().mockResolvedValue('http://ms3:8087'),
    };
    const config = { get: jest.fn().mockReturnValue(undefined) };
    service = new OrderManagementService(
      eureka as unknown as EurekaService,
      config as unknown as ConfigService,
    );
    fetchMock = jest.fn().mockResolvedValue({ ok: true, status: 200 });
    global.fetch = fetchMock as typeof fetch;
  });

  afterEach(() => {
    global.fetch = originalFetch;
    jest.useRealTimers();
  });

  it('découvre MS3 et transmet le Bearer original pour une commande valide', async () => {
    await service.verifyCustomerOrder('42', bearer);
    expect(eureka.getServiceBaseUrl).toHaveBeenCalledWith('ORDER-SERVICE');
    expect(fetchMock).toHaveBeenCalledWith(
      'http://ms3:8087/api/orders/42',
      expect.objectContaining({
        method: 'GET',
        headers: { Accept: 'application/json', Authorization: bearer },
      }),
    );
  });

  it('refuse les identifiants non décimaux, nuls, négatifs et hors Long', async () => {
    for (const id of ['cmd-001', '0', '-1', '1.5', '9223372036854775808']) {
      await expect(service.verifyCustomerOrder(id, bearer)).rejects.toBeInstanceOf(
        BadRequestException,
      );
    }
    expect(fetchMock).not.toHaveBeenCalled();
    expect(eureka.getServiceBaseUrl).not.toHaveBeenCalled();
  });

  it('refuse un Bearer absent ou invalide', async () => {
    for (const auth of [undefined, 'Basic abc', 'Bearer one two']) {
      await expect(service.verifyCustomerOrder('42', auth)).rejects.toBeInstanceOf(
        UnauthorizedException,
      );
    }
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('masque les commandes absentes et étrangères sous le même 404', async () => {
    fetchMock.mockResolvedValue({ ok: false, status: 404 });
    await expect(service.verifyCustomerOrder('42', bearer)).rejects.toBeInstanceOf(
      NotFoundException,
    );
  });

  it('propage un rejet de jeton MS3 en 401', async () => {
    fetchMock.mockResolvedValue({ ok: false, status: 401 });
    await expect(service.verifyCustomerOrder('42', bearer)).rejects.toBeInstanceOf(
      UnauthorizedException,
    );
  });

  it('renvoie 503 si MS3 est absent de Eureka et sans URL de secours', async () => {
    eureka.getServiceBaseUrl.mockResolvedValue(null);
    await expect(service.verifyCustomerOrder('42', bearer)).rejects.toBeInstanceOf(
      ServiceUnavailableException,
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('renvoie 503 sur erreur réseau ou réponse serveur', async () => {
    fetchMock.mockRejectedValueOnce(new Error('connection refused'));
    await expect(service.verifyCustomerOrder('42', bearer)).rejects.toBeInstanceOf(
      ServiceUnavailableException,
    );
    fetchMock.mockResolvedValueOnce({ ok: false, status: 503 });
    await expect(service.verifyCustomerOrder('42', bearer)).rejects.toBeInstanceOf(
      ServiceUnavailableException,
    );
  });

  it('interrompt un appel MS3 trop lent et renvoie 503', async () => {
    fetchMock.mockImplementation(
      (_url: string, init: RequestInit) =>
        new Promise((_resolve, reject) => {
          init.signal?.addEventListener('abort', () => reject(new Error('aborted')));
        }),
    );
    jest.useFakeTimers();
    const pending = service.verifyCustomerOrder('42', bearer);
    const assertion = expect(pending).rejects.toBeInstanceOf(
      ServiceUnavailableException,
    );
    await Promise.resolve();
    await jest.advanceTimersByTimeAsync(5000);
    await assertion;
  });
});
