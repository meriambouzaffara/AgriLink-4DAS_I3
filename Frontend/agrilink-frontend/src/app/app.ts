import { Component, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { Navbar } from './components/navbar/navbar';
import { Footer } from './components/footer/footer';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, Navbar, Footer],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  private readonly router = inject(Router);
  protected readonly title = signal('agrilink-frontend');
  protected readonly isAuthPage = signal(false);

  constructor() {
    this.updateAuthFlag(this.router.url);
    this.router.events
      .pipe(filter((event): event is NavigationEnd => event instanceof NavigationEnd))
      .subscribe((event) => this.updateAuthFlag(event.urlAfterRedirects || event.url));
  }

  private updateAuthFlag(url: string): void {
    const clean = url.split('?')[0].split('#')[0];
    this.isAuthPage.set(clean === '/login' || clean === '/register');
  }
}
