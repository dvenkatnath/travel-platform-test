package com.travelplatform.tenancy;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;

/**
 * The tenant the current thread is working for.
 *
 * <p>Set it only through {@link #open(TenantId)} in a try-with-resources block, or through
 * {@link #run}/{@link #call}, so the previous value is always restored, even on exceptions.
 * A thread therefore never carries one bank's tenant into the next bank's request.
 */
public final class TenantContext {

    private static final ThreadLocal<TenantId> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static Optional<TenantId> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** The current tenant, or {@link TenantNotResolvedException}. */
    public static TenantId require() {
        TenantId tenant = CURRENT.get();
        if (tenant == null) {
            throw new TenantNotResolvedException();
        }
        return tenant;
    }

    /** Enters a tenant scope; closing it restores whatever was there before. */
    public static Scope open(TenantId tenant) {
        Objects.requireNonNull(tenant, "tenant");
        TenantId previous = CURRENT.get();
        CURRENT.set(tenant);
        return new Scope(previous);
    }

    public static void run(TenantId tenant, Runnable work) {
        try (Scope ignored = open(tenant)) {
            work.run();
        }
    }

    public static <T> T call(TenantId tenant, Callable<T> work) throws Exception {
        try (Scope ignored = open(tenant)) {
            return work.call();
        }
    }

    /** Wraps a task so it runs on another thread under the tenant that is current now. */
    public static Runnable propagate(Runnable task) {
        TenantId captured = CURRENT.get();
        if (captured == null) {
            return task;
        }
        return () -> run(captured, task);
    }

    /** Restores the previous tenant when closed. Not reusable. */
    public static final class Scope implements AutoCloseable {
        private final TenantId previous;
        private boolean closed;

        private Scope(TenantId previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
