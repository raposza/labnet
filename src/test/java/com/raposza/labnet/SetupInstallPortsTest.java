// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.raposza.runtime.port.PortClass;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The ranges the written settings file names are those a setup is held to.
 *
 * Author Claude/bentzn
 * Generated 2026-12-24T08:33:40Z
 */
class SetupInstallPortsTest {

    @TempDir
    Path dirTmp;


    @Test
    void theFileStatesTheRangesASetupIsHeldTo() throws IOException {
        String strText = SetupInstall.strText("demo.local", "now");
        int nNodeLow = nOf(strText, "node block's first port, in ([0-9]+) to");
        int nNodeMax = nOf(strText, "node block's first port, in [0-9]+ to ([0-9]+)");
        int nUiLow = nOf(strText, "web block's first port, in ([0-9]+) to");
        int nUiMax = nOf(strText, "web block's first port, in [0-9]+ to ([0-9]+)");
        int nPgLow = nOf(strText, "on this machine only; in ([0-9]+) to");
        int nPgMax = nOf(strText, "on this machine only; in [0-9]+ to ([0-9]+)");

        SetupDescription setup = setup();
        assertDoesNotThrow(() -> start(setup, nNodeLow, nUiLow, nPgLow));
        assertDoesNotThrow(() -> start(setup, nNodeMax, nUiMax, nPgMax));
        assertThrows(IllegalArgumentException.class,
                () -> start(setup, nNodeMax + 1, nUiMax, nPgMax));
        assertThrows(IllegalArgumentException.class,
                () -> start(setup, nNodeMax, nUiMax + 1, nPgMax));
        assertThrows(IllegalArgumentException.class,
                () -> start(setup, nNodeMax, nUiMax, nPgMax + 1));
        assertTrue(PortClass.ADMIN.contains(nPgLow));
    }


    /** Every numbering a start makes of the three ports. */
    private static void start(SetupDescription setup, int nPortFirst, int nPortUiFirst,
            int nPortPostgres) {
        LocalNetPorts.ofRoles(setup.lstRole(), nPortFirst, nPortUiFirst, nPortPostgres);
        SetupPorts.of(setup, nPortFirst, nPortUiFirst);
        SetupPorts.nPortOidc(nPortFirst);
        SetupPorts.nPortControl(nPortUiFirst);
    }


    private SetupDescription setup() throws IOException {
        Path file = dirTmp.resolve("demo.labnet.json");
        Files.writeString(file, "{ \"format\": 2, \"name\": \"demo\", \"splice\": \"0.11.0\","
                + " \"web\": { \"domain\": \"demo.local\" },"
                + " \"identity\": { \"provider\": \"raposza-oidc\" },"
                + " \"units\": [{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\","
                + " \"dars\": [\"com.example.demo:demo-registry:0.1.0\"] }] }");
        return SetupDescription.read(file);
    }


    private static int nOf(String strText, String strPattern) {
        Matcher matcher = Pattern.compile(strPattern).matcher(strText);
        assertTrue(matcher.find(), strPattern + " in " + strText);
        return Integer.parseInt(matcher.group(1));
    }
}
