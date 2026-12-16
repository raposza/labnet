// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The ports of a setup's apps, and that they collide with no node's.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T18:43:17Z, one range for every app 2026-12-16T08:05:25Z
 */
class SetupPortsTest {

    @TempDir
    Path dirTmp;


    private SetupDescription setupExample() throws IOException {
        Path file = dirTmp.resolve("pontes.labnet.json");
        Files.writeString(file, SetupDescriptionTest.STR_EXAMPLE);
        return SetupDescription.read(file);
    }


    /**
     * @param cntApp how many app servers the one unit has
     * @return a setup with that unit and no standalone app
     */
    private SetupDescription setupWithApps(int cntApp) throws IOException {
        StringBuilder sbApps = new StringBuilder();
        for (int idxApp = 0; idxApp < cntApp; idxApp++) {
            sbApps.append(idxApp == 0 ? "" : ",").append("{ \"name\": \"api-").append(idxApp)
                    .append("\", \"jar\": \"a.jar\", \"health\": \"/h\" }");
        }
        Path file = dirTmp.resolve("many.labnet.json");
        Files.writeString(file, "{ \"format\": 2, \"name\": \"many\", \"splice\": \"0.11.0\","
                + " \"web\": { \"domain\": \"many.local\" },"
                + " \"identity\": { \"provider\": \"raposza-oidc\" },"
                + " \"units\": [{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\","
                + " \"apps\": [" + sbApps + "] }] }");
        return SetupDescription.read(file);
    }


    @Test
    void theExamplesAppsAreNumbered() throws IOException {
        SetupPorts ports = SetupPorts.of(setupExample());

        // 30010 + 250 the identity provider, then the standalone apps, then
        // the unit's app servers, each in file order.
        assertEquals(30260, SetupPorts.nPortOidc());
        assertEquals(30261, ports.nPortApp("pontes-bridge"));
        assertEquals(30262, ports.nPortApp("pontes-mock"));
        assertEquals(30263, ports.nPortApp("intermediary-api"));
        assertEquals(30264, ports.nPortApp("intermediary-reports"));
        assertEquals(31230, ports.nPortEntry());
        assertThrows(IllegalArgumentException.class, () -> ports.nPortApp("intermediary"));
    }


    @Test
    void noAppTakesAPortTheNodesTake() throws IOException {
        SetupDescription setup = setupExample();
        SetupPorts ports = SetupPorts.of(setup);
        LocalNetPorts portsNode = LocalNetPorts.ofRoles(setup.lstRole(),
                LocalNetPorts.N_PORT_FIRST_DEFAULT, LocalNetPorts.N_PORT_UI_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_POSTGRES_DEFAULT);

        for (Integer nPort : ports.mapPortApp().values()) {
            assertFalse(portsNode.mapPort().containsValue(nPort), "taken twice: " + nPort);
        }
        assertFalse(portsNode.mapPort().containsValue(Integer.valueOf(ports.nPortEntry())));
        assertFalse(portsNode.mapPort().containsValue(Integer.valueOf(SetupPorts.nPortOidc())));
        assertFalse(ports.mapPortApp().containsValue(Integer.valueOf(SetupPorts.nPortOidc())));
    }


    @Test
    void theOffsetsLieOutsideWhatTheNodeNumberingUses() {
        assertTrue(SetupPorts.N_OFFSET_OIDC > LocalNetPorts.N_SPAN_NODE);
        assertTrue(SetupPorts.N_OFFSET_APP > SetupPorts.N_OFFSET_OIDC);
        assertTrue(SetupPorts.N_OFFSET_ENTRY > LocalNetPorts.N_SPAN_UI);
    }


    @Test
    void aUnitHasAsManyAppServersAsTheFileGivesIt() throws IOException {
        SetupPorts ports = SetupPorts.of(setupWithApps(40));

        assertEquals(40, ports.mapPortApp().size());
        assertEquals(30261, ports.nPortApp("api-0"));
        assertEquals(30300, ports.nPortApp("api-39"));
    }


    @Test
    void aBlockThatWouldLeaveItsThousandIsRefused() throws IOException {
        SetupDescription setup = setupExample();

        assertThrows(IllegalArgumentException.class, () -> SetupPorts.of(setup, 30800, 31000));
        assertThrows(IllegalArgumentException.class, () -> SetupPorts.of(setup, 30010, 31800));
    }
}
