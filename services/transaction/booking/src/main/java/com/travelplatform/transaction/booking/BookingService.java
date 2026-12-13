package com.travelplatform.transaction.booking;

import com.travelplatform.transaction.booking.saga.BookingWorkflow;
import com.travelplatform.transaction.booking.store.Booking;
import com.travelplatform.transaction.booking.store.BookingStore;
import com.travelplatform.transaction.booking.store.NewBooking;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Creates bookings and starts their sagas. Runs inside the request's tenant context. */
@Service
public class BookingService {

    private static final String ID_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingStore store;
    private final WorkflowClient temporal;

    public BookingService(BookingStore store, WorkflowClient temporal) {
        this.store = store;
        this.temporal = temporal;
    }

    public Booking start(String tenant, NewBookingDraft draft) {
        String id = newId();
        store.create(draft.withId(id));
        BookingWorkflow workflow = temporal.newWorkflowStub(BookingWorkflow.class, WorkflowOptions.newBuilder()
                .setTaskQueue(BookingWorkflow.TASK_QUEUE)
                .setWorkflowId(BookingWorkflow.workflowId(tenant, id))
                .build());
        WorkflowClient.start(workflow::book, tenant, id);
        return store.require(id);
    }

    /** A customer's own booking; empty when it does not exist or is someone else's. */
    public Optional<Booking> find(String customerRef, String id) {
        return store.find(id).filter(b -> b.customerRef().equals(customerRef));
    }

    public List<Booking> forCustomer(String customerRef) {
        return store.forCustomer(customerRef, 20);
    }

    /** Everything for a new booking except its id. */
    public interface NewBookingDraft {
        NewBooking withId(String id);
    }

    static String newId() {
        StringBuilder id = new StringBuilder("BK");
        for (int i = 0; i < 8; i++) {
            id.append(ID_ALPHABET.charAt(RANDOM.nextInt(ID_ALPHABET.length())));
        }
        return id.toString();
    }
}
