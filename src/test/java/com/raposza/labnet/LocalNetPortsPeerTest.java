// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The sequencer's BFT peer endpoint: the one port of a LabNet that did not
 * follow the block, so a second LabNet on one machine could not bind it -
 * his run of 2026-12-16 14:34, "Failed to bind to address /0.0.0.0:5010".
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:44:41Z
 */
class LocalNetPortsPeerTest {

    private static final String STR_ENDPOINT =
            "canton.sequencers.sequencer.sequencer.config.initial-network.server-endpoint.";

    private static final String STR_ENDPOINT_APP =
            "canton.sequencers.app-sequencer.sequencer.config.initial-network.server-endpoint.";


    private static Map<String, String> mapCanton(int nPortFirst, int nPortUiFirst,
            int nPortPostgres) {
        return LocalNetPorts.ofRoles(List.of("sv", "seller", "buyer"), nPortFirst, nPortUiFirst,
                nPortPostgres).mapOverride(LocalNetRunner.STR_NS_CANTON, "127.0.0.1", false);
    }


    @Test
    void twoBlocksHaveTwoPeerEndpointsAndNeitherIsTheBundles() {
        Map<String, String> mapOne = mapCanton(30010, 31000, 32101);
        Map<String, String> mapTwo = mapCanton(30310, 31300, 32102);

        assertEquals("30018", mapOne.get(STR_ENDPOINT + "port"));
        assertEquals("30018", mapOne.get(STR_ENDPOINT + "external-port"));
        assertEquals("30318", mapTwo.get(STR_ENDPOINT + "port"));
        assertEquals("30318", mapTwo.get(STR_ENDPOINT + "external-port"));
        // NOT EVERY INTERFACE: the host the nodes dial.
        assertEquals("127.0.0.1", mapTwo.get(STR_ENDPOINT + "address"));
    }


    @Test
    void thePortIsNoOtherPortOfTheBlock() {
        LocalNetPorts ports = LocalNetPorts.ofRoles(List.of("sv", "seller", "buyer"), 30010,
                31000, 32101);

        assertFalse(ports.mapPort().containsValue(Integer.valueOf(
                30010 + LocalNetPorts.N_SLOT_PEER)));
        assertFalse(ports.mapPort().containsValue(Integer.valueOf(
                30010 + LocalNetPorts.N_SLOT_PEER_APP)));
    }


    @Test
    void aTopologyWithoutTheAppSynchronizerNamesNoEndpointForIt() {
        assertFalse(mapCanton(30010, 31000, 32101).containsKey(STR_ENDPOINT_APP + "port"));
    }
}
