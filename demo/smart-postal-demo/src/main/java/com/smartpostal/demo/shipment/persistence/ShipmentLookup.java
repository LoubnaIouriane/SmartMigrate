package com.smartpostal.demo.shipment.persistence;

import org.springframework.stereotype.Repository;

@Repository
public class ShipmentLookup {
    private final ShipmentJpaRepository store;

    public ShipmentLookup(ShipmentJpaRepository store) { this.store = store; }

    public String status(String tracking) {
        return store.findById(tracking).map(shipment -> shipment.getStatus()).orElse("UNKNOWN");
    }
}
