package com.agrilink.order.identity;

import java.util.UUID;

public record CustomerIdentity(Long id, String address, UUID externalCustomerId) {
    public CustomerIdentity(Long id, String address) {
        this(id, address, null);
    }
}
