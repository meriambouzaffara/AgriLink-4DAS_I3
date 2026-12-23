import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CertificationForm } from './certification-form';
import { CertificationService } from '../../../services/certification.service';
import { CertificationDTO, RecolteCertificationDTO } from '../../../models/certification.model';

const harvest: RecolteCertificationDTO = {
  id: '4fa456c2-88dd-4567-b128-82826fa68fab',
  quantiteTotale: 100,
  dateRecolte: '2026-12-18',
  description: 'Tomate ronde'
};

const certification: CertificationDTO = {
  idCertification: 12,
  nomCertification: 'Bio',
  numeroCertification: 'CERT-12',
  dateDelivrance: '2026-12-01',
  dateExpiration: '2027-12-01',
  statut: 'VALIDEE',
  documentTeleverse: true,
  documentNomOriginal: 'cert.pdf',
  documentTypeMime: 'application/pdf',
  documentTailleOctets: 12,
  recolteId: harvest.id
};

describe('CertificationForm', () => {
  let routeId: string | null;
  let service: {
    getHarvests: ReturnType<typeof vi.fn>;
    getById: ReturnType<typeof vi.fn>;
    create: ReturnType<typeof vi.fn>;
    update: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    routeId = null;
    service = {
      getHarvests: vi.fn(() => of([harvest])),
      getById: vi.fn(() => of(certification)),
      create: vi.fn(() => of(certification)),
      update: vi.fn(() => of(certification))
    };
    await TestBed.configureTestingModule({
      imports: [CertificationForm],
      providers: [
        { provide: CertificationService, useValue: service },
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => routeId } } } }
      ]
    }).compileComponents();
  });

  it('loads MS2 harvests and displays their description, quantity, date and UUID', () => {
    const fixture = TestBed.createComponent(CertificationForm);
    fixture.detectChanges();

    expect(service.getHarvests).toHaveBeenCalledOnce();
    expect(fixture.nativeElement.textContent).toContain('Tomate ronde – 100 kg – récoltée le 18/12/2026');
    expect(fixture.nativeElement.textContent).toContain(harvest.id);
    expect(fixture.nativeElement.querySelector('input[name="recolteId"]')).toBeNull();
  });

  it('sends the selected harvest UUID when creating a certification', () => {
    const fixture = TestBed.createComponent(CertificationForm);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.nomCertification = 'Bio';
    component.numeroCertification = 'CERT-NEW';
    component.dateDelivrance = '2026-12-01';
    component.dateExpiration = '2027-12-01';
    component.recolteId = harvest.id;
    component.selectedDocument.set(new File(['%PDF-1.7'], 'cert.pdf', { type: 'application/pdf' }));
    component.submit();

    expect(service.create).toHaveBeenCalledWith(
      expect.objectContaining({ recolteId: harvest.id }),
      expect.any(File)
    );
  });

  it('preserves the existing harvest selection in edit mode', () => {
    routeId = String(certification.idCertification);
    const fixture = TestBed.createComponent(CertificationForm);
    fixture.detectChanges();

    expect(service.getById).toHaveBeenCalledWith(certification.idCertification);
    expect(fixture.componentInstance.recolteId).toBe(harvest.id);
    expect(fixture.componentInstance.hasSelectedHarvest()).toBe(true);
  });

  it('shows an explicit MS2 error and offers retry instead of showing an empty list', () => {
    service.getHarvests.mockReturnValue(
      throwError(() => ({ status: 503, error: { message: 'Le service MS2 est indisponible. Réessayez plus tard.' } }))
    );
    const fixture = TestBed.createComponent(CertificationForm);
    fixture.detectChanges();

    expect(fixture.componentInstance.availableHarvests()).toEqual([]);
    expect(fixture.componentInstance.harvestsError()).toContain('MS2 est indisponible');
    expect(fixture.nativeElement.textContent).toContain('Réessayer');
  });

  it('keeps an existing document on edit unless a replacement is selected', () => {
    routeId = String(certification.idCertification);
    const fixture = TestBed.createComponent(CertificationForm);
    fixture.detectChanges();

    expect(fixture.componentInstance.documentNomOriginal).toBe('cert.pdf');
    expect(fixture.componentInstance.selectedDocument()).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Il sera conservé si aucun nouveau fichier n’est choisi');
  });

  it('rejects unsupported formats and oversized files in the browser', () => {
    const fixture = TestBed.createComponent(CertificationForm);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.selectDocument(new File(['<svg/>'], 'image.svg', { type: 'image/svg+xml' }));
    expect(component.documentError()).toContain('Format refusé');
    const oversized = new File([new Uint8Array(10 * 1024 * 1024 + 1)], 'big.pdf', { type: 'application/pdf' });
    component.selectDocument(oversized);
    expect(component.documentError()).toContain('10 Mo');
  });
});
