package com.smartpostal.demo.billing;

import com.smartpostal.demo.shipment.persistence.ShipmentLookup;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class BillingService {
    @Autowired
    private ShipmentLookup shipments;

    public String quote(String tracking) {
        return "REGISTERED".equals(shipments.status(tracking)) ? "MAD 25" : "UNKNOWN SHIPMENT";
    }
}
