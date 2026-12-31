package com.rungika;

import com.rungika.config.Destination;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class WalletCurrencyTest {
    @Test
    void walletsOnlyAcceptTheDestinationLocalCurrency() {
        Destination.Burundi.requireLocalWalletCurrency("BIF");
        Destination.Rwanda.requireLocalWalletCurrency("RWF");
        for (var country : Destination.values()) {
            assertThrows(ResponseStatusException.class, () -> country.requireLocalWalletCurrency("USD"));
        }
    }
}
