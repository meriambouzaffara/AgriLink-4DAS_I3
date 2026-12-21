package com.agrilink.usermanagementservice.controller;

import com.agrilink.usermanagementservice.dto.request.CreateProfileRequest;
import com.agrilink.usermanagementservice.dto.request.PublicRegisterRequest;
import com.agrilink.usermanagementservice.dto.request.UpdateProfileRequest;
import com.agrilink.usermanagementservice.dto.response.UserResponse;
import com.agrilink.usermanagementservice.security.CurrentUser;
import com.agrilink.usermanagementservice.service.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ms1/users")
@Tag(name = "User Management", description = "Gestion des profils utilisateurs AgriLink")
public class UserController {

    private final UserService service;
    private final CurrentUser currentUser;

    public UserController(
            UserService service,
            CurrentUser currentUser
    ) {
        this.service = service;
        this.currentUser = currentUser;
    }

    // ==========================================
    // INSCRIPTION PUBLIQUE (SANS JWT PREALABLE)
    // ==========================================

    @Operation(
            summary = "Inscription publique d'un nouvel utilisateur",
            description = "Endpoint public (aucun JWT requis). Cree automatiquement le compte dans Keycloak "
                    + "avec le role choisi (CLIENT, AGRICULTEUR ou TRANSPORTEUR uniquement), puis cree le profil dans H2."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Compte Keycloak et profil H2 crees avec succes"),
            @ApiResponse(responseCode = "400", description = "Donnees d'inscription invalides",
                    content = @Content(schema = @Schema(hidden = true))),
            @ApiResponse(responseCode = "403", description = "Role non autorise pour l'inscription publique",
                    content = @Content(schema = @Schema(hidden = true))),
            @ApiResponse(responseCode = "409", description = "Username ou email deja utilise",
                    content = @Content(schema = @Schema(hidden = true))),
            @ApiResponse(responseCode = "502", description = "Echec de synchronisation avec Keycloak",
                    content = @Content(schema = @Schema(hidden = true)))
    })
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(
            @Valid @RequestBody PublicRegisterRequest request
    ) {
        return service.register(request);
    }

    // ==========================================
    // UTILISATEUR AUTHENTIFIE
    // ==========================================

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse createMyProfile(
            @Valid @RequestBody CreateProfileRequest request
    ) {
        return service.createMyProfile(
                currentUser.keycloakId(),
                currentUser.roles(),
                request
        );
    }

    @GetMapping("/me")
    public UserResponse getMyProfile() {

        return service.getMyProfile(
                currentUser.keycloakId()
        );
    }

    @PutMapping("/me")
    public UserResponse updateMyProfile(
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return service.updateMyProfile(
                currentUser.keycloakId(),
                request
        );
    }
}
