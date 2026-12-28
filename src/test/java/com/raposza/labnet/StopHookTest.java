// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A SIGNAL DURING THE START RUNS THE STOP - ticket labnet-25, on a JVM of its
 * own that is ended while its main thread is still inside a start.
 *
 * Author Claude/bentzn
 * Generated 2026-12-23T11:50:42Z
 */
class StopHookTest {

    private static final int N_SECONDS_MAX = 30;

    @TempDir
    Path dirTmp;


    /** What the other JVM runs: a start that never comes to its end. */
    public static final class Starting {

        private Starting() {
        }


        public static void main(String[] args) throws Exception {
            Path dir = Path.of(args[0]);
            StopHook hook = StopHook.install("test-stop", () -> {
                try {
                    Files.createFile(dir.resolve("stopped"));
                }
                catch (IOException ex) {
                    throw new IllegalStateException(ex);
                }
            });
            if (args.length > 1)
                hook.remove();
            Files.createFile(dir.resolve("starting"));
            Thread.sleep(TimeUnit.SECONDS.toMillis(N_SECONDS_MAX * 2L));
        }
    }


    @Test
    void aSignalDuringTheStartRunsTheStop() throws Exception {
        endWhileStarting();

        assertTrue(Files.exists(dirTmp.resolve("stopped")));
    }


    @Test
    void aHookThatIsTakenOffRunsNothing() throws Exception {
        endWhileStarting("removed");

        assertFalse(Files.exists(dirTmp.resolve("stopped")));
    }


    private void endWhileStarting(String... arrArg) throws Exception {
        ProcessBuilder bld = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp",
                strWhere(StopHook.class) + File.pathSeparator + strWhere(StopHookTest.class),
                Starting.class.getName(), dirTmp.toString());
        bld.command().addAll(java.util.List.of(arrArg));
        bld.redirectErrorStream(true).redirectOutput(dirTmp.resolve("out").toFile());
        Process process = bld.start();
        try {
            long nEnd = System.nanoTime() + TimeUnit.SECONDS.toNanos(N_SECONDS_MAX);
            while (!Files.exists(dirTmp.resolve("starting")) && System.nanoTime() < nEnd) {
                Thread.sleep(20);
            }
            assertTrue(Files.exists(dirTmp.resolve("starting")),
                    Files.readString(dirTmp.resolve("out")));
            process.destroy();
            assertEquals(true, process.waitFor(N_SECONDS_MAX, TimeUnit.SECONDS));
        }
        finally {
            process.destroyForcibly();
        }
    }


    private static String strWhere(Class<?> cls) throws URISyntaxException {
        return Path.of(cls.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toString();
    }
}
