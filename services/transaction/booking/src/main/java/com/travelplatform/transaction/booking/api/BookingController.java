package com.travelplatform.transaction.booking.api;

import com.travelplatform.model.Contact;
import com.travelplatform.model.Gender;
import com.travelplatform.model.PaxType;
import com.travelplatform.model.Traveller;
import com.travelplatform.tenancy.TenantContext;
import com.travelplatform.transaction.booking.BookingService;
import com.travelplatform.transaction.booking.store.Booking;
import com.travelplatform.transaction.booking.store.NewBooking;
import com.travelplatform.transaction.booking.store.ReturnLeg;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * Bookings for the customer BFF. The tenant comes from the gateway header (tenancy filter), the
 * customer from the BFF's session; the BFF never lets a customer name another customer.
 */
@RestController
@RequestMapping("/api/v1")
class BookingController {

    record CustomerBody(@NotBlank String ref, String segment, Set<String> eligibleFareTypes) {}

    record SearchBody(@NotBlank String origin, @NotBlank String destination, @NotNull LocalDate departureDate,
                      @Min(1) @Max(9) Integer adults, @Min(0) Integer children, @Min(0) Integer infants, String cabin) {
        int seated() {
            return (adults == null ? 1 : adults) + (children == null ? 0 : children);
        }

        int total() {
            return seated() + (infants == null ? 0 : infants);
        }
    }

    record TravellerBody(@NotNull PaxType type, String title, @NotBlank String firstName, @NotBlank String lastName,
                         LocalDate dateOfBirth, Gender gender, String nationality) {}

    record ContactBody(@NotBlank String email, @NotBlank String phone) {}

    record PaymentBody(@NotBlank String type, @NotBlank String token) {}

    record CreateRequest(@NotNull @Valid CustomerBody customer, @NotBlank String offerRef, @NotNull @Valid SearchBody search,
                         @NotNull @Positive BigDecimal expectedPrice, @PositiveOrZero long pointsToUse,
                         @NotNull @Valid PaymentBody payment, @NotEmpty List<@Valid TravellerBody> travellers,
                         @NotNull @Valid ContactBody contact,
                         String returnOfferRef, @Valid SearchBody returnSearch, @Positive BigDecimal returnExpectedPrice) {

        boolean roundTrip() {
            return returnOfferRef != null && !returnOfferRef.isBlank();
        }
    }

    private final BookingService bookings;
    private final JsonMapper json;

    BookingController(BookingService bookings, JsonMapper json) {
        this.bookings = bookings;
        this.json = json;
    }

    @PostMapping("/bookings")
    ResponseEntity<BookingViews.BookingView> create(@Valid @RequestBody CreateRequest request) {
        // Validate names and contact with the canonical model's rules before anything is stored.
        List<Traveller> travellers = request.travellers().stream()
                .map(t -> new Traveller(t.type(), t.title(), t.firstName(), t.lastName(), t.dateOfBirth(), t.gender(), t.nationality()))
                .toList();
        new Contact(request.contact().email(), request.contact().phone());
        if (travellers.size() != request.search().total()) {
            throw new IllegalArgumentException("One traveller per passenger in the search");
        }
        if (!Set.of("CARD", "UPI").contains(request.payment().type())) {
            throw new IllegalArgumentException("payment type must be CARD or UPI");
        }
        ReturnLeg returnLeg = null;
        if (request.roundTrip()) {
            SearchBody out = request.search();
            SearchBody back = request.returnSearch();
            if (back == null || request.returnExpectedPrice() == null) {
                throw new IllegalArgumentException("A return flight needs its search and price");
            }
            if (!back.origin().equals(out.destination()) || !back.destination().equals(out.origin())) {
                throw new IllegalArgumentException("The return flight must fly back the same way");
            }
            if (back.departureDate().isBefore(out.departureDate()) || back.total() != out.total()) {
                throw new IllegalArgumentException("The return flight must be on or after the outbound date, for the same travellers");
            }
            returnLeg = ReturnLeg.requested(request.returnOfferRef(), json.writeValueAsString(back), request.returnExpectedPrice());
        }
        ReturnLeg leg = returnLeg;
        String tenant = TenantContext.require().value();
        CustomerBody customer = request.customer();
        Booking booking = bookings.start(tenant, id -> new NewBooking(id, customer.ref(), customer.segment(),
                customer.eligibleFareTypes() == null ? List.of() : List.copyOf(customer.eligibleFareTypes()),
                request.offerRef(), json.writeValueAsString(request.search()), request.expectedPrice(), request.pointsToUse(),
                request.payment().type(), request.payment().token(), json.writeValueAsString(request.travellers()),
                json.writeValueAsString(request.contact()), leg));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(BookingViews.BookingView.of(booking, json));
    }

    @GetMapping("/bookings/{id}")
    ResponseEntity<BookingViews.BookingView> get(@PathVariable String id, @RequestParam String customerRef) {
        return bookings.find(customerRef, id)
                .map(b -> ResponseEntity.ok(BookingViews.BookingView.of(b, json)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/customers/{customerRef}/bookings")
    List<BookingViews.BookingView> forCustomer(@PathVariable String customerRef) {
        return bookings.forCustomer(customerRef).stream().map(b -> BookingViews.BookingView.of(b, json)).toList();
    }
}
