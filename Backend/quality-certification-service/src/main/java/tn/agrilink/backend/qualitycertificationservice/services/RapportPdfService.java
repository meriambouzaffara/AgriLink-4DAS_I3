package tn.agrilink.backend.qualitycertificationservice.services;


import lombok.AllArgsConstructor;

import org.springframework.stereotype.Service;

import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

@Service
@AllArgsConstructor
public class RapportPdfService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private final Path rapportStoragePath;

    public String genererPdf(
            String titre,
            List<String[]> donnees,
            String nomFichier) {
        return genererPdf(titre, donnees, nomFichier, LocalDateTime.now());
    }

    public String genererPdf(
            String titre,
            List<String[]> donnees,
            String nomFichier,
            LocalDateTime dateGeneration) {

        try {
            // Créer le dossier s'il n'existe pas
            Files.createDirectories(rapportStoragePath);

            // Chemin complet du fichier PDF
            Path fichier = rapportStoragePath.resolve(nomFichier);

            // Créer le document PDF en paysage A4 pour afficher lisiblement les UUID
            Document document = new Document(PageSize.A4.rotate(), 24, 24, 28, 28);

            PdfWriter.getInstance(
                    document,
                    new FileOutputStream(fichier.toFile())
            );

            document.open();

            Font titreFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font metaFont = FontFactory.getFont(FontFactory.HELVETICA, 10);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8);

            document.add(new Paragraph(titre, titreFont));
            document.add(new Paragraph(" "));
            LocalDateTime effectiveDate = dateGeneration != null ? dateGeneration : LocalDateTime.now();
            document.add(new Paragraph("Date de génération : " + effectiveDate.format(DATE_FORMATTER), metaFont));
            document.add(new Paragraph(" "));

            if (donnees != null && !donnees.isEmpty()) {
                int nombreColonnes = donnees.get(0).length;
                PdfPTable tableau = new PdfPTable(nombreColonnes);
                tableau.setWidthPercentage(100);

                for (String colonne : donnees.get(0)) {
                    PdfPCell headerCell = new PdfPCell(new Phrase(colonne == null ? "" : colonne, headerFont));
                    headerCell.setPadding(6f);
                    tableau.addCell(headerCell);
                }

                for (int i = 1; i < donnees.size(); i++) {
                    for (String valeur : donnees.get(i)) {
                        PdfPCell dataCell = new PdfPCell(new Phrase(valeur == null ? "" : valeur, cellFont));
                        dataCell.setPadding(5f);
                        tableau.addCell(dataCell);
                    }
                }

                document.add(tableau);
            }

            document.close();

            return fichier.toString();

        } catch (Exception e) {
            throw new RuntimeException(
                    "Erreur lors de la génération du PDF : " + e.getMessage(),
                    e
            );
        }
    }
}
