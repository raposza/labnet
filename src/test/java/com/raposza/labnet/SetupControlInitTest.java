// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Reset to fresh, an init file loaded and one exported, through the control
 * interface on loopback, against a setup that is not one.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:43:39Z
 */
class SetupControlInitTest {

    private final List<String> lstActed = new ArrayList<>();
    private final HttpClient client = HttpClient.newHttpClient();
    private SetupControl control;
    private volatile String strInitNow;


    @BeforeEach
    void start() throws IOException {
        control = new SetupControl(new SetupControl.Target() {

            @Override
            public String strName() {
                return "pontes";
            }


            @Override
            public String strSplice() {
                return "0.11.0";
            }


            @Override
            public List<String> lstParticipant() {
                return List.of("sv", "seller");
            }


            @Override
            public String strIssuer() {
                return null;
            }


            @Override
            public List<SetupControl.AppState> lstApp() {
                return List.of();
            }


            @Override
            public List<SetupControl.NodeState> lstNode() {
                return List.of();
            }


            @Override
            public List<SetupControl.PageLink> lstPage() {
                return List.of();
            }


            @Override
            public String strAct(String strVerb, String strApp) {
                throw new IllegalArgumentException("no app is named " + strApp);
            }


            @Override
            public List<SetupControl.SnapshotState> lstSnapshot() {
                return List.of();
            }


            @Override
            public String strBusy() {
                return null;
            }


            @Override
            public String strLastCycle() {
                return null;
            }


            @Override
            public String strSnapshot(String strVerb, String strName) {
                throw new IllegalArgumentException("no snapshot is named " + strName);
            }


            @Override
            public String strFresh() {
                lstActed.add("fresh");
                return "resetting to fresh";
            }


            @Override
            public String strLoad(String strJson, String strSource) {
                if (!strJson.startsWith("{"))
                    throw new IllegalArgumentException("not JSON");
                lstActed.add("load " + strSource + " " + strJson);
                strInitNow = strSource + " loading";
                return "loading the init file " + strSource;
            }


            @Override
            public String strExport() {
                return "{\"format\":1}";
            }


            @Override
            public String strInit() {
                return strInitNow;
            }
        }, 0);
        control.start();
    }


    @AfterEach
    void stop() {
        control.stop();
    }


    private HttpResponse<String> send(String strMethod, String strPath, String strBody,
            String... arrHeader) throws IOException, InterruptedException {
        HttpRequest.Builder bld = HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + control.nPortBound() + strPath))
                .method(strMethod, strBody == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(strBody));
        if (arrHeader.length > 0)
            bld.headers(arrHeader);
        return client.send(bld.build(), HttpResponse.BodyHandlers.ofString());
    }


    @Test
    void aResetToFreshIsStartedByAPostAndNothingElse() throws IOException, InterruptedException {
        assertEquals(405, send("GET", "/api/fresh", null).statusCode());
        assertEquals(403, send("POST", "/api/fresh", null, "Origin", "http://evil.example")
                .statusCode());
        assertTrue(lstActed.isEmpty(), lstActed.toString());

        HttpResponse<String> response = send("POST", "/api/fresh", null);

        assertEquals(202, response.statusCode());
        assertEquals("resetting to fresh",
                new ObjectMapper().readTree(response.body()).get("result").asText());
        assertEquals(List.of("fresh"), lstActed);
    }


    @Test
    void anInitFileIsLoadedFromThePostsBodyUnderItsName()
            throws IOException, InterruptedException {
        assertTrue(new ObjectMapper().readTree(send("GET", "/api/setup", null).body())
                .get("init").isNull());

        HttpResponse<String> response = send("POST", "/api/init?name=pontes%20demo.init.json",
                "{\"format\":1}");

        assertEquals(202, response.statusCode());
        assertEquals(List.of("load pontes demo.init.json {\"format\":1}"), lstActed);
        JsonNode nodeSetup = new ObjectMapper().readTree(send("GET", "/api/setup", null).body());
        assertEquals("pontes demo.init.json loading", nodeSetup.get("init").asText());
        // WHAT DOES NOT FIT IS 400, FROM ANOTHER ORIGIN 403, AND NOTHING MORE IS LOADED.
        assertEquals(400, send("POST", "/api/init", "parties: none").statusCode());
        assertEquals(403, send("POST", "/api/init", "{}", "Origin", "http://evil.example")
                .statusCode());
        assertEquals(1, lstActed.size());
    }


    @Test
    void anExportIsAFileToSaveNamedAsTheSetup() throws IOException, InterruptedException {
        HttpResponse<String> response = send("GET", "/api/init", null);

        assertEquals(200, response.statusCode());
        assertEquals("{\"format\":1}", response.body());
        assertEquals("attachment; filename=\"pontes.init.json\"",
                response.headers().firstValue("Content-Disposition").orElse(""));
        assertEquals(405, send("PUT", "/api/init", "{}").statusCode());
    }


    @Test
    void anUploadsNameIsKeptWithoutControlCharactersAndCut() {
        assertEquals(SetupControl.STR_SOURCE_DEFAULT, SetupControl.strSourceOf(null));
        assertEquals(SetupControl.STR_SOURCE_DEFAULT, SetupControl.strSourceOf("other=1"));
        assertEquals("a.init.json", SetupControl.strSourceOf("x=1&name=a%0A.init.json"));
        assertEquals(128, SetupControl.strSourceOf("name=" + "n".repeat(300)).length());
        assertEquals(SetupControl.STR_SOURCE_DEFAULT, SetupControl.strSourceOf("name=%zz"));
    }
}
