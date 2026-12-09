package com.agrilink.cooperative;

import com.agrilink.cooperative.controller.AnnonceCollecteController;
import com.agrilink.cooperative.controller.BesoinClientController;
import com.agrilink.cooperative.controller.PropositionRecolteController;
import com.agrilink.cooperative.dto.AnnonceCollecteResponse;
import com.agrilink.cooperative.dto.BesoinClientResponse;
import com.agrilink.cooperative.dto.PropositionRecolteResponse;
import com.agrilink.cooperative.entity.StatutAnnonce;
import com.agrilink.cooperative.entity.StatutBesoin;
import com.agrilink.cooperative.entity.StatutProposition;
import com.agrilink.cooperative.exception.BusinessException;
import com.agrilink.cooperative.exception.GlobalExceptionHandler;
import com.agrilink.cooperative.exception.ResourceNotFoundException;
import com.agrilink.cooperative.service.AnnonceCollecteService;
import com.agrilink.cooperative.service.BesoinClientService;
import com.agrilink.cooperative.service.PropositionRecolteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        BesoinClientController.class,
        AnnonceCollecteController.class,
        PropositionRecolteController.class
})
@Import(GlobalExceptionHandler.class)
class CooperativeManagementServiceApplicationTests {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private BesoinClientService besoinClientService;

    @MockBean
    private AnnonceCollecteService annonceCollecteService;

    @MockBean
    private PropositionRecolteService propositionRecolteService;

    private String futureDate(int days) {
        return LocalDate.now().plusDays(days).toString();
    }

    @Test
    void createAndGetBesoinReturns201WithLocation() throws Exception {
        BesoinClientResponse response = BesoinClientResponse.builder()
                .id(1L)
                .clientId(101L)
                .productId(202L)
                .quantiteDemandee(new BigDecimal("100.00"))
                .dateSouhaitee(LocalDate.now().plusDays(10))
                .statut(StatutBesoin.EN_ATTENTE)
                .build();

        when(besoinClientService.createBesoin(any())).thenReturn(response);
        when(besoinClientService.getBesoinById(1L)).thenReturn(response);

        mvc.perform(post("/api/ms5/besoins").contentType(MediaType.APPLICATION_JSON).content("""
                        {"clientId":101,"productId":202,"quantiteDemandee":100.0,"dateSouhaitee":"%s","description":"Besoin"}
                        """.formatted(futureDate(10))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/ms5/besoins/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"));

        mvc.perform(get("/api/ms5/besoins/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(101));
    }

    @Test
    void annonceAndPropositionEndpointsWork() throws Exception {
        AnnonceCollecteResponse annonce = AnnonceCollecteResponse.builder()
                .id(1L)
                .besoinId(1L)
                .responsableId(501L)
                .quantiteObjectif(new BigDecimal("100.00"))
                .quantiteAcceptee(BigDecimal.ZERO)
                .dateLimite(LocalDate.now().plusDays(5))
                .statut(StatutAnnonce.OUVERTE)
                .build();

        PropositionRecolteResponse proposition = PropositionRecolteResponse.builder()
                .id(10L)
                .annonceId(1L)
                .agriculteurId(12L)
                .recolteId(301L)
                .quantiteProposee(new BigDecimal("40.00"))
                .statut(StatutProposition.EN_ATTENTE)
                .build();

        when(annonceCollecteService.getAnnonceById(1L)).thenReturn(annonce);
        when(propositionRecolteService.createProposition(any(), any())).thenReturn(proposition);
        when(propositionRecolteService.getAllPropositions(1L, null, null)).thenReturn(List.of(proposition));
        doNothing().when(annonceCollecteService).deleteAnnonce(1L);

        mvc.perform(post("/api/ms5/annonces-collecte/1/propositions").contentType(MediaType.APPLICATION_JSON).content("""
                        {"agriculteurId":12,"recolteId":301,"quantiteProposee":40.0,"commentaire":"Bonne qualite"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/ms5/propositions/10"))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"));

        mvc.perform(get("/api/ms5/annonces-collecte/1/propositions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mvc.perform(delete("/api/ms5/annonces-collecte/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void validationNotFoundAndConflictReturnProblemDetail() throws Exception {
        mvc.perform(post("/api/ms5/besoins").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.productId").exists())
                .andExpect(jsonPath("$.errors.quantiteDemandee").exists());

        mvc.perform(post("/api/ms5/besoins").contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));

        when(besoinClientService.getBesoinById(999L))
                .thenThrow(new ResourceNotFoundException("Besoin client", 999L));
        mvc.perform(get("/api/ms5/besoins/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));

        when(annonceCollecteService.createAnnonce(any()))
                .thenThrow(new BusinessException("Ce besoin client est déjà pris en charge."));
        mvc.perform(post("/api/ms5/annonces-collecte").contentType(MediaType.APPLICATION_JSON).content("""
                        {"besoinId":1,"responsableId":10,"quantiteObjectif":50,"dateLimite":"%s"}
                        """.formatted(futureDate(5))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"));
    }
}
