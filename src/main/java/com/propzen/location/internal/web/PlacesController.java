package com.propzen.location.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.fieldErrors;

import com.propzen.location.City;
import com.propzen.location.Locality;
import com.propzen.location.Places;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cities and locality suggestions for the forms (sign-up preferences, listing a property, search).
 */
@RestController
class PlacesController {

    private static final int MIN_TEXT = 2;
    private static final int MAX_TEXT = 50;
    private static final int SUGGESTIONS = 10;

    private final Places places;

    PlacesController(Places places) {
        this.places = places;
    }

    /** Cities Propzen operates in, by name. */
    @GetMapping("/api/v1/cities")
    List<City> cities() {
        return places.activeCities();
    }

    /** Up to 10 localities in the city matching what's being typed, best match first. */
    @GetMapping("/api/v1/localities/suggest")
    ResponseEntity<?> suggest(@RequestParam long cityId, @RequestParam("q") String text) {
        if (places.findActiveCity(cityId).isEmpty()) {
            return ResponseEntity.badRequest().body(fieldErrors(Map.of("cityId", "Choose a city from the list.")));
        }
        String trimmed = text.strip();
        if (trimmed.length() < MIN_TEXT || trimmed.length() > MAX_TEXT) {
            return ResponseEntity.badRequest().body(fieldErrors(Map.of("q", "Type 2 to 50 characters.")));
        }
        List<Locality> suggestions = places.suggestLocalities(cityId, trimmed, SUGGESTIONS);
        return ResponseEntity.ok(suggestions.stream().map(l -> new LocalitySuggestion(l.id(), l.name())).toList());
    }

    record LocalitySuggestion(long id, String name) {
    }
}
