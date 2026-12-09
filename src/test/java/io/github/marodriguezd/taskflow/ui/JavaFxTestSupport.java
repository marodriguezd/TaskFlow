package io.github.marodriguezd.taskflow.ui;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;

/**
 * Shared utility for safely initializing the JavaFX platform in tests. Prevents deadlocks on
 * CountDownLatch in headless CI when multiple test classes attempt initialization after a display
 * failure.
 */
public final class JavaFxTestSupport {

    private static final AtomicBoolean INITIALIZATION_ATTEMPTED = new AtomicBoolean(false);
    private static volatile boolean javaFxAvailable = false;

    private JavaFxTestSupport() {}

    public static synchronized boolean isAvailable() {
        if (!INITIALIZATION_ATTEMPTED.getAndSet(true)) {
            try {
                Platform.startup(() -> {});
                Platform.setImplicitExit(false);
                javaFxAvailable = true;
            } catch (Throwable t) {
                // UnsupportedOperationException: Unable to open DISPLAY, or any init failure
                javaFxAvailable = false;
            }
        }
        return javaFxAvailable;
    }

    /**
     * Polls {@code fxCheck} on the FX application thread until it holds or {@code timeoutMillis}
     * elapses. Lets tests await asynchronous UI work (background loads whose results are applied
     * via {@code Platform.runLater}) with a bounded wait instead of a fixed sleep.
     *
     * @return true if the condition held before the deadline, false on timeout
     */
    public static boolean awaitFxCondition(BooleanSupplier fxCheck, long timeoutMillis)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) {
            CompletableFuture<Boolean> probe = new CompletableFuture<>();
            Platform.runLater(
                    () -> {
                        try {
                            probe.complete(fxCheck.getAsBoolean());
                        } catch (Throwable t) {
                            probe.completeExceptionally(t);
                        }
                    });
            try {
                if (Boolean.TRUE.equals(probe.get(2, TimeUnit.SECONDS))) {
                    return true;
                }
            } catch (ExecutionException e) {
                throw new AssertionError("FX condition check failed", e.getCause());
            } catch (TimeoutException e) {
                return false;
            }
            Thread.sleep(25);
        }
        return false;
    }
}
