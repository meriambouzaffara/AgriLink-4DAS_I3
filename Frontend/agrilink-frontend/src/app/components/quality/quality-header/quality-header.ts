import { Component, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';

@Component({
  selector: 'app-quality-header',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './quality-header.html',
  styleUrl: './quality-header.css'
})
export class QualityHeader {
  pageTitle = input<string>('QUALITÉ & CERTIFICATION AGRICOLE');
  currentPage = input<string>('Tableau de bord');
  controlsCount = input<number | null>(null);
  certificationsCount = input<number | null>(null);
  reportsCount = input<number | null>(null);
  trackedCount = input<number | null>(null);
}
