package com.smartpostal.demo.shipment;

import com.smartpostal.demo.shipment.model.Shipment;
import com.smartpostal.demo.shipment.persistence.ShipmentJpaRepository;
import org.springframework.stereotype.Service;

@Service
public class ShipmentService {
    private final ShipmentJpaRepository store;

    public ShipmentService(ShipmentJpaRepository store) { this.store = store; }

    public String register(String tracking) {
        return store.save(new Shipment(tracking, "REGISTERED")).getStatus();
    }
}
