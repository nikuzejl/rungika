package com.rungika.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.List;
import java.util.Arrays;
import java.util.stream.Stream;

@Component
@ConfigurationProperties(prefix = "rungika.pickup")
public class PickupDirectory {
    public record Location(String currency, String city, String branch) {
        public String label() {
            return city == null || city.isBlank() ? branch : city + " - " + branch;
        }
    }

    private static final List<Location> DEFAULT_PROVIDERS = Stream.concat(
            Arrays.stream(Destination.values()).flatMap(destination -> destination.banks().stream()
                    .sorted().map(bank -> new Location(destination.localCurrency(), "", bank))),
            Stream.of(
                    new Location("RWF", "", "SACCO"),
                    new Location("BIF", "", "COOPEC"),
                    new Location("BIF", "", "R\u00e9gie Nationale des Postes")))
            .toList();

    private List<Location> locations = DEFAULT_PROVIDERS;

    public void setLocations(List<Location> locations) {
        this.locations = Stream.concat(DEFAULT_PROVIDERS.stream(), locations.stream())
                .distinct().toList();
    }

    public List<Location> getLocations() {
        return locations;
    }

    public Location require(Destination destination, String label) {
        // Older clients sent the abbreviated name before the lists were combined.
        if (destination == Destination.Burundi && "BANCOBU".equals(label)) {
            return new Location(destination.localCurrency(), "", label);
        }
        return locations.stream()
                .filter(location -> location.currency().equals(destination.localCurrency()) && location.label().equals(label))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup location unavailable"));
    }
}
