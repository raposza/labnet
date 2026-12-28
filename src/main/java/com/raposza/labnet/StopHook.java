// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import java.util.concurrent.CountDownLatch;

/**
 * WHAT A SIGNAL RUNS, FROM BEFORE THE FIRST PROCESS IS STARTED - ticket
 * labnet-25. Ctrl-C and a service manager's SIGTERM end this JVM, and nothing
 * else ends what it started: PostgreSQL is detached and the two JVMs are
 * processes of their own. Until 2026-12-23 the hook was added once the network
 * was up, so a LabNet ended while it was starting left all of it running, and
 * the next start was refused because the ports were held.
 *
 * THE HOOK DOES THE STOPPING, not a thread it wakes: the JVM waits for its
 * hooks and for nothing else.
 *
 * THE STOP RUNS WHILE ANOTHER THREAD IS STILL INSIDE THE START. What it runs
 * has to serve that: each component is stopped by it or never created.
 *
 * Author Claude/bentzn
 * Generated 2026-12-23T11:50:42Z
 */
public final class StopHook {

    private final Thread thread;

    private final CountDownLatch latch = new CountDownLatch(1);

    private StopHook(String strName, Runnable runStop) {
        this.thread = new Thread(() -> {
            System.out.println();
            System.out.println("--- stopping");
            runStop.run();
            latch.countDown();
        }, strName);
    }


    /**
     * @param strName the name of the thread that stops
     * @param runStop stops everything that is started from now on
     * @return the hook, in place
     */
    public static StopHook install(String strName, Runnable runStop) {
        StopHook hook = new StopHook(strName, runStop);
        Runtime.getRuntime().addShutdownHook(hook.thread);
        return hook;
    }


    /**
     * Takes the hook off again, when a caller has stopped everything itself.
     * Once a signal has arrived the hook runs, and this changes nothing.
     */
    public void remove() {
        try {
            Runtime.getRuntime().removeShutdownHook(thread);
        }
        catch (IllegalStateException ex) {
            // The JVM is ending and the hook is what ends it.
        }
    }


    /**
     * Parks the caller until a signal has arrived and the stop has run.
     *
     * @throws InterruptedException when interrupted
     */
    public void await() throws InterruptedException {
        latch.await();
    }
}
