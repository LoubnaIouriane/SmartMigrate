package com.smartpostal.demo.shipment.persistence;

import com.smartpostal.demo.shipment.model.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentJpaRepository extends JpaRepository<Shipment, String> {}
