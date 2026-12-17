// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The bodies of the init file's calls, and what is read back. Nothing is
 * called.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:43:39Z
 */
class SetupLedgerInitTest {

    private final ObjectMapper mapper = new ObjectMapper();


    @Test
    void aCommandIsSubmittedAsItsUserForItsParties() throws IOException {
        JsonNode nodeCreate = SetupLedger.nodeCreate("#raposza-token-registry:Registry:Registry",
                mapper.readTree("{\"admin\":\"registry::1220aa\"}"));

        assertEquals(mapper.readTree("{\"commands\":{\"commandId\":\"c1\",\"userId\":\"registrar\","
                + "\"actAs\":[\"registry::1220aa\"],\"commands\":[{\"CreateCommand\":{"
                + "\"templateId\":\"#raposza-token-registry:Registry:Registry\","
                + "\"createArguments\":{\"admin\":\"registry::1220aa\"}}}]}}"),
                mapper.readTree(SetupLedger.strBodySubmit("c1", "registrar",
                        List.of("registry::1220aa"), nodeCreate)));
        assertEquals(mapper.readTree("{\"ExerciseCommand\":{\"templateId\":\"1220ff:Registry:Registry\","
                + "\"contractId\":\"00a1\",\"choice\":\"Mint\",\"choiceArgument\":{}}}"),
                SetupLedger.nodeExercise("1220ff:Registry:Registry", "00a1", "Mint",
                        mapper.createObjectNode()));
    }


    @Test
    void theCreatedContractsAreReadFromTheTransactionAndNotTheArchived() throws IOException {
        List<SetupLedger.Created> lstCreated = SetupLedger.lstCreatedIn("{\"transaction\":{"
                + "\"events\":[{\"ArchivedEvent\":{\"contractId\":\"00a1\","
                + "\"templateId\":\"1220ff:Registry:Registry\"}},"
                + "{\"CreatedEvent\":{\"contractId\":\"00b2\",\"templateId\":\"1220ff:Holding:Holding\"}}]}}");

        assertEquals(List.of(new SetupLedger.Created("00b2", "1220ff:Holding:Holding")),
                lstCreated);
    }


    @Test
    void aUserOfTheInitFileGetsExactlyTheRightsItStates() {
        assertEquals("{\"user\":{\"id\":\"registrar\",\"primaryParty\":\"registry::1220aa\"},"
                + "\"rights\":[{\"kind\":{\"CanActAs\":{\"value\":{\"party\":\"registry::1220aa\"}}}},"
                + "{\"kind\":{\"CanReadAs\":{\"value\":{\"party\":\"operator::1220bb\"}}}}]}",
                SetupLedger.strBodyUser("registrar", "registry::1220aa",
                        List.of("registry::1220aa"), List.of("operator::1220bb")));
    }


    @Test
    void onlyTheParticipantsOwnPartiesAreListed() throws IOException {
        List<JsonNode> lstDetails = new ArrayList<>();
        for (JsonNode node : mapper.readTree("[{\"party\":\"alice::1220cc\",\"isLocal\":true},"
                + "{\"party\":\"bob::1220dd\",\"isLocal\":false},"
                + "{\"party\":\"alice::1220cc\",\"isLocal\":true},{\"party\":\"carol::1220ee\"}]")) {
            lstDetails.add(node);
        }

        assertEquals(List.of("alice::1220cc"), SetupLedger.lstPartyLocalIn(lstDetails));
    }
}
