package com.rungika;

import com.rungika.config.Destination;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class RecipientBankTest {
    @Test
    void bankMustBelongToDestinationEvenForUsd() {
        var burundi = Destination.resolve("Burundi", "USD");
        var rwanda = Destination.resolve("Rwanda", "USD");
        assertEquals("Ecobank Burundi", burundi.requireBank("Ecobank Burundi"));
        assertEquals("Bank of Kigali", rwanda.requireBank("Bank of Kigali"));
        assertThrows(ResponseStatusException.class, () -> burundi.requireBank("Bank of Kigali"));
        assertThrows(ResponseStatusException.class, () -> rwanda.requireBank("Ecobank Burundi"));
        assertThrows(ResponseStatusException.class, () -> rwanda.requireBank(null));
        assertThrows(ResponseStatusException.class, () -> burundi.requireBank(""));
    }
}
