package com.rungika;

import com.rungika.config.PickupDirectory;
import com.rungika.config.Destination;
import com.rungika.config.PickupDirectory.Location;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PickupDirectoryTest {
    @Test
    void everyTransferBankIsListedOnceForPickupInItsCountry() {
        var directory = new PickupDirectory();
        for (var country : Destination.values()) {
            for (var bank : country.banks()) {
                var location = directory.require(country, bank);
                assertEquals(country.localCurrency(), location.currency());
                assertEquals(1, directory.getLocations().stream()
                        .filter(item -> item.label().equals(bank)).count());
            }
        }
    }

    @Test
    void usdRequiresAnExplicitCountryAndKeepsProvidersSeparate() {
        var directory = new PickupDirectory();
        var burundi = Destination.resolve("Burundi", "USD");
        var rwanda = Destination.resolve("Rwanda", "USD");
        assertEquals("COOPEC", directory.require(burundi, "COOPEC").label());
        for (String name : List.of("Bank of Kigali", "SACCO")) {
            assertEquals(name, directory.require(rwanda, name).label());
            assertEquals(name, directory.require(Destination.resolve(null, "RWF"), name).label());
            assertThrows(ResponseStatusException.class, () -> directory.require(burundi, name));
        }
        assertThrows(ResponseStatusException.class, () -> Destination.resolve(null, "USD"));
        assertThrows(ResponseStatusException.class, () -> Destination.resolve("Rwanda", "BIF"));
        assertThrows(ResponseStatusException.class, () -> Destination.resolve("Burundi", "RWF"));
    }

    @Test
    void burundiProvidersAreAvailableWithoutConfiguration() {
        var directory = new PickupDirectory();
        for (String name : List.of("COOPEC", "BANCOBU", "R\u00e9gie Nationale des Postes")) {
            assertEquals(name, directory.require(Destination.Burundi, name).label());
            assertThrows(ResponseStatusException.class, () -> directory.require(Destination.Rwanda, name));
        }
        directory.setLocations(List.of(new Location("RWF", "Kigali", "Test branch")));
        assertEquals("COOPEC", directory.require(Destination.Burundi, "COOPEC").label());
    }

    @Test
    void checkoutRequiresAnActiveBranchForTheSelectedDestination() {
        var directory = new PickupDirectory();
        var branch = new Location("BIF", "Bujumbura", "Test branch");
        assertThrows(ResponseStatusException.class, () -> directory.require(Destination.Burundi, branch.label()));
        directory.setLocations(List.of(branch));
        assertSame(branch, directory.require(Destination.Burundi, "Bujumbura - Test branch"));
        assertThrows(ResponseStatusException.class, () -> directory.require(Destination.Rwanda, branch.label()));
        assertThrows(ResponseStatusException.class, () -> directory.require(Destination.Burundi, null));
        assertThrows(ResponseStatusException.class, () -> directory.require(Destination.Burundi, "Bujumbura - Demo branch"));
    }
}
