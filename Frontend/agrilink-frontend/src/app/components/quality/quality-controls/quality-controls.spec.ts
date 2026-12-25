import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { QualityControls } from './quality-controls';
import { ControleQualiteService } from '../../../services/controle-qualite.service';

describe('QualityControls', () => {
  beforeEach(async () => {
    const service = {
      getAll: vi.fn(() => of([])),
      getById: vi.fn(),
      cancel: vi.fn(),
      getHistory: vi.fn()
    };
    await TestBed.configureTestingModule({
      imports: [QualityControls],
      providers: [
        { provide: ControleQualiteService, useValue: service },
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => null } } } }
      ]
    }).compileComponents();
  });

  it('does not expose a separate finalization action in the list or details', () => {
    const fixture = TestBed.createComponent(QualityControls);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).not.toContain('Finaliser');
    expect(fixture.nativeElement.querySelector('[title="Finaliser le contrôle"]')).toBeNull();
  });
});
