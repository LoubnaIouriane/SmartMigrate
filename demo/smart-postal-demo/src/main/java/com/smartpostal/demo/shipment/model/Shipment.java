package com.smartpostal.demo.shipment.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Shipment {
    @Id
    private String tracking;
    private String status;

    protected Shipment() {}

    public Shipment(String tracking, String status) {
        this.tracking = tracking;
        this.status = status;
    }

    public String getStatus() { return status; }
}
