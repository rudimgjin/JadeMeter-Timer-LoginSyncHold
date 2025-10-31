package com.jadecross.jademeter;

import org.apache.jmeter.testelement.AbstractTestElement;
import org.apache.jmeter.testelement.ThreadListener;
import org.apache.jmeter.threads.JMeterContext;
import org.apache.jmeter.threads.JMeterContextService;
import org.apache.jmeter.threads.JMeterVariables;
import org.apache.jmeter.threads.ThreadGroup;
import org.apache.jmeter.timers.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * JMeter Timer Logic Class (JadeMeter - Timer - Login Sync Hold)
 * Implements a 'Barrier' synchronization logic (syncs within a single JVM).
 * 1. Activates only on the specified 'Sync Step'.
 * 2. Auto-detects the total number of threads in the current Thread Group to 'group' (Barrier).
 * 3. The Timeout (safety) is auto-calculated as 'Thread Group Ramp-up + 5 seconds'.
 * 4. Applies 'Hold Time' (wait after grouping) and 'Scatter Time' (distributed release).
 */
public class JadeMeterTimerLoginSyncHold extends AbstractTestElement implements Timer, ThreadListener {

    private static final Logger log = LoggerFactory.getLogger(JadeMeterTimerLoginSyncHold.class);

    // Manages barriers for each timer instance (by name).
    private static final ConcurrentHashMap<String, Barrier> barriers = new ConcurrentHashMap<>();

    // TestElement Property Keys
    private static final String ACTIVATION_STEP = "JadeMeterTimerLoginSyncHold.activationStep";
    private static final String HOLD_TIME = "JadeMeterTimerLoginSyncHold.holdTime";
    private static final String SCATTER_TIME = "JadeMeterTimerLoginSyncHold.scatterTime";

    // JMeter variable name for tracking steps
    private static final String SYNC_STEP_VARIABLE = "JADE_SYNC_STEP";

    /**
     * Inner class for thread synchronization (Barrier).
     */
    private static class Barrier {
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition barrierMet = lock.newCondition();
        private final int groupSize; // Total number of threads to sync
        private final String timerName;
        private int count = 0; // Number of threads currently waiting
        private boolean released = false; // Barrier release status
        private long releaseTime = 0; // Target time to release (includes Hold Time)

        Barrier(int size, String timerName) {
            this.groupSize = size;
            this.timerName = timerName;
        }

        /**
         * A thread waits at the barrier.
         * @param timeoutMs Max time to wait for threads (safety)
         * @param holdMs Additional time to wait after all threads arrive
         * @return The total delay time (Hold Delay)
         */
        long await(long timeoutMs, long holdMs) {
            lock.lock();
            try {
                count++;
                // If the last thread has arrived
                if (count == groupSize) {
                    released = true;
                    releaseTime = System.currentTimeMillis() + holdMs;
                    barrierMet.signalAll(); // Wake up all waiting threads
                } else {
                    // Not the last thread, so wait
                    long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs);
                    while (!released) {
                        // If timeout occurs
                        if (timeoutNanos <= 0) {
                            log.warn("Timer [{}] timed out waiting for {} threads (got {}). Auto-Timeout={}ms",
                                    timerName, groupSize, count, timeoutMs);
                            released = true; // Release even on timeout
                            releaseTime = System.currentTimeMillis() + holdMs;
                            barrierMet.signalAll(); // Wake up other threads
                            break;
                        }
                        // Wait (avoids spurious wakeups)
                        timeoutNanos = barrierMet.awaitNanos(timeoutNanos);
                    }
                }

                // (Phase B: Hold)
                // All threads must wait until the calculated 'releaseTime'
                long now = System.currentTimeMillis();
                long waitMillis = releaseTime - now;
                return (waitMillis > 0) ? waitMillis : 0;

            } catch (InterruptedException e) {
                log.warn("Timer [{}] interrupted.", timerName);
                Thread.currentThread().interrupt();
                return 0;
            } finally {
                // Thread leaves the barrier
                count--;
                // If all threads have passed, reset the barrier for the next iteration
                if (count == 0) {
                    released = false;
                    releaseTime = 0;
                }
                lock.unlock();
            }
        }
    }


    /**
     * The main timer logic. Called by JMeter for each thread.
     * @return The total time (in ms) the thread should delay.
     */
    @Override
    public long delay() {
        JMeterContext ctx = JMeterContextService.getContext();
        JMeterVariables vars = ctx.getVariables();
        String timerName = getName();
        org.apache.jmeter.threads.AbstractThreadGroup tg = ctx.getThreadGroup();

        // --- 1. Step Check Logic ---
        int activationStep;
        try {
            activationStep = Integer.parseInt(getActivationStep());
        } catch (NumberFormatException e) {
            log.error("Invalid Activation Step in timer [{}].", timerName);
            return 0;
        }

        // Read the current step variable (JADE_SYNC_STEP), default to 1
        int currentStep = 1;
        String stepVar = vars.get(SYNC_STEP_VARIABLE);
        if (stepVar != null) {
            try {
                currentStep = Integer.parseInt(stepVar);
            } catch (NumberFormatException e) { vars.put(SYNC_STEP_VARIABLE, "1"); }
        } else {
            vars.put(SYNC_STEP_VARIABLE, "1");
        }

        // If this timer is not for the current step, return immediately
        if (currentStep != activationStep) {
            return 0;
        }

        // If this is the correct step, increment the variable for the next timer
        vars.put(SYNC_STEP_VARIABLE, String.valueOf(currentStep + 1));
        log.info("Timer [{}] activated for Step #{}.", timerName, currentStep);

        // --- 2. 'Barrier' Logic ---
        long holdMs;
        int scatterMs;
        try {
            holdMs = Long.parseLong(getHoldTime()) * 1000;
            scatterMs = Integer.parseInt(getScatterTime()) * 1000;
        } catch (NumberFormatException e) {
            log.error("Invalid number format (Hold or Scatter) in timer [{}].", timerName, e.getMessage());
            return 0;
        }

        // Auto-calculate Barrier Timeout: Ramp-up time + 5 seconds (safety margin)
        long rampUpSeconds = 0;
        if (tg instanceof org.apache.jmeter.threads.ThreadGroup) {
            rampUpSeconds = ((org.apache.jmeter.threads.ThreadGroup) tg).getRampUp();
        }
        long timeoutMs = (rampUpSeconds + 5) * 1000;

        // Auto-detect total number of threads to sync
        final int numThreads = tg.getNumThreads();
        if (numThreads <= 0) {
            return 0;
        }

        if (timerName == null || timerName.isEmpty()) {
            log.warn("Timer must have a name to function as a barrier.");
            return 0;
        }

        // (Phase A: Barrier) + (Phase B: Hold)
        // Find the barrier for this timer name and wait
        Barrier barrier = barriers.computeIfAbsent(timerName, k -> new Barrier(numThreads, k));
        long holdDelay = barrier.await(timeoutMs, holdMs); // Returns the time to wait (ms)

        // (Phase C: Scatter)
        // Calculate scatter delay
        long scatterDelay = 0;
        if (scatterMs > 0) {
            scatterDelay = ThreadLocalRandom.current().nextLong(scatterMs);
        }

        // Final delay = hold delay + scatter delay
        long totalDelay = holdDelay + scatterDelay;

        if (log.isDebugEnabled()) {
            log.debug("Timer [{}]: Target Threads={} (auto-detected). AutoTimeout={}ms (RampUp+5s), Hold={}ms, Scatter={}ms, TotalDelay={}ms",
                    timerName, numThreads, timeoutMs, holdDelay, scatterDelay, totalDelay);
        }

        return totalDelay;
    }

    /**
     * Initializes the step variable to '1' by the first thread when the test starts.
     */
    @Override
    public void threadStarted() {
        JMeterContext ctx = JMeterContextService.getContext();
        // Only thread #0 (the first thread) executes this
        if (ctx.getThreadNum() == 0) {
            JMeterVariables vars = ctx.getVariables();
            vars.put(SYNC_STEP_VARIABLE, "1");
            log.info("Timer sync variable [{}] initialized to 1.", SYNC_STEP_VARIABLE);
        }
    }

    /**
     * Cleans up the barrier resources for this timer instance when the test ends.
     */
    @Override
    public void threadFinished() {
        String timerName = getName();
        if (timerName != null) {
            barriers.remove(timerName);
        }
    }

    // --- TestElement Property Getters/Setters ---

    public void setActivationStep(String s) {
        setProperty(ACTIVATION_STEP, s, "1");
    }
    public String getActivationStep() {
        return getPropertyAsString(ACTIVATION_STEP, "1");
    }

    public void setHoldTime(String s) {
        setProperty(HOLD_TIME, s, "0");
    }
    public String getHoldTime() {
        return getPropertyAsString(HOLD_TIME, "0");
    }

    public void setScatterTime(String s) {
        setProperty(SCATTER_TIME, s, "0");
    }
    public String getScatterTime() {
        return getPropertyAsString(SCATTER_TIME, "0");
    }
}