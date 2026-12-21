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
import com.agrilink.cooperative.exception.ForbiddenException;
import com.agrilink.cooperative.exception.RemoteServiceUnavailableException;
import feign.Request;
import feign.RetryableException;
import feign.Request;
import feign.codec.DecodeException;
import com.agrilink.cooperative.service.AnnonceCollecteService;
import com.agrilink.cooperative.service.BesoinClientService;
import com.agrilink.cooperative.service.PropositionRecolteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        BesoinClientController.class,
        AnnonceCollecteController.class,
        PropositionRecolteController.class
})
@Import(GlobalExceptionHandler.class)
@AutoConfigureMockMvc(addFilters = false)
class CooperativeManagementServiceApplicationTests {

    private static final UUID PRODUCT_ID = UUID.fromString("018f3c2a-8f5b-7a13-8b12-9b1d8a7f0301");
    private static final UUID HARVEST_ID = UUID.fromString("018f3c2a-8f5b-7a13-8b12-9b1d8a7f0302");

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
                .productId(PRODUCT_ID)
                .quantiteDemandee(new BigDecimal("100.00"))
                .dateSouhaitee(LocalDate.now().plusDays(10))
                .statut(StatutBesoin.EN_ATTENTE)
                .build();

        when(besoinClientService.createBesoin(any())).thenReturn(response);
        when(besoinClientService.getBesoinById(1L)).thenReturn(response);

        mvc.perform(post("/api/ms5/besoins").contentType(MediaType.APPLICATION_JSON).content("""
                        {"clientId":101,"productId":"%s","quantiteDemandee":100.0,"dateSouhaitee":"%s","description":"Besoin"}
                        """.formatted(PRODUCT_ID, futureDate(10))))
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
                .recolteId(HARVEST_ID)
                .quantiteProposee(new BigDecimal("40.00"))
                .statut(StatutProposition.EN_ATTENTE)
                .build();

        when(annonceCollecteService.getAnnonceById(1L)).thenReturn(annonce);
        when(propositionRecolteService.createProposition(any(), any())).thenReturn(proposition);
        when(propositionRecolteService.getAllPropositions(1L, null, null)).thenReturn(List.of(proposition));
        doNothing().when(annonceCollecteService).deleteAnnonce(1L);

        mvc.perform(post("/api/ms5/annonces-collecte/1/propositions").contentType(MediaType.APPLICATION_JSON).content("""
                        {"agriculteurId":12,"recolteId":"%s","quantiteProposee":40.0,"commentaire":"Bonne qualite"}
                        """.formatted(HARVEST_ID)))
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

        when(besoinClientService.createBesoin(any()))
                .thenThrow(new RetryableException(
                        503,
                        "MS2 indisponible",
                        Request.HttpMethod.GET,
                        (java.util.Date) null,
                        Request.create(Request.HttpMethod.GET, "/api/ms2/products/" + PRODUCT_ID,
                                java.util.Map.of(), null, java.nio.charset.StandardCharsets.UTF_8, null)));
        mvc.perform(post("/api/ms5/besoins").contentType(MediaType.APPLICATION_JSON).content("""
                        {"clientId":101,"productId":"%s","quantiteDemandee":100.0,"dateSouhaitee":"%s"}
                        """.formatted(PRODUCT_ID, futureDate(10))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Service Unavailable"));

        Request dummyReq = Request.create(Request.HttpMethod.GET, "/api/ms2/products/" + PRODUCT_ID,
                java.util.Map.of(), null, java.nio.charset.StandardCharsets.UTF_8, null);
        org.mockito.Mockito.doThrow(new DecodeException(502, "JSON invalide", dummyReq))
                .when(besoinClientService).createBesoin(any());
        mvc.perform(post("/api/ms5/besoins").contentType(MediaType.APPLICATION_JSON).content("""
                        {"clientId":101,"productId":"%s","quantiteDemandee":100.0,"dateSouhaitee":"%s"}
                        """.formatted(PRODUCT_ID, futureDate(10))))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.title").value("Bad Gateway"));
    }

    @Test
    void mapsAuthorizationAndRemoteAvailabilityErrorsToCorrectHttpStatuses() throws Exception {
        when(besoinClientService.createBesoin(any()))
                .thenThrow(new ForbiddenException("Role CLIENT requis."));
        mvc.perform(post("/api/ms5/besoins").contentType(MediaType.APPLICATION_JSON).content("""
                        {"productId":"%s","quantiteDemandee":10,"dateSouhaitee":"%s"}
                        """.formatted(PRODUCT_ID, futureDate(10))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));

        reset(besoinClientService);
        when(besoinClientService.createBesoin(any()))
                .thenThrow(new RemoteServiceUnavailableException("MS1 indisponible.", new RuntimeException()));
        mvc.perform(post("/api/ms5/besoins").contentType(MediaType.APPLICATION_JSON).content("""
                        {"productId":"%s","quantiteDemandee":10,"dateSouhaitee":"%s"}
                        """.formatted(PRODUCT_ID, futureDate(10))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Service Unavailable"));
    }
}
