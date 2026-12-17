// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The init file, format 1: what is read, what is refused before anything is
 * sent, and the ids put in place of the names. Nothing is called.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:43:39Z
 */
class SetupInitTest {

    /** Two units of the Pontes setup, each with the description's `operator`. */
    static final SetupDescription SETUP = new SetupDescription(Path.of("pontes.labnet.json"),
            "pontes", "0.11.0", "pontes.local", "raposza-oidc", List.of(
                    new SetupDescription.Unit("seller", 1, "deliverable", false, List.of(),
                            List.of("operator"), List.of(new SetupDescription.App("seller-app",
                                    Path.of("/apps/seller-app.jar"), "/actuator/health",
                                    "operator", List.of(), Map.of(), Map.of())), null),
                    new SetupDescription.Unit("intermediary", 3, "deliverable", true,
                            List.of(), List.of("operator"), List.of(), null)),
            List.of());

    static final String STR_FILE = """
            {
              "format": 1,
              "parties": [
                { "unit": "intermediary", "hint": "registry" },
                { "unit": "seller", "hint": "alice" }
              ],
              "users": [
                { "unit": "seller", "id": "alice", "party": "alice" },
                { "unit": "intermediary", "id": "registrar", "party": "registry",
                  "readAs": ["intermediary/operator"] }
              ],
              "steps": [
                { "unit": "intermediary", "user": "registrar",
                  "create": "#raposza-token-registry:Registry:Registry",
                  "args": { "admin": "@registry", "note": "@@as written",
                            "owners": ["@seller/operator", "@alice"] },
                  "label": "registry" },
                { "unit": "intermediary", "user": "registrar", "exercise": "registry",
                  "choice": "Mint", "args": { "on": "#registry", "tag": "##7" },
                  "created": { "holding": "Holding:Holding" } }
              ]
            }
            """;


    @Test
    void aFileOfPartiesUsersAndStepsIsRead() {
        SetupInit init = SetupInit.parse(STR_FILE, SETUP);

        assertEquals(List.of(new SetupInit.Party("intermediary", "registry"),
                new SetupInit.Party("seller", "alice")), init.lstParty());
        SetupInit.User userAlice = init.lstUser().get(0);
        assertEquals("alice", userAlice.strParty());
        // NO actAs WRITTEN IS ITS PRIMARY PARTY; NO readAs IS NONE.
        assertEquals(List.of("alice"), userAlice.lstActAs());
        assertEquals(List.of(), userAlice.lstReadAs());
        assertEquals(List.of("intermediary/operator"), init.lstUser().get(1).lstReadAs());
        SetupInit.Step stepCreate = init.lstStep().get(0);
        assertTrue(stepCreate.isCreate());
        assertEquals("registry", stepCreate.strLabel());
        SetupInit.Step stepExercise = init.lstStep().get(1);
        assertEquals("registry", stepExercise.strExercise());
        assertEquals("Mint", stepExercise.strChoice());
        assertNull(stepExercise.strTemplate());
        assertEquals(Map.of("holding", "Holding:Holding"), stepExercise.mapCreated());
    }


    @Test
    void theIdsArePutInPlaceOfTheNamesAndADoubledSignIsKeptOnce() throws IOException {
        SetupInit init = SetupInit.parse(STR_FILE, SETUP);
        Map<String, String> mapParty = Map.of("registry", "registry::1220aa",
                "seller/operator", "operator::1220bb", "alice", "alice::1220cc");

        assertEquals(new ObjectMapper().readTree("{\"admin\":\"registry::1220aa\","
                + "\"note\":\"@as written\",\"owners\":[\"operator::1220bb\",\"alice::1220cc\"]}"),
                SetupInit.nodeResolved(init.lstStep().get(0).nodeArgs(), mapParty, Map.of()));
        assertEquals(new ObjectMapper().readTree("{\"on\":\"00ab\",\"tag\":\"#7\"}"),
                SetupInit.nodeResolved(init.lstStep().get(1).nodeArgs(), mapParty,
                        Map.of("registry", "00ab")));
        // AS WRITTEN IS LEFT AS WRITTEN.
        assertEquals("@registry", init.lstStep().get(0).nodeArgs().get("admin").asText());
    }


    @Test
    void whatDoesNotResolveIsRefusedBeforeAnythingIsSent() {
        assertRefused("steps[0].args.admin: no party nobody",
                STR_FILE.replace("\"@registry\"", "\"@nobody\""));
        assertRefused("steps[1]: no earlier step makes the contract holding",
                STR_FILE.replace("\"exercise\": \"registry\"", "\"exercise\": \"holding\""));
        assertRefused("users[1].readAs: seller/operator is on seller, not on intermediary",
                STR_FILE.replace("\"intermediary/operator\"", "\"seller/operator\""));
        assertRefused("is the party of the description's user operator on seller",
                STR_FILE.replace("\"hint\": \"alice\"", "\"hint\": \"operator\""));
        assertRefused("seller-app is a user the description file makes on seller",
                STR_FILE.replace("\"id\": \"alice\"", "\"id\": \"seller-app\""));
        assertRefused("no unit buyer in the setup",
                STR_FILE.replace("{ \"unit\": \"seller\", \"hint\"", "{ \"unit\": \"buyer\", \"hint\""));
        assertRefused("create is #<package name>:<Module>:<Entity>",
                STR_FILE.replace("#raposza-token-registry:Registry:Registry", "Registry"));
        assertRefused("format: 1 is the one read", STR_FILE.replace("\"format\": 1", "\"format\": 2"));
        assertRefused("extra is not a key of format 1", "{\"format\": 1, \"extra\": []}");
        assertRefused("not JSON", "parties: none");
    }


    private static void assertRefused(String strExpected, String strJson) {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupInit.parse(strJson, SETUP));
        assertTrue(ex.getMessage().contains(strExpected), ex.getMessage());
    }
}
