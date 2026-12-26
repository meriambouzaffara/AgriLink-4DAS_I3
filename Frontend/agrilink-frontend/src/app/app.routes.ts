import { Routes } from '@angular/router';
import { Cart } from './components/orders/cart/cart';
import { OrderHistory } from './components/orders/order-history';
import { OrderDetails } from './components/orders/order-details';
import { Home } from './components/home/home';
import { Marketplace } from './components/marketplace/marketplace';
import { ProductDetails } from './components/product-details/product-details';
import { FarmerOverview } from './components/farmer/farmer-overview/farmer-overview';
import { FarmerOffers } from './components/farmer/farmer-offers/farmer-offers';
import { FarmerHarvests } from './components/farmer/farmer-harvests/farmer-harvests';
import { FarmerCreateProduct } from './components/farmer/farmer-create-product/farmer-create-product';
import { CooperativeOverview } from './components/cooperative/cooperative-overview/cooperative-overview';
import { CooperativeAnnonces } from './components/cooperative/cooperative-annonces/cooperative-annonces';
import { CooperativeBesoins } from './components/cooperative/cooperative-besoins/cooperative-besoins';
import { CooperativePropositions } from './components/cooperative/cooperative-propositions/cooperative-propositions';
import { QualityDashboard } from './components/quality/quality-dashboard/quality-dashboard';
import { QualityControls } from './components/quality/quality-controls/quality-controls';
import { QualityControlForm } from './components/quality/quality-control-form/quality-control-form';
import { Certifications } from './components/quality/certifications/certifications';
import { CertificationForm } from './components/quality/certification-form/certification-form';
import { QualityReports } from './components/quality/quality-reports/quality-reports';
import { QualityHarvestTracking } from './components/quality/quality-harvest-tracking/quality-harvest-tracking';
import { TransporterDashboard } from './pages/delivery/transporter/transporter-dashboard';
import { ClientDeliveryTracking } from './pages/delivery/client/client-delivery-tracking';
import { AdminDeliveryManagement } from './pages/delivery/admin/admin-delivery-management';
import { authGuard } from './guards/auth.guard';
import { roleGuard } from './guards/role.guard';

export const routes: Routes = [
  { path: '', component: Home },
  { path: 'marketplace', component: Marketplace },
  { path: 'panier', component: Cart },
  { path: 'commandes', component: OrderHistory },
  { path: 'commandes/:id', component: OrderDetails },
  { path: 'reclamations', loadComponent: () => import('./components/complaints/complaints').then(m => m.Complaints) },
  { path: 'shop', redirectTo: 'marketplace', pathMatch: 'full' },
  { path: 'product/:id', component: ProductDetails },
  { path: 'product', redirectTo: 'marketplace', pathMatch: 'full' },
  
  // Dedicated Farmer Pages (Split components - AGRICULTEUR role required)
  {
    path: 'espace-agriculteur',
    component: FarmerOverview,
    canActivate: [roleGuard],
    data: { roles: ['AGRICULTEUR'], redirectToLoginOnForbidden: true },
  },
  {
    path: 'espace-agriculteur/offres',
    component: FarmerOffers,
    canActivate: [roleGuard],
    data: { roles: ['AGRICULTEUR'], redirectToLoginOnForbidden: true },
  },
  {
    path: 'espace-agriculteur/recoltes',
    component: FarmerHarvests,
    canActivate: [roleGuard],
    data: { roles: ['AGRICULTEUR'], redirectToLoginOnForbidden: true },
  },
  {
    path: 'espace-agriculteur/nouveau-produit',
    component: FarmerCreateProduct,
    canActivate: [roleGuard],
    data: { roles: ['AGRICULTEUR'], redirectToLoginOnForbidden: true },
  },

  // MS5 - Espace Coopérative Pages
  { path: 'espace-cooperative', component: CooperativeOverview },
  { path: 'espace-cooperative/annonces', component: CooperativeAnnonces },
  { path: 'espace-cooperative/besoins', component: CooperativeBesoins },
  { path: 'espace-cooperative/propositions', component: CooperativePropositions },
  { path: 'espace-cooperative/nouveau-besoin', component: CooperativeBesoins },

  // Helpful Aliases & Redirects
  { path: 'cooperative', redirectTo: 'espace-cooperative', pathMatch: 'full' },
  { path: 'cooperative/collectes', redirectTo: 'espace-cooperative/annonces', pathMatch: 'full' },
  { path: 'cooperative/besoins', redirectTo: 'espace-cooperative/besoins', pathMatch: 'full' },
  { path: 'farmer-dashboard', redirectTo: 'espace-agriculteur', pathMatch: 'full' },
  { path: 'agriculteur', redirectTo: 'espace-agriculteur', pathMatch: 'full' },
  { path: 'agriculteur/offres', redirectTo: 'espace-agriculteur/offres', pathMatch: 'full' },
  { path: 'agriculteur/recoltes', redirectTo: 'espace-agriculteur/recoltes', pathMatch: 'full' },
  

  //MS6:controle des qualités 
  { path: 'espace-qualite', component: QualityDashboard, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },
  { path: 'espace-qualite/suivis-recoltes', component: QualityHarvestTracking, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },
  { path: 'espace-qualite/controles/nouveau', component: QualityControlForm, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },
  { path: 'espace-qualite/controles/:id/modifier', component: QualityControlForm, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },
  { path: 'espace-qualite/controles', component: QualityControls, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },
  { path: 'espace-qualite/certifications/nouvelle', component: CertificationForm, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },
  { path: 'espace-qualite/certifications/:id/modifier', component: CertificationForm, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },
  { path: 'espace-qualite/certifications', component: Certifications, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },
  { path: 'espace-qualite/rapports', component: QualityReports, canActivate: [roleGuard], data: { roles: ['RESPONSABLE_QUALITE'] } },

  // MS1 - User Management (Authentication, Profiles, Admin)
  {
    path: 'login',
    loadComponent: () => import('./components/ms1/login/login').then((m) => m.Login)
  },
  {
    path: 'register',
    loadComponent: () => import('./components/ms1/register/register').then((m) => m.Register)
  },
  {
    path: 'profil',
    loadComponent: () => import('./components/ms1/profile/profile').then((m) => m.UserProfile),
    canActivate: [authGuard]
  },
  {
    path: 'profil/client',
    loadComponent: () => import('./components/ms1/profile/profile').then((m) => m.UserProfile),
    canActivate: [roleGuard],
    data: { roles: ['CLIENT'], profileRole: 'CLIENT' }
  },
  {
    path: 'profil/agriculteur',
    loadComponent: () => import('./components/ms1/profile/profile').then((m) => m.UserProfile),
    canActivate: [roleGuard],
    data: { roles: ['AGRICULTEUR'], profileRole: 'AGRICULTEUR' }
  },
  {
    path: 'profil/transporteur',
    loadComponent: () => import('./components/ms1/profile/profile').then((m) => m.UserProfile),
    canActivate: [roleGuard],
    data: { roles: ['TRANSPORTEUR'], profileRole: 'TRANSPORTEUR' }
  },
  {
    path: 'profil/responsable-cooperative',
    loadComponent: () => import('./components/ms1/profile/profile').then((m) => m.UserProfile),
    canActivate: [roleGuard],
    data: { roles: ['RESPONSABLE_COOPERATIVE'], profileRole: 'RESPONSABLE_COOPERATIVE' }
  },
  {
    path: 'profil/responsable-qualite',
    loadComponent: () => import('./components/ms1/profile/profile').then((m) => m.UserProfile),
    canActivate: [roleGuard],
    data: { roles: ['RESPONSABLE_QUALITE'], profileRole: 'RESPONSABLE_QUALITE' }
  },
  {
    path: 'admin/users',
    loadComponent: () => import('./components/ms1/admin-dashboard/admin-dashboard').then((m) => m.AdminDashboard),
    canActivate: [roleGuard],
    data: { roles: ['ADMIN'], redirectToLoginOnForbidden: true }
  },
  // MS4 - Delivery Management (Transporteur, Client, Admin)
  {
    path: 'espace-transporteur',
    component: TransporterDashboard,
    canActivate: [authGuard, roleGuard],
    data: { roles: ['TRANSPORTEUR'], redirectToLoginOnForbidden: true }
  },
  {
    path: 'suivi-livraison',
    component: ClientDeliveryTracking,
    canActivate: [authGuard, roleGuard],
    data: { roles: ['CLIENT'], redirectToLoginOnForbidden: true }
  },
  {
    path: 'admin/deliveries',
    component: AdminDeliveryManagement,
    canActivate: [authGuard, roleGuard],
    data: { roles: ['ADMIN'], redirectToLoginOnForbidden: true }
  },
  { path: '**', redirectTo: '' }
];
