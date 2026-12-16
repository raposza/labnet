// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.raposza.labnet.pqs.PqsInstallations;
import com.raposza.labnet.pqs.PqsSpec;
import com.raposza.labnet.pqs.ScribeProcess;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A unit's PQS: its names, its port, its line and the command scribe gets.
 * Nothing is started.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T13:18:42Z
 */
class SetupPqsTest {

    @TempDir
    Path dirTmp;


    private static LocalNetPorts ports() {
        return LocalNetPorts.ofRoles(List.of("sv", "seller"),
                LocalNetPorts.N_PORT_FIRST_DEFAULT, LocalNetPorts.N_PORT_UI_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_POSTGRES_DEFAULT);
    }


    @Test
    void aUnitsPqsHasItsOwnNameDatabaseAndHealthPort() {
        LocalNetPorts ports = ports();

        assertEquals("pqs-seller", SetupPqs.strName("seller"));
        assertEquals("pqs_asset_manager", SetupPqs.strDatabase("asset-manager"));
        assertEquals("jdbc:postgresql://127.0.0.1:32101/pqs_seller?currentSchema=pqs",
                SetupPqs.strUrlJdbc(32101, "seller"));
        assertEquals(ports.nPortLedger("seller") + 6, SetupPqs.nPortHealth(ports, "seller"));
        // ABOVE THE SIX PORTS A PARTICIPANT BINDS, below the next participant.
        assertTrue(SetupPqs.nPortHealth(ports, "sv") < ports.nPortLedger("seller"));
    }


    @Test
    void theCantonLineIsReadOffTheStockJarsName() {
        assertEquals("3.8", SetupPqs.strCantonLine(
                Path.of("/x/3.8.1/lib/canton-open-source-3.8.1.jar")));
        assertEquals("3.5", SetupPqs.strCantonLine(Path.of("canton-open-source-3.5.14.jar")));
        assertNull(SetupPqs.strCantonLine(Path.of("/x/canton.jar")));
        assertNull(SetupPqs.strCantonLine(null));
    }


    @Test
    void withoutAScribeTheMockStandsInAndTheCommandIsTheUnits() {
        LocalNetPorts ports = ports();

        PqsSpec spec = SetupPqs.spec("3.8", "seller",
                new PqsInstallations(dirTmp.resolve(".pqs"), dirTmp.resolve(".dpm")));

        assertFalse(spec.isReal());
        assertEquals("3.8", spec.strCantonLine());
        assertEquals("pqs_seller", spec.databaseName());
        assertTrue(spec.strWhyMock() != null && spec.strWhyMock().contains("3.8"),
                spec.strWhyMock());

        ScribeProcess proc = SetupPqs.process(spec, ports, "seller", dirTmp.resolve("work"));
        List<String> lstCommand = proc.command();
        assertTrue(lstCommand.contains("--source-ledger-port=" + ports.nPortLedger("seller")),
                lstCommand.toString());
        assertTrue(lstCommand.contains("--target-postgres-port=" + ports.nPortPostgres()),
                lstCommand.toString());
        assertTrue(lstCommand.contains("--target-postgres-database=pqs_seller"),
                lstCommand.toString());
        assertTrue(lstCommand.contains("--target-postgres-schema=pqs"), lstCommand.toString());
        assertTrue(lstCommand.contains("--health-port=" + (ports.nPortLedger("seller") + 6)),
                lstCommand.toString());
        // THE BUNDLE'S TOKEN, static, and never in a line that is shown.
        assertTrue(lstCommand.contains("--pipeline-oauth-accesstoken"), lstCommand.toString());
        assertTrue(lstCommand.contains(spec.strToken()), lstCommand.toString());
        assertFalse(proc.commandForShell().contains(spec.strToken()));
    }
}
