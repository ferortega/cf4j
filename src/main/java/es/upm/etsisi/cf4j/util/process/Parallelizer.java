package es.upm.etsisi.cf4j.util.process;

import java.util.concurrent.atomic.AtomicReference;

/** This class is used to simplify the parallelization of collaborative filtering algorithms */
public class Parallelizer {

  /**
   * Execs Partible for each object contained in the objects array. Each execution is run in
   * parallel way. All available threads of the CPU will be used.
   *
   * @param objects Array of objects to be executed in parallel
   * @param partible Partible to be executed for each object of the array
   */
  public static void exec(Object[] objects, Partible partible) {
    exec(objects, partible, -1);
  }

  /**
   * Execs Partible for each object contained in the objects array. Each execution is run in
   * parallel way.
   *
   * @param objects Array of objects to be executed in parallel
   * @param partible Partible to be executed for each object of the array
   * @param numThreads Number of threads to be launched in parallel
   */
  public static void exec(Object[] objects, Partible partible, int numThreads) {

    // use all processors if required
    if (numThreads <= 0) numThreads = Runtime.getRuntime().availableProcessors();

    // execute beforeRun method once
    try {
      partible.beforeRun();
    } catch (Throwable t) {
      throw new ParallelExecutionException("Error executing beforeRun()", t);
    }

    AtomicReference<Throwable> firstError = new AtomicReference<>();
    PartibleThread[] pt = new PartibleThread[numThreads];

    // create all threads before starting them to avoid race conditions during cancellation
    for (int i = 0; i < pt.length; i++) {
      pt[i] = new PartibleThread(i, partible, objects, numThreads, firstError, pt);
    }

    // launch threads
    for (PartibleThread partibleThread : pt) {
      partibleThread.start();
    }

    // wait until all threads end (even if cancelled or interrupted)
    boolean interrupted = false;
    for (PartibleThread partibleThread : pt) {
      while (true) {
        try {
          partibleThread.getThread().join();
          break;
        } catch (InterruptedException ie) {
          interrupted = true;
          firstError.compareAndSet(null, ie);
          cancelAll(pt);
        }
      }
    }

    if (interrupted) {
      Thread.currentThread().interrupt();
    }

    // abort before afterRun if any error occurred
    if (firstError.get() != null) {
      throw new ParallelExecutionException(
              "Error during parallel execution in Parallelizer.exec", firstError.get());
    }

    // execute afterRun method once
    try {
      partible.afterRun();
    } catch (Throwable t) {
      throw new ParallelExecutionException("Error executing afterRun()", t);
    }
  }

  private static void cancelAll(PartibleThread[] threads) {
    Thread current = Thread.currentThread();
    for (PartibleThread t : threads) {
      if (t != null && t.getThread() != current) {
        t.getThread().interrupt();
      }
    }
  }

  /** Exception thrown when any phase of Parallelizer.exec fails */
  public static class ParallelExecutionException extends RuntimeException {
    public ParallelExecutionException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  /** Inner class used to handle parallel execution of the objects in the array */
  private static class PartibleThread implements Runnable {

    private final Thread thread;
    private final int threadIndex;
    private final int numThreads;
    private final Object[] objects;
    private final Partible partible;
    private final AtomicReference<Throwable> firstError;
    private final PartibleThread[] allThreads;

    public PartibleThread(
            int threadIndex,
            Partible partible,
            Object[] objects,
            int numThreads,
            AtomicReference<Throwable> firstError,
            PartibleThread[] allThreads) {
      this.threadIndex = threadIndex;
      this.partible = partible;
      this.objects = objects;
      this.numThreads = numThreads;
      this.firstError = firstError;
      this.allThreads = allThreads;

      this.thread = new Thread(this, String.valueOf(threadIndex));
    }

    public void start() {
      this.thread.start();
    }

    public Thread getThread() {
      return this.thread;
    }

    @Override
    public void run() {
      try {
        for (int i = this.threadIndex; i < this.objects.length; i += this.numThreads) {
          if (this.firstError.get() != null || Thread.currentThread().isInterrupted()) {
            break;
          }
          this.partible.run(this.objects[i]);
        }
      } catch (Throwable t) {
        if (this.firstError.compareAndSet(null, t)) {
          cancelAll(this.allThreads);
        }
      }
    }
  }
}