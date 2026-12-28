// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The heap limits and the pool size - ticket labnet-24: the defaults grow with
 * the participants, an install's settings replace them, and both reach what is
 * started. That a network runs within them is measured on a running one.
 *
 * Author Claude/bentzn
 * Generated 2026-12-23T10:31:30Z
 */
class LocalNetMemoryTest {

    private static final String STR_CANTON = LocalNetRunner.STR_NS_CANTON;

    private static final String STR_SPLICE = LocalNetRunner.STR_NS_SPLICE;

    @TempDir
    Path dirTmp;


    @Test
    void theDefaultHeapGrowsWithTheParticipants() {
        LocalNetMemory memory = LocalNetMemory.ofDefaults();

        for (String strNamespace : new String[] { STR_CANTON, STR_SPLICE }) {
            int nBefore = 0;
            for (int cntRole = 1; cntRole <= LocalNetPorts.N_ROLE_MAX; cntRole++) {
                int nHeap = memory.nHeapMb(strNamespace, cntRole);
                assertTrue(nHeap > nBefore, strNamespace + " " + cntRole + ": " + nHeap);
                nBefore = nHeap;
            }
        }
    }


    @Test
    void theLimitReachesTheJvmBesideWhatTheVariableCarries() {
        LocalNetMemory memory = new LocalNetMemory(2000, 1500, 300, 100, 6, 12);

        assertEquals("-Da=b -XX:ActiveProcessorCount=12 -Xmx2000m"
                + " -XX:+ExitOnOutOfMemoryError",
                memory.strToolOptions("-Da=b", STR_CANTON, 4, 12));
        assertEquals("-Xmx1500m", memory.strToolOptions(null, STR_SPLICE, 4, 0));
        assertEquals(300, memory.nHeapPqs());
        assertEquals(100, memory.nHeapOidc());
        assertEquals(Map.of("_storage.parameters.max-connections", "6"), memory.mapOverride());
    }


    @Test
    void aLimitTheOperatorStatedIsLeftAlone() {
        LocalNetMemory memory = LocalNetMemory.ofDefaults();

        assertEquals("-Xmx9g", memory.strToolOptions("-Xmx9g", STR_CANTON, 4, 0));
        assertEquals("-XX:MaxRAMPercentage=20",
                memory.strToolOptions("-XX:MaxRAMPercentage=20", STR_SPLICE, 4, 0));
        assertEquals("-XX:ActiveProcessorCount=3 -Xmx9g",
                memory.strToolOptions("-XX:ActiveProcessorCount=3 -Xmx9g", STR_CANTON, 4, 12));
        Map<String, String> mapEnv = new HashMap<>(Map.of(LocalNetMemory.STR_ENV_ARENA, "2"));
        memory.putEnv(mapEnv);
        assertEquals("2", mapEnv.get(LocalNetMemory.STR_ENV_ARENA));
    }


    @Test
    void aMachineWithFewProcessorsIsTakenAsItIs() {
        LocalNetMemory memory = LocalNetMemory.ofDefaults();

        assertEquals(12, memory.nProcessor(64));
        assertEquals(0, memory.nProcessor(12));
        assertEquals(0, memory.nProcessor(4));
        assertEquals(0, LocalNetMemory.ofUnlimited().nProcessor(64));
    }


    @Test
    void withoutLimitsNothingIsSaid() {
        LocalNetMemory memory = LocalNetMemory.ofUnlimited();

        assertEquals("", memory.strToolOptions(null, STR_CANTON, 4));
        assertEquals("-Da=b", memory.strToolOptions("-Da=b", STR_SPLICE, 4));
        assertEquals(0, memory.nHeapPqs());
        assertEquals(0, memory.nHeapOidc());
        assertTrue(memory.mapOverride().isEmpty());
        Map<String, String> mapEnv = new HashMap<>();
        memory.putEnv(mapEnv);
        assertTrue(mapEnv.isEmpty());
    }


    @Test
    void theServersCeilingHoldsWhatThePoolsOpen() {
        // MEASURED: 596 processes with four participants on the bundle's
        // pools, 235 and 449 with four and nine on pools of 8. Nine on the
        // bundle's pools were refused at 1000.
        assertEquals(1000, LocalNetMemory.ofDefaults().nConnectionMax(4));
        assertTrue(LocalNetMemory.ofUnlimited().nConnectionMax(9) > 1100);
        assertTrue(LocalNetMemory.ofDefaults().nConnectionMax(LocalNetPorts.N_ROLE_MAX) > 1100);
        LocalNetMemory memoryLarge = new LocalNetMemory(LocalNetMemory.N_AUTO,
                LocalNetMemory.N_AUTO, LocalNetMemory.N_AUTO, LocalNetMemory.N_AUTO, 64,
                LocalNetMemory.N_AUTO);
        assertTrue(memoryLarge.nConnectionMax(9) > LocalNetMemory.ofUnlimited().nConnectionMax(9));
    }


    @Test
    void anInstallsSettingsReplaceTheDefaults() throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        Files.writeString(file, "memory.canton=3000\nmemory.splice=0\nmemory.pqs=\n"
                + "db.connections=12\njvm.processors=6\n");

        LocalNetMemory memory = SetupInstall.read(file).memory();

        assertEquals(3000, memory.nHeapMb(STR_CANTON, 4));
        assertEquals(0, memory.nHeapMb(STR_SPLICE, 4));
        assertEquals(LocalNetMemory.N_HEAP_PQS_MB, memory.nHeapPqs());
        assertEquals(LocalNetMemory.N_HEAP_OIDC_MB, memory.nHeapOidc());
        assertEquals(12, memory.cntPool());
        assertEquals(6, memory.nProcessor(64));
    }


    @Test
    void theFileAsItIsWrittenLeavesTheDefaults() throws IOException {
        SetupInstall install = SetupInstall.readOrWrite(dirTmp.resolve("new/labnet.properties"),
                "demo.localhost", strLine -> { });

        assertEquals(LocalNetMemory.ofDefaults(), install.memory());
    }


    @Test
    void aValueThatStartsNothingIsRefusedAndNamed() throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        for (String strLine : new String[] { "memory.canton=2g", "memory.splice=10",
                "memory.pqs=-5", "db.connections=2", "jvm.processors=all" }) {
            Files.writeString(file, strLine + "\n");
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> SetupInstall.read(file));
            assertTrue(ex.getMessage().contains(file.toString()), ex.getMessage());
        }
    }


    @Test
    void theIdentityProviderStartsWithItsLimit() {
        assertEquals(LocalNetMemory.N_HEAP_OIDC_MB, SetupIdentity.spec(
                dirTmp.resolve("oidc.jar"), dirTmp, 30360, LocalNetMemory.ofDefaults())
                .nHeapMb());
    }
}
