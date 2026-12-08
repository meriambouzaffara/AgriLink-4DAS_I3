import { Injectable, signal } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';

import {
  GenererRapportDTO,
  RapportDTO,
  TypeRapport
} from '../models/rapport.model';

interface StoredRapport extends RapportDTO {
  itemIds: number[];
}

const INITIAL_REPORTS: StoredRapport[] = [
  {
    idRapport: 1,
    typeRapport: 'CONTROLE_QUALITE',
    dateGeneration: '2026-12-02T15:30:00',
    urlRapport: '/rapports/rapport-controles-1.pdf',
    idResponsable: 101,
    itemIds: [1, 3]
  },
  {
    idRapport: 2,
    typeRapport: 'CERTIFICATION',
    dateGeneration: '2026-12-03T10:15:00',
    urlRapport: '/rapports/rapport-certifications-2.pdf',
    idResponsable: 102,
    itemIds: [1, 2]
  }
];

@Injectable({
  providedIn: 'root'
})
export class RapportService {
  private readonly store = signal<StoredRapport[]>(INITIAL_REPORTS);
  private nextId = 3;

  // Générer un rapport de contrôles qualité
  generateControlReport(dto: GenererRapportDTO): Observable<RapportDTO> {
    return this.createReport('CONTROLE_QUALITE', dto);
  }

  // Générer un rapport de certifications
  generateCertificationReport(dto: GenererRapportDTO): Observable<RapportDTO> {
    return this.createReport('CERTIFICATION', dto);
  }

  // Consulter tous les rapports
  getAll(): Observable<RapportDTO[]> {
    return of(this.store().map(({ itemIds: _ids, ...report }) => report));
  }

  // Consulter un rapport par ID
  getById(id: number): Observable<RapportDTO> {
    const found = this.store().find(r => r.idRapport === id);
    if (!found) {
      return throwError(() => ({
        error: { message: `Rapport #${id} introuvable.` }
      }));
    }
    const { itemIds: _ids, ...report } = found;
    return of(report);
  }

  // Consulter les rapports d'un responsable
  getByResponsible(idResponsable: number): Observable<RapportDTO[]> {
    return of(
      this.store()
        .filter(r => r.idResponsable === idResponsable)
        .map(({ itemIds: _ids, ...report }) => report)
    );
  }

  // Télécharger le fichier PDF (généré localement en mode statique)
  downloadPdf(id: number): Observable<Blob> {
    const found = this.store().find(r => r.idRapport === id);
    if (!found) {
      return throwError(() => ({
        error: { message: `Rapport #${id} introuvable.` }
      }));
    }

    const lines = [
      'AGRILINK - RAPPORT QUALITE & CERTIFICATION (MS6)',
      `Rapport #${found.idRapport}`,
      `Type : ${found.typeRapport === 'CONTROLE_QUALITE' ? 'Controles qualite' : 'Certifications'}`,
      `Date de generation : ${found.dateGeneration}`,
      `Responsable ID : #${found.idResponsable}`,
      `Elements inclus (IDs) : ${found.itemIds.length > 0 ? found.itemIds.join(', ') : 'Aucun'}`
    ];

    const pdfBytes = this.buildSimplePdf(lines);
    return of(new Blob([pdfBytes], { type: 'application/pdf' }));
  }

  private createReport(
    typeRapport: TypeRapport,
    dto: GenererRapportDTO
  ): Observable<RapportDTO> {
    const id = this.nextId++;
    const prefix =
      typeRapport === 'CONTROLE_QUALITE'
        ? 'rapport-controles'
        : 'rapport-certifications';

    const created: StoredRapport = {
      idRapport: id,
      typeRapport,
      dateGeneration: new Date().toISOString().slice(0, 19),
      urlRapport: `/rapports/${prefix}-${id}.pdf`,
      idResponsable: dto.idResponsable,
      itemIds: [...dto.ids]
    };

    this.store.update(list => [created, ...list]);
    const { itemIds: _ids, ...publicReport } = created;
    return of(publicReport);
  }

  private buildSimplePdf(lines: string[]): ArrayBuffer {
    const escapePdfText = (text: string) =>
      text.replace(/\\/g, '\\\\').replace(/\(/g, '\\(').replace(/\)/g, '\\)');

    const contentLines = [
      'BT',
      '/F1 14 Tf',
      '50 770 Td',
      `(${escapePdfText(lines[0])}) Tj`,
      '/F1 11 Tf',
      ...lines.slice(1).map(line => `0 -24 Td (${escapePdfText(line)}) Tj`),
      'ET'
    ].join('\n');

    const objects = [
      '1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n',
      '2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n',
      '3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n',
      `4 0 obj << /Length ${contentLines.length} >> stream\n${contentLines}\nendstream\nendobj\n`,
      '5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n'
    ];

    let pdf = '%PDF-1.4\n';
    const offsets: number[] = [0];
    for (const obj of objects) {
      offsets.push(pdf.length);
      pdf += obj;
    }

    const xrefOffset = pdf.length;
    pdf += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`;
    for (let i = 1; i < offsets.length; i++) {
      pdf += `${String(offsets[i]).padStart(10, '0')} 00000 n \n`;
    }
    pdf += `trailer << /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xrefOffset}\n%%EOF`;

    const bytes = new Uint8Array(pdf.length);
    for (let i = 0; i < pdf.length; i++) {
      bytes[i] = pdf.charCodeAt(i) & 0xff;
    }
    return bytes.buffer;
  }
}
