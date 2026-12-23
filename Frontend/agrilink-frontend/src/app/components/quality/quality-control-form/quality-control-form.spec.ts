import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { QualityControlForm } from './quality-control-form';
import { ControleQualiteService } from '../../../services/controle-qualite.service';
import { RecolteDisponibleDTO } from '../../../models/controle-qualite.model';

const harvest: RecolteDisponibleDTO = {
  id: '4fa456c2-88dd-4567-b128-82826fa68fab',
  produitId: 'fe1b1f3c-8aad-4766-a6c0-e8b6957decbf',
  agriculteurId: '475fda76-13c0-4954-8a87-6ce99907e08a',
  quantiteTotale: 125,
  quantiteDisponible: 125,
  dateRecolte: '2026-12-20',
  dateDisponibilite: '2026-12-20',
  description: 'Tomates',
  statut: 'DISPONIBLE'
};

describe('QualityControlForm', () => {
  let service: {
    getAvailableHarvests: ReturnType<typeof vi.fn>;
    getById: ReturnType<typeof vi.fn>;
    create: ReturnType<typeof vi.fn>;
    update: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    service = {
      getAvailableHarvests: vi.fn(() => of([harvest])),
      getById: vi.fn(),
      create: vi.fn(),
      update: vi.fn()
    };
    await TestBed.configureTestingModule({
      imports: [QualityControlForm],
      providers: [
        { provide: ControleQualiteService, useValue: service },
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => null } } } }
      ]
    }).compileComponents();
  });

  it('loads eligible harvests after the user selects a control type', () => {
    const fixture = TestBed.createComponent(QualityControlForm);
    fixture.detectChanges();
    const component = fixture.componentInstance;

    expect(service.getAvailableHarvests).not.toHaveBeenCalled();
    component.typeControle = 'STOCKAGE';
    component.onTypeControleChange();

    expect(service.getAvailableHarvests).toHaveBeenCalledWith('STOCKAGE');
    expect(component.availableHarvests()).toEqual([harvest]);
  });

  it('shows the empty state when MS6 returns no eligible harvests', () => {
    service.getAvailableHarvests.mockReturnValue(of([]));
    const fixture = TestBed.createComponent(QualityControlForm);
    fixture.detectChanges();
    fixture.componentInstance.typeControle = 'EXPEDITION';
    fixture.componentInstance.onTypeControleChange();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Aucune récolte n’est admissible pour cette étape');
  });

  it('shows the backend message when loading harvests fails', () => {
    service.getAvailableHarvests.mockReturnValue(
      throwError(() => ({ status: 503, error: { message: 'Le service MS2 est indisponible.' } }))
    );
    const fixture = TestBed.createComponent(QualityControlForm);
    fixture.detectChanges();
    fixture.componentInstance.typeControle = 'RECEPTION';
    fixture.componentInstance.onTypeControleChange();
    fixture.detectChanges();

    expect(fixture.componentInstance.harvestsError()).toBe('Le service MS2 est indisponible.');
    expect(fixture.nativeElement.textContent).toContain('Le service MS2 est indisponible.');
  });

  it('resolves the selected harvest and resets it when the type changes', () => {
    const fixture = TestBed.createComponent(QualityControlForm);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.typeControle = 'RECEPTION';
    component.onTypeControleChange();
    component.recolteId = harvest.id;

    expect(component.selectedHarvest()).toEqual(harvest);
    component.typeControle = 'STOCKAGE';
    component.onTypeControleChange();
    expect(component.recolteId).toBe('');
  });
});
