package com.agrilink.order.controller;

import com.agrilink.order.client.MockProductClient;
import com.agrilink.order.client.ProductInfo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Profile("dev-mock & !integration")
@RequestMapping("/api/dev/products")
@Tag(name = "Développement", description = "Simulations locales disponibles uniquement avec le profil dev-mock.")
public class DevProductController {
    private final MockProductClient products;

    public DevProductController(MockProductClient products) {
        this.products = products;
    }

    @GetMapping
    @Operation(summary = "Lister les produits fictifs", description = "Catalogue de démonstration en mémoire ; absent en exécution intégrée.")
    @ApiResponse(responseCode = "200", description = "Produits fictifs", content = @Content(array = @ArraySchema(schema = @Schema(implementation = ProductInfo.class))))
    public List<ProductInfo> list() {
        return products.listProducts();
    }
}
