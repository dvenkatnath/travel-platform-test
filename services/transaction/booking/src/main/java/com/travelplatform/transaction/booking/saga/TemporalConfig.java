package com.travelplatform.transaction.booking.saga;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

/** Temporal client and the booking worker, against a cluster or in-process. */
@Configuration(proxyBeanMethods = false)
public class TemporalConfig {

    private static final Logger log = LoggerFactory.getLogger(TemporalConfig.class);

    /** Holds whichever Temporal connection the mode calls for, and closes it on shutdown. */
    public static final class Temporal implements AutoCloseable {
        private final WorkflowClient client;
        private final WorkerFactory workers;
        private final AutoCloseable connection;

        Temporal(WorkflowClient client, WorkerFactory workers, AutoCloseable connection) {
            this.client = client;
            this.workers = workers;
            this.connection = connection;
        }

        public WorkflowClient client() {
            return client;
        }

        @Override
        public void close() throws Exception {
            workers.shutdown();
            connection.close();
        }
    }

    @Bean(destroyMethod = "close")
    Temporal temporal(TemporalProperties properties) {
        BookingWorkflowImpl.useFirstTicketCheck(properties.firstTicketCheck());
        if (properties.mode() == TemporalProperties.Mode.EMBEDDED) {
            log.warn("Temporal runs in-process (embedded mode): workflows do not survive a restart. Local demos and tests only.");
            TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance(TestEnvironmentOptions.newBuilder()
                    .setUseTimeskipping(false)
                    .setWorkflowClientOptions(WorkflowClientOptions.newBuilder().setNamespace(properties.namespace()).build())
                    .build());
            return new Temporal(env.getWorkflowClient(), env.getWorkerFactory(), env::close);
        }
        WorkflowServiceStubs stubs = WorkflowServiceStubs.newServiceStubs(
                WorkflowServiceStubsOptions.newBuilder().setTarget(properties.target()).build());
        WorkflowClient client = WorkflowClient.newInstance(stubs,
                WorkflowClientOptions.newBuilder().setNamespace(properties.namespace()).build());
        return new Temporal(client, WorkerFactory.newInstance(client), stubs::shutdown);
    }

    @Bean
    WorkflowClient workflowClient(Temporal temporal) {
        return temporal.client();
    }

    @Bean
    BookingWorker bookingWorker(Temporal temporal, BookingActivities activities) {
        return new BookingWorker(temporal.workers, activities);
    }

    /** Starts polling for booking work once the app is ready, and stops first on shutdown. */
    public static final class BookingWorker implements SmartLifecycle {
        private final WorkerFactory factory;
        private volatile boolean running;

        BookingWorker(WorkerFactory factory, BookingActivities activities) {
            this.factory = factory;
            Worker worker = factory.newWorker(BookingWorkflow.TASK_QUEUE);
            worker.registerWorkflowImplementationTypes(BookingWorkflowImpl.class);
            worker.registerActivitiesImplementations(activities);
        }

        @Override
        public void start() {
            factory.start();
            running = true;
        }

        @Override
        public void stop() {
            factory.shutdown();
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    void ready() {
        log.info("Booking worker polling task queue '{}'", BookingWorkflow.TASK_QUEUE);
    }
}
