// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What the loader reads off the ledger's answers, and the marker that keeps
 * a second load out of a network. No participant is called.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:43:39Z
 */
class SetupInitLoaderTest {

    @TempDir
    Path dirTmp;


    @Test
    void aLabelIsTheFirstContractOfItsTemplateWhatEverThePackageId() {
        List<SetupLedger.Created> lstCreated = List.of(
                new SetupLedger.Created("00a1", "1220ff:Registry:Registry"),
                new SetupLedger.Created("00b2", "1220ff:Holding:Holding"),
                new SetupLedger.Created("00c3", "1220ff:Holding:Holding"));

        assertEquals("00b2", SetupInitLoader.createdOf(lstCreated, "Holding:Holding")
                .strContractId());
        assertNull(SetupInitLoader.createdOf(lstCreated, "Allocation:Allocation"));
    }


    @Test
    void aRightsKindAndItsPartyAreRead() throws IOException {
        JsonNode nodeAct = new ObjectMapper().readTree(
                "{\"kind\":{\"CanActAs\":{\"value\":{\"party\":\"alice::1220cc\"}}}}");
        JsonNode nodeAdmin = new ObjectMapper().readTree(
                "{\"kind\":{\"ParticipantAdmin\":{\"value\":{}}}}");

        assertEquals("CanActAs", SetupInitLoader.strKindOf(nodeAct));
        assertEquals("alice::1220cc", SetupInitLoader.strPartyOfRight(nodeAct));
        assertEquals("ParticipantAdmin", SetupInitLoader.strKindOf(nodeAdmin));
        assertNull(SetupInitLoader.strPartyOfRight(nodeAdmin));
    }


    @Test
    void anExportWritesOnlyThePartiesItsUsersReach() {
        // HIS RUN OF 2026-12-17 08:00: every unit hosts `participant::...`, Splice's.
        List<String> lstLocal = List.of("participant::1220f9", "operator::1220f9",
                "smoke-seller::1220f9", "seller-validator::1220f9", "orphan::1220f9");

        assertEquals(List.of("smoke-seller::1220f9"), SetupInitLoader.lstPartyExported(
                lstLocal, java.util.Set.of("smoke-seller::1220f9", "operator::1220f9",
                        "seller-validator::1220f9"),
                java.util.Set.of("seller-validator::1220f9"),
                java.util.Set.of("operator::1220f9")));
    }


    @Test
    void aNetworkWithTheMarkerIsNotLoadedAgain() throws IOException, InterruptedException {
        Path fileMarker = dirTmp.resolve(SetupInit.STR_FILE_LOADED);
        assertNull(SetupInitLoader.strMarker(fileMarker));
        Files.writeString(fileMarker, "source=pontes.init.json\nstate=loaded\n"
                + "ended=2026-12-17T08\\:00\\:00Z\n");
        List<String> lstLine = new ArrayList<>();

        IOException ex = assertThrows(IOException.class, () -> new SetupInitLoader(
                SetupInitTest.SETUP, strUnit -> 1, lstLine::add).load(
                        SetupInit.parse(SetupInitTest.STR_FILE, SetupInitTest.SETUP), null,
                        fileMarker, "again.init.json"));

        assertTrue(ex.getMessage().contains("pontes.init.json loaded 2026-12-17T08:00:00Z"),
                ex.getMessage());
        assertTrue(ex.getMessage().contains("reset to fresh first"), ex.getMessage());
        assertTrue(lstLine.isEmpty(), lstLine.toString());
    }
}
