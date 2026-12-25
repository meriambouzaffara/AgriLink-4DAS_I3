package com.agrilink.order.controller;

import com.agrilink.order.client.Ms2ProductClient;
import com.agrilink.order.dto.CatalogReference;
import com.agrilink.order.exception.InvalidOrderException;
import com.agrilink.order.identity.CustomerIdentityResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@Profile("integration-ms2")
@RequestMapping("/api/orders/catalog")
@RequiredArgsConstructor
public class OrderCatalogController {
    private final Ms2ProductClient catalog;
    private final CustomerIdentityResolver identity;

    public record ResolveRequest(@NotNull UUID offerId) {}

    @PostMapping("/resolve")
    public CatalogReference resolve(@Valid @RequestBody ResolveRequest body, HttpServletRequest request) {
        identity.currentCustomerId(request);
        return catalog.resolve(body.offerId());
    }

    @GetMapping("/references")
    public List<CatalogReference> references(@RequestParam(required = false) List<Long> ids,
                                             HttpServletRequest request) {
        identity.currentCustomerId(request);
        if (ids == null || ids.isEmpty() || ids.contains(null))
            throw new InvalidOrderException("Product ids are required");
        return catalog.references(ids);
    }
}
