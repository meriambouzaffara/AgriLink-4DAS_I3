import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { QualityHarvestTracking } from './quality-harvest-tracking';
import { SuiviRecolteService } from '../../../services/suivi-recolte.service';
import { CertificationService } from '../../../services/certification.service';
import { SuiviRecolteQualiteDTO } from '../../../models/suivi-recolte.model';

const sampleSuivis: SuiviRecolteQualiteDTO[] = [
  {
    idSuivi: 1,
    recolteId: '4fa456c2-88dd-4567-b128-82826fa68fab',
    productId: 'fe1b1f3c-8aad-4766-a6c0-e8b6957decbf',
    agriculteurId: '475fda76-13c0-4954-8a87-6ce99907e08a',
    totalQuantity: 125,
    harvestDate: '2026-12-20',
    statutSuivi: 'EN_ATTENTE_CONTROLE',
    eventId: 'evt-12345',
    dateDeclarationRecue: '2026-12-20T10:15:00',
    observationsInitiales: 'Récolte déclarée reçue de MS2 via RabbitMQ - prête pour contrôle qualité.',
    agriculteurFirstName: 'Sami',
    agriculteurLastName: 'Khelifi',
    agriculteurPhone: '22123456',
    agriculteurAddress: 'Nabeul',
    agriculteurStatus: 'ACTIVE'
  },
  {
    idSuivi: 2,
    recolteId: '8f14e45f-ceea-467a-8f0b-2c4a9c9f1a11',
    productId: 'fe1b1f3c-8aad-4766-a6c0-e8b6957decbf',
    agriculteurId: '475fda76-13c0-4954-8a87-6ce99907e08a',
    totalQuantity: 200,
    harvestDate: '2026-12-21',
    statutSuivi: 'QUALITE_VALIDEE',
    eventId: 'evt-67890',
    dateDeclarationRecue: '2026-12-21T12:00:00',
    observationsInitiales: null
  }
];

describe('QualityHarvestTracking', () => {
  let service: {
    getAll: ReturnType<typeof vi.fn>;
    getByRecolteId: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    service = {
      getAll: vi.fn(() => of(sampleSuivis)),
      getByRecolteId: vi.fn(() => of(sampleSuivis[0]))
    };

    const certificationService = {
      getHarvests: vi.fn(() => of([]))
    };

    await TestBed.configureTestingModule({
      imports: [QualityHarvestTracking],
      providers: [
        provideHttpClient(),
        { provide: SuiviRecolteService, useValue: service },
        { provide: CertificationService, useValue: certificationService },
        provideRouter([])
      ]
    }).compileComponents();
  });

  it('loads and displays tracked harvests with clean business labels', () => {
    const fixture = TestBed.createComponent(QualityHarvestTracking);
    fixture.detectChanges();

    expect(service.getAll).toHaveBeenCalledOnce();
    const component = fixture.componentInstance;
    expect(component.totalCount()).toBe(2);
    expect(component.waitingCount()).toBe(1);
    expect(component.validatedCount()).toBe(1);
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('En attente de contrôle');
    expect(text).toContain('Qualité validée');
    expect(text).toContain("N'est pas contrôlé");
    expect(text).toContain('Contrôlé');
    expect(text).toContain('Sami Khelifi');
    expect(text).toContain('22123456');
    expect(text).not.toMatch(/MS2|MS6|RabbitMQ|asynchrone/i);
  });

  it('sanitizes legacy observation text from technical wording', () => {
    const fixture = TestBed.createComponent(QualityHarvestTracking);
    const cleaned = fixture.componentInstance.cleanObservation(sampleSuivis[0].observationsInitiales);
    expect(cleaned).not.toMatch(/MS2|RabbitMQ/i);
    expect(cleaned).toContain('prête pour contrôle qualité');
  });

  it('computes the next control query params for waiting harvests', () => {
    const fixture = TestBed.createComponent(QualityHarvestTracking);
    fixture.detectChanges();

    const component = fixture.componentInstance;
    expect(component.controlQueryParams(sampleSuivis[0])).toEqual({
      recolteId: sampleSuivis[0].recolteId,
      typeControle: 'RECEPTION'
    });
    expect(component.nextControlType(sampleSuivis[1])).toBeNull();
  });

  it('validates reference format before calling getByRecolteId', () => {
    const fixture = TestBed.createComponent(QualityHarvestTracking);
    fixture.detectChanges();

    const component = fixture.componentInstance;
    component.lookupRecolteId.set('invalid-ref');
    component.lookupByRecolteId();

    expect(service.getByRecolteId).not.toHaveBeenCalled();
    expect(component.lookupError()).toContain('format valide');

    component.lookupRecolteId.set(sampleSuivis[0].recolteId);
    component.lookupByRecolteId();

    expect(service.getByRecolteId).toHaveBeenCalledWith(sampleSuivis[0].recolteId);
    expect(component.lookupResult()).toEqual(sampleSuivis[0]);
  });

  it('surfaces backend errors gracefully', () => {
    service.getAll.mockReturnValue(
      throwError(() => ({ status: 503, error: { message: 'Service indisponible.' } }))
    );

    const fixture = TestBed.createComponent(QualityHarvestTracking);
    fixture.detectChanges();

    expect(fixture.componentInstance.errorMessage()).toBe('Service indisponible.');
    expect(fixture.nativeElement.textContent).toContain('Service indisponible.');
  });
});
