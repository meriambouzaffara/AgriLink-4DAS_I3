package com.agrilink.cooperative;

import com.agrilink.cooperative.dto.BesoinClientRequest;
import com.agrilink.cooperative.dto.PropositionRecolteRequest;
import com.agrilink.cooperative.dto.ReceptionRecolteRequest;
import com.agrilink.cooperative.dto.TraiterPropositionRequest;
import com.agrilink.cooperative.dto.external.ReservationQuantiteResponse;
import com.agrilink.cooperative.dto.external.RecolteRemoteDto;
import com.agrilink.cooperative.dto.external.UserRemoteDto;
import com.agrilink.cooperative.entity.*;
import com.agrilink.cooperative.exception.BusinessException;
import com.agrilink.cooperative.exception.ForbiddenException;
import com.agrilink.cooperative.mapper.BesoinClientMapper;
import com.agrilink.cooperative.mapper.PropositionRecolteMapper;
import com.agrilink.cooperative.openfeign.AgriculturalManagementClient;
import com.agrilink.cooperative.producer.CooperativeEventProducer;
import com.agrilink.cooperative.repository.AnnonceCollecteRepository;
import com.agrilink.cooperative.repository.BesoinClientRepository;
import com.agrilink.cooperative.repository.OutboxEventRepository;
import com.agrilink.cooperative.repository.PropositionRecolteRepository;
import com.agrilink.cooperative.service.impl.PropositionRecolteServiceImpl;
import com.agrilink.cooperative.service.impl.BesoinClientServiceImpl;
import com.agrilink.cooperative.service.UserVerificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import feign.Request;
import feign.RetryableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CooperativeCommunicationTests {

    private static final UUID PRODUCT_ID = UUID.fromString("018f3c2a-8f5b-7a13-8b12-9b1d8a7f0301");
    private static final UUID HARVEST_ID = UUID.fromString("018f3c2a-8f5b-7a13-8b12-9b1d8a7f0302");
    private static final UUID FARMER_ID = UUID.fromString("018f3c2a-8f5b-7a13-8b12-9b1d8a7f0303");

    @Mock
    private AgriculturalManagementClient agriculturalManagementClient;
    @Mock
    private PropositionRecolteRepository propositionRepository;
    @Mock
    private AnnonceCollecteRepository annonceRepository;
    @Mock
    private BesoinClientRepository besoinRepository;
    @Mock
    private OutboxEventRepository outboxEventRepository;
    @Mock
    private UserVerificationService userVerificationService;

    private Request dummyRequest(String url) {
        return Request.create(Request.HttpMethod.POST, url, Map.of(), null, StandardCharsets.UTF_8, null);
    }

    private CooperativeEventProducer producer() {
        return new CooperativeEventProducer(
                outboxEventRepository, new ObjectMapper().registerModule(new JavaTimeModule()));
    }

    private PropositionRecolteServiceImpl service(CooperativeEventProducer producer) {
        lenient().when(userVerificationService.getVerifiedActiveUser("AGRICULTEUR"))
                .thenReturn(new UserRemoteDto(3L, FARMER_ID.toString(), "Test", "Farmer",
                        null, null, "AGRICULTEUR", "ACTIVE"));
        lenient().when(userVerificationService.getVerifiedActiveUser("RESPONSABLE_COOPERATIVE"))
                .thenReturn(new UserRemoteDto(2L, "responsable-keycloak-id", "Test", "Manager",
                        null, null, "RESPONSABLE_COOPERATIVE", "ACTIVE"));
        return new PropositionRecolteServiceImpl(
                propositionRepository, annonceRepository, besoinRepository,
                new PropositionRecolteMapper(), agriculturalManagementClient, producer,
                userVerificationService);
    }

    @Test
    void needUsesVerifiedMs1ClientIdInsteadOfRequestId() {
        when(userVerificationService.getVerifiedActiveUser("CLIENT"))
                .thenReturn(new UserRemoteDto(1L, "client-keycloak-id", "Test", "Client",
                        null, null, "CLIENT", "ACTIVE"));
        when(besoinRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        BesoinClientServiceImpl service = new BesoinClientServiceImpl(
                besoinRepository, new BesoinClientMapper(), agriculturalManagementClient,
                userVerificationService);
        BesoinClientRequest request = BesoinClientRequest.builder()
                .clientId(99999L)
                .productId(PRODUCT_ID)
                .quantiteDemandee(new BigDecimal("10.00"))
                .dateSouhaitee(java.time.LocalDate.now().plusDays(1))
                .build();

        service.createBesoin(request);

        ArgumentCaptor<BesoinClient> savedNeed = ArgumentCaptor.forClass(BesoinClient.class);
        verify(besoinRepository).save(savedNeed.capture());
        assertEquals(1L, savedNeed.getValue().getClientId());
    }

    @Test
    void proposalChecksHarvestAvailabilityAndProduct() {
        PropositionRecolteServiceImpl service = service(producer());
        BesoinClient besoin = BesoinClient.builder()
                .id(1L).clientId(1L).productId(PRODUCT_ID)
                .quantiteDemandee(new BigDecimal("40.00")).build();
        AnnonceCollecte annonce = AnnonceCollecte.builder()
                .id(1L).besoin(besoin).responsableId(2L)
                .quantiteObjectif(new BigDecimal("40.00"))
                .statut(StatutAnnonce.OUVERTE).build();
        when(annonceRepository.findById(1L)).thenReturn(Optional.of(annonce));
        when(propositionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        PropositionRecolteRequest request = PropositionRecolteRequest.builder()
                .agriculteurId(99999L).recolteId(HARVEST_ID)
                .quantiteProposee(new BigDecimal("40.00")).build();

        when(agriculturalManagementClient.getRecolteById(HARVEST_ID)).thenReturn(new RecolteRemoteDto(
                HARVEST_ID, PRODUCT_ID, FARMER_ID, 100.0, 40.0, "DISPONIBLE"));
        assertDoesNotThrow(() -> service.createProposition(1L, request));
        ArgumentCaptor<PropositionRecolte> savedProposal = ArgumentCaptor.forClass(PropositionRecolte.class);
        verify(propositionRepository).save(savedProposal.capture());
        assertEquals(3L, savedProposal.getValue().getAgriculteurId());

        when(agriculturalManagementClient.getRecolteById(HARVEST_ID)).thenReturn(new RecolteRemoteDto(
                HARVEST_ID, PRODUCT_ID, FARMER_ID, 100.0, 10.0, "DISPONIBLE"));
        assertThrows(BusinessException.class, () -> service.createProposition(1L, request));
    }

    @Test
    void proposalRejectsHarvestOwnedByAnotherKeycloakUser() {
        PropositionRecolteServiceImpl service = service(producer());
        BesoinClient besoin = BesoinClient.builder()
                .id(1L).clientId(1L).productId(PRODUCT_ID).build();
        AnnonceCollecte annonce = AnnonceCollecte.builder()
                .id(1L).besoin(besoin).responsableId(2L)
                .quantiteObjectif(new BigDecimal("40.00"))
                .statut(StatutAnnonce.OUVERTE).build();
        when(annonceRepository.findById(1L)).thenReturn(Optional.of(annonce));
        when(agriculturalManagementClient.getRecolteById(HARVEST_ID)).thenReturn(new RecolteRemoteDto(
                HARVEST_ID, PRODUCT_ID, UUID.fromString("018f3c2a-8f5b-7a13-8b12-9b1d8a7f0304"),
                100.0, 40.0, "DISPONIBLE"));
        PropositionRecolteRequest request = PropositionRecolteRequest.builder()
                .agriculteurId(3L).recolteId(HARVEST_ID)
                .quantiteProposee(new BigDecimal("10.00")).build();

        assertThrows(ForbiddenException.class, () -> service.createProposition(1L, request));
        verify(propositionRepository, never()).save(any());
    }

    @Test
    void reservationMustSucceedAndReceptionPublishesMessageToQueue() {
        PropositionRecolteServiceImpl service = service(producer());
        BesoinClient besoin = BesoinClient.builder()
                .id(1L).clientId(1L).productId(PRODUCT_ID)
                .quantiteDemandee(new BigDecimal("40.00"))
                .statut(StatutBesoin.EN_COLLECTE).build();
        AnnonceCollecte annonce = AnnonceCollecte.builder()
                .id(1L).besoin(besoin).responsableId(2L)
                .quantiteObjectif(new BigDecimal("40.00"))
                .statut(StatutAnnonce.OUVERTE).build();
        PropositionRecolte proposition = PropositionRecolte.builder()
                .id(5L).annonce(annonce).agriculteurId(3L).recolteId(HARVEST_ID)
                .quantiteProposee(new BigDecimal("40.00"))
                .statut(StatutProposition.EN_ATTENTE).build();
        when(propositionRepository.findById(5L)).thenReturn(Optional.of(proposition));

        when(agriculturalManagementClient.reserverQuantite(eq(HARVEST_ID), any()))
                .thenThrow(new RetryableException(503, "MS2 down", Request.HttpMethod.POST, (java.util.Date) null,
                        dummyRequest("/api/ms2/recoltes/" + HARVEST_ID + "/reserver")));
        TraiterPropositionRequest acceptRequest =
                new TraiterPropositionRequest(StatutProposition.ACCEPTEE, new BigDecimal("40.00"));
        assertThrows(RetryableException.class, () -> service.traiterDecision(5L, acceptRequest));
        verify(propositionRepository, never()).save(any());

        when(agriculturalManagementClient.reserverQuantite(eq(HARVEST_ID), any()))
                .thenReturn(new ReservationQuantiteResponse(true, HARVEST_ID, 0.0, "OK"));
        when(propositionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(propositionRepository.findByAnnonce_Id(1L)).thenReturn(List.of(proposition));
        assertEquals(StatutProposition.ACCEPTEE, service.traiterDecision(5L, acceptRequest).getStatut());

        service.enregistrerReception(5L, new ReceptionRecolteRequest(new BigDecimal("40.00")));

        ArgumentCaptor<OutboxEvent> outboxEvent = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxEvent.capture());
        assertTrue(outboxEvent.getValue().getPayload().contains(HARVEST_ID.toString()));
        assertTrue(outboxEvent.getValue().getPayload().contains("\"quantiteRecue\":40.00"));
        assertEquals(StatutBesoin.SATISFAIT, besoin.getStatut());
    }

    @Test
    void partialReceiptsCumulateAndCannotExceedAcceptedQuantity() {
        PropositionRecolteServiceImpl service = service(producer());
        BesoinClient besoin = BesoinClient.builder()
                .id(1L).clientId(1L).productId(PRODUCT_ID)
                .quantiteDemandee(new BigDecimal("40.00")).build();
        AnnonceCollecte annonce = AnnonceCollecte.builder()
                .id(1L).besoin(besoin).responsableId(2L)
                .quantiteObjectif(new BigDecimal("40.00"))
                .statut(StatutAnnonce.OUVERTE).build();
        PropositionRecolte proposition = PropositionRecolte.builder()
                .id(5L).annonce(annonce).agriculteurId(3L).recolteId(HARVEST_ID)
                .quantiteProposee(new BigDecimal("40.00"))
                .quantiteAcceptee(new BigDecimal("40.00"))
                .quantiteRecue(BigDecimal.ZERO)
                .statut(StatutProposition.ACCEPTEE).build();
        when(propositionRepository.findById(5L)).thenReturn(Optional.of(proposition));
        when(propositionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(propositionRepository.findByAnnonce_Id(1L)).thenReturn(List.of(proposition));

        service.enregistrerReception(5L, new ReceptionRecolteRequest(new BigDecimal("15.00")));
        assertEquals(new BigDecimal("15.00"), proposition.getQuantiteRecue());
        assertEquals(StatutProposition.RECUE_PARTIELLEMENT, proposition.getStatut());

        service.enregistrerReception(5L, new ReceptionRecolteRequest(new BigDecimal("25.00")));
        assertEquals(new BigDecimal("40.00"), proposition.getQuantiteRecue());
        assertEquals(StatutProposition.RECUE, proposition.getStatut());

        assertThrows(BusinessException.class,
                () -> service.enregistrerReception(5L,
                        new ReceptionRecolteRequest(new BigDecimal("1.00"))));
        assertThrows(BusinessException.class,
                () -> service.enregistrerReception(5L,
                        new ReceptionRecolteRequest(new BigDecimal("41.00"))));
    }
}
