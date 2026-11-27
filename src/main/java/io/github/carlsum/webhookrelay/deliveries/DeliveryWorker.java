package io.github.carlsum.webhookrelay.deliveries;

import io.github.carlsum.jobqueue.JobQueue;
import io.github.carlsum.jobqueue.JobWorker;
import io.github.carlsum.jobqueue.WorkerOptions;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Runs the job queue worker that sends webhooks. As a {@link SmartLifecycle} it starts only once
 * the whole application, including database migrations, is ready, and on shutdown it stops
 * claiming new deliveries and lets in-flight ones finish before the connection pool closes.
 */
@Component
class DeliveryWorker implements SmartLifecycle {

    private final JobQueue jobQueue;
    private final DeliveryJobHandler handler;
    private final WorkerOptions options;
    private volatile JobWorker worker;

    DeliveryWorker(JobQueue jobQueue, DeliveryJobHandler handler, WorkerOptions deliveryWorkerOptions) {
        this.jobQueue = jobQueue;
        this.handler = handler;
        this.options = deliveryWorkerOptions;
    }

    @Override
    public void start() {
        worker = JobWorker.start(jobQueue, DeliveryService.QUEUE, handler, options);
    }

    @Override
    public void stop() {
        JobWorker running = worker;
        if (running != null) {
            running.close();
            worker = null;
        }
    }

    @Override
    public boolean isRunning() {
        return worker != null;
    }
}
