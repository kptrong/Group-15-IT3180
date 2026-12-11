package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.LocalDate;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

@RestController
public class HouseholdLookupController {
    private final HouseholdService households;

    public HouseholdLookupController(HouseholdService households) {
        this.households = households;
    }

    @GetMapping("/api/cu-tru/ho-khau")
    ResponseEntity<HouseholdService.HouseholdAtDate> lookup(@RequestParam String maHo,
                                                          @RequestParam LocalDate asOf) throws SQLException {
        try {
            return ResponseEntity.of(households.lookupByCode(maHo, asOf));
        } catch (IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, invalid.getMessage(), invalid);
        }
    }
}
