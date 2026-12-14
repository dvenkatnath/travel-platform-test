package com.travelplatform.supply.api;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.model.Contact;
import com.travelplatform.model.Gender;
import com.travelplatform.model.PaxType;
import com.travelplatform.model.SupplierId;
import com.travelplatform.model.Traveller;
import com.travelplatform.supply.api.FlightSearchController.SearchRequest;
import com.travelplatform.supply.api.OfferViews.MoneyView;
import com.travelplatform.supply.api.OfferViews.OfferView;
import com.travelplatform.supply.booking.SupplierBookingService;
import com.travelplatform.supply.enablement.SupplierEnablementStore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Re-price, book and cancel with one supplier. Called by the SRP quote and the booking saga only. */
@RestController
@RequestMapping("/api/v1/flights")
class SupplierBookingController {

    record RepriceRequest(@NotBlank String supplierId, @NotBlank String offerId, @NotNull @Valid SearchRequest search) {}

    record TravellerBody(@NotNull PaxType type, String title, @NotBlank String firstName, @NotBlank String lastName,
                         LocalDate dateOfBirth, Gender gender, String nationality) {
        Traveller toDomain() {
            return new Traveller(type, title, firstName, lastName, dateOfBirth, gender, nationality);
        }
    }

    record ContactBody(@NotBlank String email, @NotBlank String phone) {}

    record BookRequest(@NotBlank String supplierId, @NotBlank String offerId, @NotNull @Valid SearchRequest search,
                       @NotEmpty List<@Valid TravellerBody> travellers, @NotNull @Valid ContactBody contact,
                       @NotBlank String idempotencyKey) {}

    record BookingView(String status, String pnr, String supplierRef, MoneyView netCharged, String reason) {
        static BookingView of(SupplierBooking b) {
            return new BookingView(b.status().name(), b.pnr(), b.supplierRef(),
                    b.netCharged() == null ? null : MoneyView.of(b.netCharged()), b.reason());
        }
    }

    record CancelRequest(@NotBlank String supplierId, @NotBlank String supplierRef) {}

    record StatusRequest(@NotBlank String supplierId, @NotBlank String supplierRef) {}

    private final SupplierBookingService bookings;
    private final SupplierEnablementStore enablement;

    SupplierBookingController(SupplierBookingService bookings, SupplierEnablementStore enablement) {
        this.bookings = bookings;
        this.enablement = enablement;
    }

    /** 200 with the current offer, or 410 when the fare is gone. */
    @PostMapping("/reprice")
    ResponseEntity<OfferView> reprice(@RequestHeader(FlightSearchController.TENANT_HEADER) String tenant,
                                      @Valid @RequestBody RepriceRequest request) {
        String checked = Tenants.require(tenant, enablement);
        return bookings.reprice(checked, new SupplierId(request.supplierId()), request.offerId(), request.search().toDomain())
                .map(o -> ResponseEntity.ok(OfferView.of(o)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    @PostMapping("/book")
    BookingView book(@RequestHeader(FlightSearchController.TENANT_HEADER) String tenant, @Valid @RequestBody BookRequest request) {
        String checked = Tenants.require(tenant, enablement);
        BookingRequest booking = new BookingRequest(request.offerId(), request.search().toDomain(),
                request.travellers().stream().map(TravellerBody::toDomain).toList(),
                new Contact(request.contact().email(), request.contact().phone()), request.idempotencyKey());
        return BookingView.of(bookings.book(checked, new SupplierId(request.supplierId()), booking));
    }

    /** The current state of a booking that {@code /book} answered as PENDING. */
    @PostMapping("/booking-status")
    BookingView bookingStatus(@RequestHeader(FlightSearchController.TENANT_HEADER) String tenant,
                              @Valid @RequestBody StatusRequest request) {
        String checked = Tenants.require(tenant, enablement);
        return BookingView.of(bookings.check(checked, new SupplierId(request.supplierId()), request.supplierRef()));
    }

    @PostMapping("/cancel")
    ResponseEntity<Void> cancel(@RequestHeader(FlightSearchController.TENANT_HEADER) String tenant,
                                @Valid @RequestBody CancelRequest request) {
        String checked = Tenants.require(tenant, enablement);
        bookings.cancel(checked, new SupplierId(request.supplierId()), request.supplierRef());
        return ResponseEntity.noContent().build();
    }
}
