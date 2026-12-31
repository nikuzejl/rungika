package com.rungika.config;

import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public enum Destination {
    Burundi("BIF", Set.of(
            "BANCOBU - Banque Commerciale du Burundi",
            "BCB - Banque de Cr\u00e9dit de Bujumbura",
            "Interbank Burundi (IBB)",
            "BGF - Banque de Gestion et de Financement",
            "BBCI - Banque Burundaise pour le Commerce et l'Investissement",
            "Ecobank Burundi",
            "KCB Bank Burundi",
            "FinBank Burundi")),
    Rwanda("RWF", Set.of(
            "Bank of Kigali",
            "BPR Bank Rwanda",
            "Equity Bank Rwanda",
            "I&M Bank Rwanda",
            "Ecobank Rwanda",
            "Access Bank Rwanda",
            "Bank of Africa Rwanda",
            "NCBA Bank Rwanda",
            "Guaranty Trust Bank Rwanda"));

    private final String localCurrency;

    private final Set<String> banks;

    Destination(String localCurrency, Set<String> banks) {
        this.banks = banks;
        this.localCurrency = localCurrency;
    }

    public Set<String> banks() {
        return banks;
    }

    public String requireBank(String name) {
        if (name == null || !banks.contains(name)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a bank for the destination country");
        }
        return name;
    }

    public void requireLocalWalletCurrency(String currency) {
        if (!localCurrency.equals(currency)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mobile money requires " + localCurrency);
        }
    }

    public String localCurrency() {
        return localCurrency;
    }

    public static Destination resolve(String country, String currency) {
        for (Destination destination : values()) {
            boolean local = destination.localCurrency.equals(currency);
            // Older local-currency transfers did not store a separate country.
            if (country == null && local) return destination;
            if (destination.name().equals(country) && (local || "USD".equals(currency))) {
                return destination;
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid destination or receive currency");
    }
}
