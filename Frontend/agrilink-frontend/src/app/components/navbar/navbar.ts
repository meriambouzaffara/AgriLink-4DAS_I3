import { Component, HostListener, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router, NavigationEnd } from '@angular/router';
import { filter } from 'rxjs';
import { CartService } from '../../services/cart.service';
import { AuthService } from '../../services/auth.service';
import { UserRole } from '../../models/user.model';

interface NavLinkItem {
  label: string;
  href: string;
  isFarmer?: boolean;
  isCoop?: boolean;
  isAdmin?: boolean;
  roles?: UserRole[];
}

@Component({
  selector: 'app-navbar',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './navbar.html',
  styleUrl: './navbar.css'
})
export class Navbar {
  private router = inject(Router);
  readonly cart = inject(CartService);
  readonly auth = inject(AuthService);

  isScrolled = signal(false);
  mobileMenuOpen = signal(false);
  userMenuOpen = signal(false);
  isHomePage = signal(true);

  navLinks: NavLinkItem[] = [
    { label: 'Accueil', href: '/' },
    { label: 'Marketplace', href: '/marketplace' },
    { label: 'Espace Agriculteur', href: '/espace-agriculteur', isFarmer: true, isCoop: false },
    { label: 'Espace Coopérative', href: '/espace-cooperative', isFarmer: false, isCoop: true },
    { label: 'Offres Producteurs', href: '/product/orange-maltaise-succulente', isFarmer: false, isCoop: false },
    { label: 'Mes livraisons', href: '/espace-transporteur', roles: ['TRANSPORTEUR'] },
    { label: 'Suivi de livraison', href: '/suivi-livraison', roles: ['CLIENT'] },
    { label: 'Admin', href: '/admin/users', isFarmer: false, isCoop: false, isAdmin: true },
    { label: 'Gestion des livraisons', href: '/admin/deliveries', roles: ['ADMIN'] },
    { label: 'Qualité & Certifications', href: '/espace-qualite', isFarmer: false, isCoop: false },
  ];

  constructor() {
    this.router.events
      .pipe(filter(event => event instanceof NavigationEnd))
      .subscribe((event: any) => {
        const url = event.urlAfterRedirects || event.url;
        this.isHomePage.set(url === '/' || url === '');
        this.mobileMenuOpen.set(false);
        this.userMenuOpen.set(false);
      });
  }

  @HostListener('window:scroll')
  onScroll() {
    this.isScrolled.set(window.scrollY > 40);
  }

  toggleMobile() {
    this.mobileMenuOpen.update(v => !v);
  }

  toggleUserMenu() {
    this.userMenuOpen.update(v => !v);
  }

  getProfileRoute(): string {
    switch (this.auth.currentRole()) {
      case 'CLIENT':
        return '/profil/client';
      case 'AGRICULTEUR':
        return '/profil/agriculteur';
      case 'TRANSPORTEUR':
        return '/profil/transporteur';
      case 'RESPONSABLE_COOPERATIVE':
        return '/profil/responsable-cooperative';
      case 'RESPONSABLE_QUALITE':
        return '/profil/responsable-qualite';
      default:
        return '/profil';
    }
  }

  logout() {
    this.userMenuOpen.set(false);
    this.auth.logout(true);
  }
}
