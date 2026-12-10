package es.upm.etsisi.cf4j.util;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import es.upm.etsisi.cf4j.util.process.Parallelizer;
import es.upm.etsisi.cf4j.util.process.Partible;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class ParallelizerTest {

    @Test
    @Timeout(5)
    void executesFullLifecycleWithDefaultThreads() {
        Integer[] items = new Integer[200];
        for (int i = 0; i < items.length; i++) {
            items[i] = i;
        }

        AtomicInteger beforeCount = new AtomicInteger(0);
        AtomicInteger afterCount = new AtomicInteger(0);
        Set<Integer> processed = ConcurrentHashMap.newKeySet();

        Partible<Integer> partible = new Partible<Integer>() {
            @Override
            public void beforeRun() {
                beforeCount.incrementAndGet();
            }

            @Override
            public void run(Integer item) {
                assertEquals(1, beforeCount.get());
                assertEquals(0, afterCount.get());
                processed.add(item);
            }

            @Override
            public void afterRun() {
                assertEquals(items.length, processed.size());
                afterCount.incrementAndGet();
            }
        };

        Parallelizer.exec(items, partible);

        assertEquals(1, beforeCount.get());
        assertEquals(1, afterCount.get());
        assertEquals(items.length, processed.size());
    }

    @Test
    @Timeout(5)
    void handlesEmptyArrayCleanly() {
        Integer[] items = new Integer[0];
        AtomicInteger beforeCount = new AtomicInteger(0);
        AtomicInteger runCount = new AtomicInteger(0);
        AtomicInteger afterCount = new AtomicInteger(0);

        Partible<Integer> partible = new Partible<Integer>() {
            @Override
            public void beforeRun() {
                beforeCount.incrementAndGet();
            }

            @Override
            public void run(Integer item) {
                runCount.incrementAndGet();
            }

            @Override
            public void afterRun() {
                afterCount.incrementAndGet();
            }
        };

        Parallelizer.exec(items, partible, 4);

        assertEquals(1, beforeCount.get());
        assertEquals(0, runCount.get());
        assertEquals(1, afterCount.get());
    }

    @Test
    @Timeout(5)
    void failureInRunInterruptsBlockedSiblingAndSkipsAfterRun() {
        Integer[] items = new Integer[100];
        for (int i = 0; i < items.length; i++) {
            items[i] = i;
        }

        CountDownLatch thread0Started = new CountDownLatch(1);
        AtomicBoolean siblingInterrupted = new AtomicBoolean(false);
        AtomicBoolean afterRunCalled = new AtomicBoolean(false);
        AtomicInteger processedItems = new AtomicInteger(0);

        Partible<Integer> partible = new Partible<Integer>() {
            @Override
            public void beforeRun() {}

            @Override
            public void run(Integer item) {
                processedItems.incrementAndGet();
                if (item == 0) {
                    thread0Started.countDown();
                    try {
                        Thread.sleep(10_000);
                    } catch (InterruptedException e) {
                        siblingInterrupted.set(true);
                        Thread.currentThread().interrupt();
                    }
                } else if (item == 1) {
                    try {
                        thread0Started.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    throw new IllegalStateException("Failure in thread 1");
                }
            }

            @Override
            public void afterRun() {
                afterRunCalled.set(true);
            }
        };

        Parallelizer.ParallelExecutionException ex = assertThrows(
                Parallelizer.ParallelExecutionException.class,
                () -> Parallelizer.exec(items, partible, 2));

        assertTrue(ex.getCause() instanceof IllegalStateException);
        assertEquals("Failure in thread 1", ex.getCause().getMessage());
        assertTrue(siblingInterrupted.get(), "Blocked sibling thread should be interrupted");
        assertFalse(afterRunCalled.get(), "afterRun should not execute if a thread fails");
        assertEquals(2, processedItems.get(), "No more items should be processed after the failure");
    }

    @Test
    @Timeout(5)
    void failureInRunStopsNonBlockingSiblingBetweenIterations() {
        Integer[] items = new Integer[1000];
        for (int i = 0; i < items.length; i++) {
            items[i] = i;
        }

        CountDownLatch thread0Started = new CountDownLatch(1);
        AtomicInteger processedItems = new AtomicInteger(0);
        AtomicBoolean afterRunCalled = new AtomicBoolean(false);

        Partible<Integer> partible = new Partible<Integer>() {
            @Override
            public void beforeRun() {}

            @Override
            public void run(Integer item) {
                processedItems.incrementAndGet();
                if (item == 0) {
                    thread0Started.countDown();
                    while (!Thread.currentThread().isInterrupted()) {
                        Thread.yield();
                    }
                    // Exits normally without throwing an exception; PartibleThread's loop must stop it
                } else if (item == 1) {
                    try {
                        thread0Started.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    throw new RuntimeException("Failure during iteration");
                }
            }

            @Override
            public void afterRun() {
                afterRunCalled.set(true);
            }
        };

        Parallelizer.ParallelExecutionException ex = assertThrows(
                Parallelizer.ParallelExecutionException.class,
                () -> Parallelizer.exec(items, partible, 2));

        assertTrue(ex.getCause() instanceof RuntimeException);
        assertEquals(2, processedItems.get(), "Sibling thread should not move on to the next item");
        assertFalse(afterRunCalled.get());
    }

    @Test
    @Timeout(5)
    void catchesErrorsNotOnlyExceptions() {
        Integer[] items = {0, 1, 2, 3};
        AtomicBoolean afterRunCalled = new AtomicBoolean(false);

        Partible<Integer> partible = new Partible<Integer>() {
            @Override
            public void beforeRun() {}

            @Override
            public void run(Integer item) {
                if (item == 2) {
                    throw new AssertionError("Fatal error");
                }
            }

            @Override
            public void afterRun() {
                afterRunCalled.set(true);
            }
        };

        Parallelizer.ParallelExecutionException ex = assertThrows(
                Parallelizer.ParallelExecutionException.class,
                () -> Parallelizer.exec(items, partible, 2));

        assertTrue(ex.getCause() instanceof AssertionError);
        assertFalse(afterRunCalled.get());
    }

    @Test
    @Timeout(5)
    void failureInBeforeRunSkipsRunAndAfterRun() {
        Integer[] items = {0, 1, 2, 3};
        AtomicInteger runCount = new AtomicInteger(0);
        AtomicBoolean afterRunCalled = new AtomicBoolean(false);

        Partible<Integer> partible = new Partible<Integer>() {
            @Override
            public void beforeRun() {
                throw new IllegalArgumentException("Error in beforeRun");
            }

            @Override
            public void run(Integer item) {
                runCount.incrementAndGet();
            }

            @Override
            public void afterRun() {
                afterRunCalled.set(true);
            }
        };

        Parallelizer.ParallelExecutionException ex = assertThrows(
                Parallelizer.ParallelExecutionException.class,
                () -> Parallelizer.exec(items, partible, 2));

        assertTrue(ex.getCause() instanceof IllegalArgumentException);
        assertEquals(0, runCount.get(), "No threads should run if beforeRun fails");
        assertFalse(afterRunCalled.get(), "afterRun should not execute if beforeRun fails");
    }

    @Test
    @Timeout(5)
    void failureInAfterRunThrowsParallelExecutionException() {
        Integer[] items = {0, 1, 2, 3};
        AtomicInteger runCount = new AtomicInteger(0);

        Partible<Integer> partible = new Partible<Integer>() {
            @Override
            public void beforeRun() {}

            @Override
            public void run(Integer item) {
                runCount.incrementAndGet();
            }

            @Override
            public void afterRun() {
                throw new IllegalStateException("Error in afterRun");
            }
        };

        Parallelizer.ParallelExecutionException ex = assertThrows(
                Parallelizer.ParallelExecutionException.class,
                () -> Parallelizer.exec(items, partible, 2));

        assertEquals(items.length, runCount.get());
        assertTrue(ex.getCause() instanceof IllegalStateException);
        assertEquals("Error in afterRun", ex.getCause().getMessage());
    }

    @Test
    @Timeout(5)
    void externalInterruptionCancelsWorkersWaitsForCompletionAndRestoresFlag() throws Exception {
        Integer[] items = {0, 1, 2, 3};
        CountDownLatch workersStarted = new CountDownLatch(2);
        CountDownLatch blockForever = new CountDownLatch(1);
        AtomicInteger workersFinished = new AtomicInteger(0);
        AtomicBoolean afterRunCalled = new AtomicBoolean(false);

        Partible<Integer> partible = new Partible<Integer>() {
            @Override
            public void beforeRun() {}

            @Override
            public void run(Integer item) {
                workersStarted.countDown();
                try {
                    blockForever.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    workersFinished.incrementAndGet();
                }
            }

            @Override
            public void afterRun() {
                afterRunCalled.set(true);
            }
        };

        AtomicReference<Throwable> thrown = new AtomicReference<>();
        AtomicBoolean interruptedFlagPreserved = new AtomicBoolean(false);
        AtomicInteger finishedWhenCaught = new AtomicInteger(-1);

        Thread caller = new Thread(() -> {
            try {
                Parallelizer.exec(items, partible, 2);
            } catch (Throwable t) {
                thrown.set(t);
                interruptedFlagPreserved.set(Thread.currentThread().isInterrupted());
                finishedWhenCaught.set(workersFinished.get());
            }
        });

        caller.start();
        assertTrue(workersStarted.await(2, TimeUnit.SECONDS), "Worker threads should have started");

        caller.interrupt();
        caller.join(2000);

        assertFalse(caller.isAlive(), "Caller thread should have finished");
        assertTrue(thrown.get() instanceof Parallelizer.ParallelExecutionException);
        assertTrue(thrown.get().getCause() instanceof InterruptedException);
        assertTrue(interruptedFlagPreserved.get(), "Interrupt status should be preserved");
        assertEquals(
                2,
                finishedWhenCaught.get(),
                "The while(true) loop must wait for all threads to finish before throwing");
        assertFalse(afterRunCalled.get());
    }
}