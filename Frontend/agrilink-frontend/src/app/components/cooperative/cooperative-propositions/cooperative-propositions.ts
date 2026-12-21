import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { CooperativeHeader } from '../cooperative-header/cooperative-header';
import { CooperativeService } from '../../../services/cooperative.service';
import { AuthService } from '../../../services/auth.service';

@Component({
  selector: 'app-cooperative-propositions',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, CooperativeHeader],
  templateUrl: './cooperative-propositions.html',
  styleUrl: './cooperative-propositions.css'
})
export class CooperativePropositions implements OnInit {
  coopService = inject(CooperativeService);
  authService = inject(AuthService);
  role = this.authService.currentRole;
  propositions = this.coopService.activePropositions;
  annonces = this.coopService.activeAnnonces;
  recoltes = this.coopService.recoltes;

  ngOnInit(): void {
    // Effacer les erreurs résiduelles d'autres pages
    this.coopService.apiError.set(null);
  }

  filterStatut = signal<string>('TOUTES');
  showProposalModal = signal<boolean>(false);
  showReceptionModal = signal<boolean>(false);
  selectedPropForReception: any = null;
  receptionQuantiteKg = signal<number>(0);
  uuidError = signal<string | null>(null);

  readonly uuidPattern = '[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}';

  newProp = {
    annonceId: 0,
    recolteId: '',
    quantiteProposee: 1000,
    commentaire: ''
  };

  get annoncesOuvertes() {
    return this.annonces().filter(a => a.statut === 'OUVERTE');
  }

  filteredPropositions() {
    const f = this.filterStatut();
    if (f === 'TOUTES') return this.propositions();
    return this.propositions().filter(p => p.statut === f);
  }

  openProposalModal() {
    const ouvertes = this.annoncesOuvertes;
    this.newProp.annonceId = ouvertes.length > 0 ? ouvertes[0].id! : 0;
    this.newProp.recolteId = '';
    this.newProp.quantiteProposee = 1000;
    this.newProp.commentaire = '';
    this.uuidError.set(null);
    this.coopService.apiError.set(null);
    this.coopService.loadRecoltes();
    this.showProposalModal.set(true);
  }

  closeProposalModal() {
    this.uuidError.set(null);
    this.showProposalModal.set(false);
  }

  submitNewProposal() {
    const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (!uuidRegex.test(this.newProp.recolteId.trim())) {
      this.uuidError.set('La reference recolte doit etre un UUID valide (ex: 018f3c2a-8f5b-7a13-8b12-9b1d8a7f0301).');
      return;
    }
    if (!this.newProp.annonceId || this.newProp.annonceId === 0) {
      this.uuidError.set('Selectionnez une campagne ouverte.');
      return;
    }
    this.uuidError.set(null);
    this.coopService.submitProposition({
      annonceId: Number(this.newProp.annonceId),
      recolteId: this.newProp.recolteId.trim(),
      quantiteProposee: this.newProp.quantiteProposee,
      commentaire: this.newProp.commentaire
    });
    this.closeProposalModal();
  }

  accepter(prop: any) {
    const qte = prompt(
      `Quantite a accepter pour l'agriculteur #${prop.agriculteurId} (Kg) :\nPropose : ${prop.quantiteProposee} Kg`,
      String(prop.quantiteProposee)
    );
    if (qte !== null && !isNaN(Number(qte)) && Number(qte) > 0) {
      this.coopService.traiterDecision(prop.id, 'ACCEPTEE', Number(qte));
    }
  }

  refuser(id: number) {
    if (confirm('Voulez-vous refuser cette proposition ?')) {
      this.coopService.traiterDecision(id, 'REFUSEE');
    }
  }

  openReceptionModal(prop: any) {
    this.selectedPropForReception = prop;
    this.receptionQuantiteKg.set(prop.quantiteAcceptee || prop.quantiteProposee);
    this.coopService.apiError.set(null);
    this.showReceptionModal.set(true);
  }

  closeReceptionModal() {
    this.showReceptionModal.set(false);
    this.selectedPropForReception = null;
  }

  enregistrerPesee() {
    if (!this.selectedPropForReception) return;
    const qte = Number(this.receptionQuantiteKg());
    if (qte <= 0) {
      this.coopService.apiError.set('La quantite recue doit etre superieure a zero.');
      return;
    }
    this.coopService.enregistrerReception(this.selectedPropForReception.id, qte);
    this.closeReceptionModal();
  }
}
