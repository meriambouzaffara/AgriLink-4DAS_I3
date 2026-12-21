import { Component, input, inject, computed } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { CooperativeService } from '../../../services/cooperative.service';
import { AuthService } from '../../../services/auth.service';

@Component({
  selector: 'app-cooperative-header',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './cooperative-header.html',
  styleUrl: './cooperative-header.css'
})
export class CooperativeHeader {
  pageTitle = input<string>('ESPACE COOPÉRATIVE');
  currentPage = input<string>("Vue d'Ensemble");

  coopService  = inject(CooperativeService);
  authService  = inject(AuthService);
  role         = this.authService.currentRole;
  stats        = this.coopService.kpiStats;

  // Infos dynamiques depuis la session du user connecté
  responsableNom = computed(() => {
    const s = this.authService.session();
    return s?.fullName || s?.username || 'Responsable Coopérative';
  });

  changeCooperative(id: any): void {
    this.coopService.setCooperative(Number(id));
  }
}
