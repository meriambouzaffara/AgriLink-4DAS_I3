import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { CooperativeHeader } from '../cooperative-header/cooperative-header';
import { CooperativeService } from '../../../services/cooperative.service';
import { AuthService } from '../../../services/auth.service';
import { StatutBesoin } from '../../../models/cooperative.model';

@Component({
  selector: 'app-cooperative-besoins',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, CooperativeHeader],
  templateUrl: './cooperative-besoins.html',
  styleUrl: './cooperative-besoins.css'
})
export class CooperativeBesoins implements OnInit {
  coopService = inject(CooperativeService);
  authService = inject(AuthService);
  role = this.authService.currentRole;
  besoins = this.coopService.besoins;
  produits = this.coopService.produits;

  filterStatut = signal<string>('TOUS');
  showCreateModal = signal<boolean>(false);

  newBesoin = {
    productId: '',
    quantiteDemandee: 100,
    dateSouhaitee: '',
    description: ''
  };

  ngOnInit(): void {
    this.coopService.loadProduits();
    // Pré-remplir la date min = aujourd'hui + 7 jours
    const d = new Date();
    d.setDate(d.getDate() + 7);
    this.newBesoin.dateSouhaitee = d.toISOString().split('T')[0];
  }

  filteredBesoins() {
    const f = this.filterStatut();
    if (f === 'TOUS') return this.besoins();
    return this.besoins().filter(b => b.statut === f);
  }

  get selectedProduitNom(): string {
    const p = this.produits().find(p => p.id === this.newBesoin.productId);
    return p ? `${p.designation} (${p.categorie})` : '';
  }

  openCreateModal() {
    this.coopService.loadProduits();
    this.showCreateModal.set(true);
  }

  closeCreateModal() {
    this.showCreateModal.set(false);
    this.newBesoin = {
      productId: '',
      quantiteDemandee: 100,
      dateSouhaitee: new Date(Date.now() + 7 * 86400000).toISOString().split('T')[0],
      description: ''
    };
  }

  submitNewBesoin() {
    if (!this.newBesoin.productId) return;
    this.coopService.createBesoin({
      productId: this.newBesoin.productId,
      quantiteDemandee: this.newBesoin.quantiteDemandee,
      dateSouhaitee: this.newBesoin.dateSouhaitee,
      description: this.newBesoin.description
    });
    this.closeCreateModal();
  }

  lancerCollecte(besoin: any) {
    this.coopService.createAnnonce({
      besoinId: besoin.id,
      quantiteObjectif: besoin.quantiteDemandee,
      dateLimite: besoin.dateSouhaitee,
      description: `Collecte groupée pour ${besoin.productNom}`,
      besoinInfo: {
        produitNom: besoin.productNom,
        clientNom: besoin.clientNom,
        quantiteInitiale: besoin.quantiteDemandee
      }
    });
  }

  annuler(id: number) {
    if (confirm('Voulez-vous vraiment annuler ce besoin client ?')) {
      this.coopService.annulerBesoin(id);
    }
  }
}
