package com.smartpostal.demo.billing;

import org.springframework.web.bind.annotation.*;

@RestController
public class BillingController {
    private final BillingService invoices;

    public BillingController(BillingService invoices) { this.invoices = invoices; }

    @GetMapping("/billing/{tracking}")
    public String quote(@PathVariable String tracking) { return invoices.quote(tracking); }
}
