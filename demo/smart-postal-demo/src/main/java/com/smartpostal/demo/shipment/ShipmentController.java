package com.smartpostal.demo.shipment;

import org.springframework.web.bind.annotation.*;

@RestController
public class ShipmentController {
    private final ShipmentService shipments;

    public ShipmentController(ShipmentService shipments) { this.shipments = shipments; }

    @PostMapping("/shipments/{tracking}")
    public String register(@PathVariable String tracking) { return shipments.register(tracking); }
}
