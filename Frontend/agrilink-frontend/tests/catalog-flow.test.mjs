import test from 'node:test';
import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { readFileSync } from 'node:fs';
import ts from 'typescript';
import '@angular/compiler';
import { Injector, runInInjectionContext, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { firstValueFrom, of, Subject, throwError } from 'rxjs';

// The existing Node suite strips types, but Angular components also need decorators.
registerHooks({
  resolve(specifier, context, next) {
    if (specifier.startsWith('.') && context.parentURL?.endsWith('.ts') && !specifier.endsWith('.ts'))
      return next(specifier + '.ts', context);
    return next(specifier, context);
  },
  load(url, context, next) {
    if (!url.endsWith('.ts')) return next(url, context);
    const { outputText } = ts.transpileModule(readFileSync(new URL(url), 'utf8'), {
      compilerOptions: {
        module: ts.ModuleKind.ESNext,
        target: ts.ScriptTarget.ES2022,
        experimentalDecorators: true,
      },
    });
    return { format: 'module', source: outputText, shortCircuit: true };
  },
});

const { Cart } = await import('../src/app/components/orders/cart/cart.ts');
const { CartService } = await import('../src/app/services/cart.service.ts');
const { OrderApiService } = await import('../src/app/services/order-api.service.ts');
const { CustomerContextService } = await import('../src/app/services/customer-context.service.ts');
const { AuthService } = await import('../src/app/services/auth.service.ts');
const { ORDER_API_CONFIG } = await import('../src/app/config/order-api.config.ts');
const { lineName } = await import('../src/app/components/orders/order-view.ts');
const { ProductService } = await import('../src/app/services/product.service.ts');
const base = 'http://localhost:9000/api/orders';
const line = {
  offerId: 'offer',
  productId: 'product',
  farmerId: 'farm',
  name: 'Tomates',
  quantity: 2,
  availableQuantity: 50,
  unitPrice: 4,
};
const live = { ...line, produitId: 1000, name: 'Tomates de Nabeul', unitPrice: 5 };

function fixture(lines = [line]) {
  const calls = [],
    navigation = [],
    requests = new Map();
  const items = signal(lines);
  const session = signal({ keycloakId: 'client', primaryRole: 'CLIENT' });
  const http = {
    post(url, body) {
      calls.push([url, body]);
      if (url === base) return of({ id: 8 });
      const response = new Subject();
      requests.set(body.offerId, response);
      return response;
    },
    get(url, options) {
      calls.push([url, options.params.ids]);
      return of([live]);
    },
  };
  const injector = Injector.create({
    providers: [
      { provide: HttpClient, useValue: http },
      { provide: Router, useValue: { navigate: (...args) => navigation.push(args) } },
      { provide: AuthService, useValue: { session } },
      {
        provide: CustomerContextService,
        useValue: { getCustomer: () => of({ address: ' Tunis ' }), getCustomerId: () => of(2) },
      },
      { provide: ORDER_API_CONFIG, useValue: { baseUrl: 'http://localhost:9000' } },
      {
        provide: CartService,
        useValue: {
          items,
          lineCount: () => items().length,
          replace: (list) => items.set(list),
          clear: () => items.set([]),
        },
      },
      { provide: OrderApiService, useFactory: () => new OrderApiService() },
    ],
  });
  const cart = runInInjectionContext(injector, () => new Cart());
  function resolve(ref) {
    const r = requests.get(ref.offerId);
    r.next(ref);
    r.complete();
  }
  return {
    cart,
    calls,
    navigation,
    items,
    requests,
    resolve,
    session,
    api: injector.get(OrderApiService),
    http,
  };
}

test('resolves every offer in parallel before posting only MS3 IDs and quantities', () => {
  const second = { ...line, offerId: 'second', farmerId: 'second-farm' };
  const f = fixture([line, second]);
  f.cart.submit();
  assert.deepEqual(
    f.calls,
    ['offer', 'second'].map((offerId) => [base + '/catalog/resolve', { offerId }]),
  );
  f.resolve({ ...second, produitId: 1001 });
  assert.equal(f.calls.length, 2);
  f.resolve(live);
  assert.deepEqual(f.calls[2], [
    base,
    {
      deliveryAddress: 'Tunis',
      lignes: [
        { produitId: 1000, quantite: 2 },
        { produitId: 1001, quantite: 2 },
      ],
    },
  ]);
  assert.deepEqual(f.items(), []);
  assert.deepEqual(f.navigation, [[['/commandes', 8]]]);
});

test('stock drop refreshes name, price and availability without posting', () => {
  const f = fixture();
  f.cart.submit();
  f.resolve({ ...live, availableQuantity: 1 });
  assert.equal(f.calls.length, 1);
  assert.equal(f.items()[0].unitPrice, 5);
  assert.equal(f.items()[0].availableQuantity, 1);
  assert.match(f.cart.actionError(), /Tomates de Nabeul.*stock insuffisant/);
  assert.equal(f.cart.submitting(), false);
});

test('404 flags the unavailable line and keeps the cart', () => {
  const f = fixture();
  f.cart.submit();
  f.requests.get('offer').error({ status: 404 });
  assert.equal(f.calls.length, 1);
  assert.equal(f.items()[0].availableQuantity, 0);
  assert.match(f.cart.actionError(), /Tomates.*indisponible/);
});

test('guest checkout preserves items and redirects back to the cart', () => {
  const f = fixture();
  f.session.set(null);
  f.cart.submit();
  assert.deepEqual(f.navigation, [[['/login'], { queryParams: { redirect: '/panier' } }]]);
  assert.equal(f.items().length, 1);
  assert.equal(f.calls.length, 0);
});

test('one reference lookup enriches orders and preserves legacy labels on missing records or failure', async () => {
  const f = fixture();
  const orders = [{ lignes: [{ produitId: 1000 }, { produitId: 101 }] }, { lignes: [{ produitId: 1000 }] }];
  assert.deepEqual(await firstValueFrom(f.api.getCatalogReferences([])), []);
  const names = await firstValueFrom(f.api.productNames(orders));
  assert.deepEqual(f.calls, [[base + '/catalog/references', '1000,101']]);
  assert.equal(lineName(names, 1000), live.name);
  assert.equal(lineName(names, 101), 'Tomates');
  assert.equal(lineName(names, 88), 'Produit n° 88');
  f.http.get = () => throwError(() => new Error('offline'));
  assert.deepEqual(await firstValueFrom(f.api.productNames(orders)), {});
});

test('marketplace reads all pages and surfaces later page errors', async () => {
  const service = Object.create(ProductService.prototype);
  service.ms2Api = {
    getMarketplaceOffers: ({ page }) =>
      of({ number: page, totalPages: 3, content: [{ id: page, statut: 'PUBLIEE' }] }),
  };
  assert.deepEqual(
    (await firstValueFrom(service.publishedOffers())).map((o) => o.id),
    [0, 1, 2],
  );
  service.ms2Api.getMarketplaceOffers = ({ page }) =>
    page ? throwError(() => new Error('offline')) : of({ number: 0, totalPages: 2, content: [] });
  await assert.rejects(firstValueFrom(service.publishedOffers()), /offline/);
});

test('farmer categories survive the public grocery grouping and keep their exact API values', async () => {
  const { MS2_CATEGORIES } = await import('../src/app/models/ms2.model.ts');
  const service = Object.create(ProductService.prototype);
  for (const categorie of ['CEREALE', 'OLEAGINEUX', 'AUTRE']) {
    const p = service.mapProduitDto(
      { id: 'product', designation: 'Produit', categorie, creeParAgriculteurId: 'farm' },
      [],
    );
    assert.equal(p.category, 'Epicerie');
    assert.equal(p.ms2Category, categorie);
    assert.ok(MS2_CATEGORIES.some((c) => c.value === p.ms2Category));
  }
});

test('farmer mutations use product, harvest status and offer lifecycle endpoints', async () => {
  const { AgriculturalApiService } = await import('../src/app/services/agricultural-api.service.ts');
  const calls = [];
  const http = Object.fromEntries(
    ['post', 'put', 'patch', 'delete'].map((method) => [
      method,
      (path, body) => {
        calls.push([method, path, body]);
        return of({});
      },
    ]),
  );
  const injector = Injector.create({ providers: [{ provide: HttpClient, useValue: http }] });
  const api = runInInjectionContext(injector, () => new AgriculturalApiService());
  await firstValueFrom(api.updateProduct('p', { categorie: 'CEREALE' }));
  await firstValueFrom(api.deleteProduct('p'));
  await firstValueFrom(api.updateHarvestStatus('h', 'INDISPONIBLE'));
  await firstValueFrom(api.publishOffer('o'));
  await firstValueFrom(api.withdrawOffer('o'));
  await firstValueFrom(api.archiveOffer('o'));
  assert.deepEqual(calls, [
    ['put', '/api/ms2/products/p', { categorie: 'CEREALE' }],
    ['delete', '/api/ms2/products/p', undefined],
    ['patch', '/api/ms2/recoltes/h/status', { statut: 'INDISPONIBLE' }],
    ['patch', '/api/ms2/offers/o/publish', {}],
    ['patch', '/api/ms2/offers/o/withdraw', {}],
    ['patch', '/api/ms2/offers/o/archive', {}],
  ]);
  const { HttpErrorResponse } = await import('@angular/common/http');
  const conflict = new HttpErrorResponse({ status: 409, url: '/api/ms2/products/p' });
  assert.match(api.formatErrorMessage(conflict), /récoltes ou des offres/);
});

test('failed order POST keeps refreshed items and allows a retry', () => {
  const f = fixture();
  const post = f.http.post;
  f.http.post = (url, body) => (url === base ? throwError(() => new Error('indisponible')) : post(url, body));
  f.cart.submit();
  f.resolve(live);
  assert.equal(f.items()[0].ms3ProduitId, 1000);
  assert.equal(f.items()[0].unitPrice, 5);
  assert.equal(f.navigation.length, 0);
  assert.equal(f.cart.submitting(), false);
});
