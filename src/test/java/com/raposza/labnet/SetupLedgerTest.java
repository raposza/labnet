// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The bodies a setup sends to a participant's JSON Ledger API, and what it
 * reads back. Nothing is called.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T06:22:34Z
 */
class SetupLedgerTest {

    @Test
    void aUserIsCreatedWithItsPartyAndBothRightsInOneBody() {
        assertEquals("{\"user\":{\"id\":\"operator\",\"primaryParty\":\"operator::1220ab\"},"
                + "\"rights\":[{\"kind\":{\"CanActAs\":{\"value\":{\"party\":\"operator::1220ab\"}}}},"
                + "{\"kind\":{\"CanReadAs\":{\"value\":{\"party\":\"operator::1220ab\"}}}}]}",
                SetupLedger.strBodyUser("operator", "operator::1220ab"));
    }


    @Test
    void aUsersPrimaryPartyIsReadFromItsRecord() throws IOException {
        assertEquals("operator::1220ab", SetupLedger.strPrimaryPartyIn(
                "{\"user\":{\"id\":\"operator\",\"primaryParty\":\"operator::1220ab\"}}"));
        assertNull(SetupLedger.strPrimaryPartyIn(
                "{\"user\":{\"id\":\"operator\",\"primaryParty\":\"\"}}"));
        assertNull(SetupLedger.strPrimaryPartyIn("{\"user\":{\"id\":\"operator\"}}"));
    }


    @Test
    void aPartyIsAllocatedByItsHint() {
        assertEquals("{\"partyIdHint\":\"operator\"}", SetupLedger.strBodyParty("operator"));
    }


    @Test
    void aPartyIsFoundByItsHintAndNoOtherIs() throws IOException {
        String strJson = "{\"partyDetails\":[{\"party\":\"operator::1220ab\",\"isLocal\":true},"
                + "{\"party\":\"operator2::1220ab\",\"isLocal\":true},"
                + "{\"party\":\"operator::1220ab\",\"isLocal\":true}]}";

        assertEquals(List.of("operator::1220ab"), SetupLedger.lstPartyIn(strJson, "operator"));
        assertEquals(List.of(), SetupLedger.lstPartyIn(strJson, "oper"));
    }
}
