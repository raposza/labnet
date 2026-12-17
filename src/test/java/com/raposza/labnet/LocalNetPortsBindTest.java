// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Where a LabNet's nodes listen: on a block numbering every port of the
 * Canton and the Splice namespace is bound to the host the nodes dial, not
 * to every interface as the bundle states it - ticket labnet-7, his `ss`
 * listing of 2026-12-16 20:34.
 *
 * WHAT THIS SHOWS AND WHAT IT CANNOT: that the override names an address for
 * every port it names. That a node READS the key is shown by the listing of
 * a running LabNet, which no gate has.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T06:26:29Z
 */
class LocalNetPortsBindTest {

    private static final String STR_HOST = "127.0.0.1";


    private static int cntAddress(Map<String, String> map) {
        int cntOut = 0;
        for (String strKey : map.keySet()) {
            if (strKey.endsWith(".address"))
                cntOut++;
        }
        return cntOut;
    }


    /**
     * @param ports a numbering
     * @return how many ports its canton overrides name, each of which has
     *         its address beside it
     */
    private static int cntPortBound(LocalNetPorts ports) {
        Map<String, String> mapCanton = ports.mapOverride("canton", STR_HOST, true);
        int cntPort = 0;
        for (String strKey : mapCanton.keySet()) {
            // EVERY .port OF THE CANTON NAMESPACE IS A PORT A NODE LISTENS ON.
            if (!strKey.endsWith(".port"))
                continue;
            cntPort++;
            String strAddress = strKey.substring(0, strKey.length() - "port".length())
                    + "address";
            assertEquals(STR_HOST, mapCanton.get(strAddress), strAddress);
        }
        assertEquals(cntPort, cntAddress(mapCanton));
        return cntPort;
    }


    @Test
    void everyNodePortIsOverriddenToTheHostOnABlockNumbering() {
        LocalNetPorts ports = LocalNetPorts.ofRoles(List.of("sv", "seller", "buyer"), 30310,
                31300, 32102);

        // FIVE A PARTICIPANT, the sequencer's three and its peer endpoint,
        // the mediator's two.
        assertEquals(3 * 5 + 3 + 1 + 2, cntPortBound(ports));
        Map<String, String> mapCanton = ports.mapOverride("canton", STR_HOST, true);
        assertEquals(STR_HOST, mapCanton.get("canton.participants.seller.ledger-api.address"));
        assertEquals(STR_HOST, mapCanton.get("canton.participants.seller.admin-api.address"));
        assertEquals(STR_HOST,
                mapCanton.get("canton.participants.seller.http-ledger-api.address"));
        assertEquals(STR_HOST, mapCanton.get(
                "canton.participants.sv.monitoring.http-health-server.address"));
        assertEquals(STR_HOST, mapCanton.get(
                "canton.participants.sv.monitoring.grpc-health-server.address"));
        assertEquals(STR_HOST, mapCanton.get("canton.sequencers.sequencer.public-api.address"));
        assertEquals(STR_HOST, mapCanton.get("canton.sequencers.sequencer.admin-api.address"));
        assertEquals(STR_HOST, mapCanton.get(
                "canton.sequencers.sequencer.monitoring.grpc-health-server.address"));
        assertEquals(STR_HOST, mapCanton.get("canton.mediators.mediator.admin-api.address"));
        assertEquals(STR_HOST, mapCanton.get(
                "canton.mediators.mediator.monitoring.grpc-health-server.address"));

        // THE SPLICE NAMESPACE: each validator app, scan and the sv app.
        for (boolean flagAdminClientConfig : new boolean[] { false, true }) {
            Map<String, String> mapSplice = ports.mapOverride("splice", STR_HOST,
                    flagAdminClientConfig);
            for (String strRole : List.of("sv", "seller", "buyer")) {
                assertEquals(STR_HOST, mapSplice.get("canton.validator-apps." + strRole
                        + "-validator_backend.admin-api.address"), strRole);
            }
            assertEquals(STR_HOST,
                    mapSplice.get("canton.scan-apps.scan-app.admin-api.address"));
            assertEquals(STR_HOST, mapSplice.get("canton.sv-apps.sv.admin-api.address"));
            assertEquals(5, cntAddress(mapSplice));
        }

        // WITH THE SECOND SYNCHRONIZER PAIR, the stock three: six more.
        assertEquals(3 * 5 + 2 * (3 + 1 + 2), cntPortBound(LocalNetPorts.ofDefaults()));
    }


    @Test
    void theBundlesOwnNumberingIsLeftAsTheBundleStatesIt() {
        LocalNetPorts ports = LocalNetPorts.ofBundle();

        assertEquals(0, cntAddress(ports.mapOverride("canton", STR_HOST, true)));
        assertEquals(0, cntAddress(ports.mapOverride("splice", STR_HOST, true)));
    }
}
