import { EurekaService } from './eureka.service';

describe('EurekaService', () => {
  const originalEnabled = process.env.EUREKA_ENABLED;

  afterEach(() => {
    if (originalEnabled === undefined) {
      delete process.env.EUREKA_ENABLED;
    } else {
      process.env.EUREKA_ENABLED = originalEnabled;
    }
  });

  it('retourne l’URL de l’instance UP enregistrée dans Eureka', async () => {
    process.env.EUREKA_ENABLED = 'true';
    const service = new EurekaService();
    const internalClient = (
      service as unknown as {
        client: {
          getInstancesByAppId: jest.Mock;
          fetchRegistry: jest.Mock;
        };
      }
    ).client;

    internalClient.getInstancesByAppId = jest.fn().mockReturnValue([
      { hostName: 'localhost', status: 'DOWN', port: { $: 8089, '@enabled': 'true' } },
      { hostName: '127.0.0.1', status: 'UP', port: { $: 8083, '@enabled': 'true' } },
    ]);

    const url = await service.getServiceBaseUrl('USER-MANAGEMENT-SERVICE');
    expect(url).toBe('http://127.0.0.1:8083');
  });

  it('rafraîchit le registre Eureka si le cache est vide', async () => {
    process.env.EUREKA_ENABLED = 'true';
    const service = new EurekaService();
    const internalClient = (
      service as unknown as {
        client: {
          getInstancesByAppId: jest.Mock;
          fetchRegistry: jest.Mock;
        };
      }
    ).client;

    internalClient.getInstancesByAppId = jest
      .fn()
      .mockReturnValueOnce([])
      .mockReturnValueOnce([
        { hostName: 'ms1-host', status: 'UP', port: { $: 8083, '@enabled': 'true' } },
      ]);
    internalClient.fetchRegistry = jest.fn((cb: () => void) => cb());

    const url = await service.getServiceBaseUrl('USER-MANAGEMENT-SERVICE');
    expect(internalClient.fetchRegistry).toHaveBeenCalledTimes(1);
    expect(url).toBe('http://ms1-host:8083');
  });

  it('retourne null si aucune instance n’est disponible', async () => {
    process.env.EUREKA_ENABLED = 'true';
    const service = new EurekaService();
    const internalClient = (
      service as unknown as {
        client: {
          getInstancesByAppId: jest.Mock;
          fetchRegistry: jest.Mock;
        };
      }
    ).client;

    internalClient.getInstancesByAppId = jest.fn().mockReturnValue([]);
    internalClient.fetchRegistry = jest.fn((cb: () => void) => cb());

    const url = await service.getServiceBaseUrl('USER-MANAGEMENT-SERVICE');
    expect(url).toBeNull();
  });
});
