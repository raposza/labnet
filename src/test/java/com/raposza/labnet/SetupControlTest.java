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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The control interface over HTTP on loopback, against a setup that is not
 * one: what it reports and what it passes on.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T08:15:59Z
 */
class SetupControlTest {

    @TempDir
    Path dirTmp;

    private final List<String> lstActed = new ArrayList<>();
    private final HttpClient client = HttpClient.newHttpClient();
    private SetupControl control;
    private boolean flagApiRunning = true;
    private volatile String strBusyNow;


    @BeforeEach
    void start() throws IOException {
        Path fileLog = dirTmp.resolve("app.log");
        Files.writeString(fileLog, "one\ntwo\nthree\n");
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
                return List.of("sv", "intermediary");
            }


            @Override
            public String strIssuer() {
                return "http://127.0.0.1:30260";
            }


            @Override
            public List<SetupControl.AppState> lstApp() {
                return List.of(
                        new SetupControl.AppState("pontes-mock", null, 30261, true, true, null),
                        new SetupControl.AppState("intermediary-api", "intermediary", 30262,
                                flagApiRunning, flagApiRunning, fileLog));
            }


            @Override
            public List<SetupControl.NodeState> lstNode() {
                return List.of(
                        new SetupControl.NodeState("sv", SetupControl.STR_KIND_PARTICIPANT,
                                30012, true, null, null),
                        new SetupControl.NodeState("raposza-oidc",
                                SetupControl.STR_KIND_IDENTITY, 30260, false,
                                "http://127.0.0.1:30260/ui", fileLog));
            }


            @Override
            public List<SetupControl.PageLink> lstPage() {
                return List.of(new SetupControl.PageLink("Amulet Scan",
                        "http://scan.pontes.local:31230"));
            }


            @Override
            public String strAct(String strVerb, String strApp) {
                lstActed.add(strVerb + " " + strApp);
                flagApiRunning = !SetupControl.STR_VERB_STOP.equals(strVerb);
                return strApp + " " + strVerb + " done";
            }


            @Override
            public List<SetupControl.SnapshotState> lstSnapshot() {
                return List.of(
                        new SetupControl.SnapshotState("founded", "2026-12-16T13:00:00Z", null),
                        new SetupControl.SnapshotState("old", "",
                                "Splice bundle: 0.10.0 -> 0.11.0"));
            }


            @Override
            public String strBusy() {
                return strBusyNow;
            }


            @Override
            public String strLastCycle() {
                return null;
            }


            @Override
            public String strSnapshot(String strVerb, String strName) {
                if (strBusyNow != null)
                    throw new SetupControl.BusyException("busy: " + strBusyNow);
                if (strName.isBlank())
                    throw new IllegalArgumentException("a snapshot needs a name");
                lstActed.add("snapshot " + strVerb + " " + strName);
                return strName + " " + strVerb;
            }
        }, 0);
        control.start();
    }


    @AfterEach
    void stop() {
        control.stop();
    }


    private HttpResponse<String> send(String strMethod, String strPath)
            throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + control.nPortBound() + strPath))
                .method(strMethod, HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
    }


    /**
     * @param strPath the path of a POST
     * @param arrHeader the request's headers: name, value, name, value
     * @return the answer's status
     */
    private int nPost(String strPath, String... arrHeader)
            throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + control.nPortBound() + strPath))
                .headers(arrHeader).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString()).statusCode();
    }


    @Test
    void aPostFromAnotherOriginIsRefused() throws IOException, InterruptedException {
        String strStop = "/api/apps/intermediary-api/stop";

        assertEquals(403, nPost(strStop, "Origin", "http://evil.example"));
        assertEquals(403, nPost(strStop, "Origin", "null"));
        assertEquals(403, nPost(strStop, "Sec-Fetch-Site", "cross-site"));
        assertEquals(403, nPost(strStop, "Sec-Fetch-Site", "same-site"));
        // THE RIGHT ORIGIN DOES NOT OUTWEIGH WHAT THE BROWSER SAYS OF THE SITE.
        assertEquals(403, nPost(strStop, "Origin", "http://127.0.0.1:" + control.nPortBound(),
                "Sec-Fetch-Site", "cross-site"));
        assertEquals(403, nPost("/api/snapshots/founded/restore", "Origin",
                "http://evil.example"));
        assertEquals(403, nPost("/api/snapshots/old/delete", "Origin", "http://evil.example"));
        // BEHIND THE ENTRY POINT: another host of the same domain is another origin.
        assertEquals(403, nPost(strStop, "Origin", "http://seller.pontes.local:31230",
                LocalNetWeb.STR_HEADER_FORWARDED_HOST, "labnet.pontes.local:31230"));
        assertTrue(lstActed.isEmpty(), lstActed.toString());
        // A GET IS LEFT AS IT IS.
        assertEquals(200, client.send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + control.nPortBound() + "/api/setup"))
                .header("Origin", "http://evil.example").GET().build(),
                HttpResponse.BodyHandlers.ofString()).statusCode());
    }


    @Test
    void aPostFromThePagesOwnOriginAndOneWithoutAnOriginAreTaken()
            throws IOException, InterruptedException {
        String strOwn = "http://127.0.0.1:" + control.nPortBound();

        // WITHOUT AN ORIGIN: curl, the Sandbox GUI as a client.
        assertEquals(200, send("POST", "/api/apps/intermediary-api/stop").statusCode());
        // THE PAGE'S OWN fetch, straight on the loopback port.
        assertEquals(200, nPost("/api/apps/intermediary-api/start", "Origin", strOwn,
                "Sec-Fetch-Site", "same-origin"));
        assertEquals(200, nPost("/api/apps/intermediary-api/restart", "Origin",
                strOwn.toUpperCase(java.util.Locale.ROOT)));
        // AND BEHIND THE ENTRY POINT, which states the host it was asked for.
        assertEquals(200, nPost("/api/snapshots/old/delete", "Origin",
                "http://labnet.pontes.local:31230", LocalNetWeb.STR_HEADER_FORWARDED_HOST,
                "labnet.pontes.local:31230"));
        assertEquals(List.of("stop intermediary-api", "start intermediary-api",
                "restart intermediary-api", "snapshot delete old"), lstActed);
    }


    @Test
    void theSetupIsReportedWithItsApps() throws IOException, InterruptedException {
        HttpResponse<String> response = send("GET", "/api/setup");

        assertEquals(200, response.statusCode());
        JsonNode node = new ObjectMapper().readTree(response.body());
        assertEquals("pontes", node.get("name").asText());
        assertEquals("0.11.0", node.get("splice").asText());
        assertEquals("intermediary", node.get("participants").get(1).asText());
        assertEquals("http://127.0.0.1:30260", node.get("identity").get("issuer").asText());
        assertEquals(2, node.get("apps").size());
        assertTrue(node.get("apps").get(0).get("unit").isNull());
        JsonNode nodeApi = node.get("apps").get(1);
        assertEquals("intermediary-api", nodeApi.get("name").asText());
        assertEquals("intermediary", nodeApi.get("unit").asText());
        assertEquals(30262, nodeApi.get("port").asInt());
        assertTrue(nodeApi.get("running").asBoolean());
        assertTrue(nodeApi.get("healthy").asBoolean());
    }


    @Test
    void theParticipantsAndTheProviderAreReportedAndThePagesListed()
            throws IOException, InterruptedException {
        JsonNode node = new ObjectMapper().readTree(send("GET", "/api/setup").body());

        assertEquals(2, node.get("nodes").size());
        JsonNode nodeSv = node.get("nodes").get(0);
        assertEquals("sv", nodeSv.get("name").asText());
        assertEquals("participant", nodeSv.get("kind").asText());
        assertEquals(30012, nodeSv.get("port").asInt());
        assertTrue(nodeSv.get("healthy").asBoolean());
        assertTrue(nodeSv.get("url").isNull());
        assertEquals(false, nodeSv.get("log").asBoolean());
        assertEquals("Amulet Scan", node.get("pages").get(0).get("title").asText());
        assertEquals("http://scan.pontes.local:31230",
                node.get("pages").get(0).get("url").asText());

        JsonNode nodeOidc = new ObjectMapper().readTree(
                send("GET", "/api/nodes/raposza-oidc").body());
        assertEquals("identity", nodeOidc.get("kind").asText());
        assertEquals(false, nodeOidc.get("healthy").asBoolean());
        assertEquals("http://127.0.0.1:30260/ui", nodeOidc.get("url").asText());
        assertTrue(nodeOidc.get("log").asBoolean());
        assertEquals(2, new ObjectMapper().readTree(send("GET", "/api/nodes").body()).size());
        assertEquals("three\n", send("GET", "/api/nodes/raposza-oidc/log?lines=1").body());
        // A NODE WITHOUT A LOG OF ITS OWN has an empty one; one that is not there is refused.
        assertEquals("", send("GET", "/api/nodes/sv/log").body());
        assertEquals(404, send("GET", "/api/nodes/nobody").statusCode());
        assertEquals(405, send("POST", "/api/nodes/sv/stop").statusCode());
    }


    @Test
    void oneAppIsStoppedOnItsOwnAndReportedStopped() throws IOException, InterruptedException {
        HttpResponse<String> response = send("POST", "/api/apps/intermediary-api/stop");

        assertEquals(200, response.statusCode());
        assertEquals(List.of("stop intermediary-api"), lstActed);
        JsonNode node = new ObjectMapper().readTree(response.body());
        assertEquals("intermediary-api stop done", node.get("result").asText());
        assertEquals(false, node.get("app").get("running").asBoolean());
        // AND THE OTHER APP WAS NOT TOUCHED.
        node = new ObjectMapper().readTree(send("GET", "/api/apps/pontes-mock").body());
        assertTrue(node.get("running").asBoolean());
    }


    @Test
    void anAppsLogIsItsLastLines() throws IOException, InterruptedException {
        HttpResponse<String> response = send("GET", "/api/apps/intermediary-api/log?lines=2");

        assertEquals(200, response.statusCode());
        assertEquals("two\nthree\n", response.body());
        // AN APP WITHOUT A LOG YET has an empty one.
        assertEquals("", send("GET", "/api/apps/pontes-mock/log").body());
    }


    @Test
    void whatIsNotThereIsRefused() throws IOException, InterruptedException {
        assertEquals(404, send("GET", "/api/apps/nobody").statusCode());
        assertEquals(404, send("POST", "/api/apps/..%2F..%2Fetc/stop").statusCode());
        assertEquals(405, send("GET", "/api/apps/intermediary-api/stop").statusCode());
        assertEquals(405, send("POST", "/api/apps/intermediary-api/delete").statusCode());
        assertEquals(404, send("GET", "/nothing").statusCode());
        assertTrue(lstActed.isEmpty());
    }


    @Test
    void thePageIsServed() throws IOException, InterruptedException {
        HttpResponse<String> response = send("GET", "/");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("/api/setup"));
        assertTrue(response.body().contains("/raposza/tokens.css"));
        // ONE CENTRED COLUMN OF LIMITED WIDTH - raposza-design's guideline, section 3.
        assertTrue(response.body().contains(
                "body { margin: 0 auto; max-width: var(--rz-page-width"));
        assertTrue(response.body().contains("button:disabled"));
    }


    @Test
    void theDesignPackagesFilesAreServedFromTheClasspathAndNothingElseIs()
            throws IOException, InterruptedException {
        HttpResponse<String> response = send("GET", "/raposza/tokens.css");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("--rz-accent"), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("")
                .startsWith("text/css"));
        assertEquals(200, send("GET", "/raposza/fonts.css").statusCode());
        assertEquals(200, send("GET", "/raposza/logo/raposza_main.svg").statusCode());
        assertEquals(200, send("GET", "/raposza/fonts/InterVariable.woff2").statusCode());
        assertEquals(404, send("GET", "/raposza/nothing.css").statusCode());
        assertEquals(404, send("GET", "/raposza/Tokens.class").statusCode());
        assertEquals(404, send("GET", "/raposza/%2e%2e/%2e%2e/MANIFEST.MF").statusCode());
    }


    @Test
    void snapshotsAreListedTakenResetToAndDeletedAndRefusedWhileBusy()
            throws IOException, InterruptedException {
        JsonNode node = new ObjectMapper().readTree(send("GET", "/api/setup").body());

        assertEquals(2, node.get("snapshots").size());
        assertTrue(node.get("busy").isNull());
        assertTrue(node.get("last").isNull());
        assertEquals("founded", node.get("snapshots").get(0).get("name").asText());
        assertTrue(node.get("snapshots").get(0).get("usable").asBoolean());
        assertTrue(node.get("snapshots").get(0).get("why").isNull());
        assertEquals(false, node.get("snapshots").get(1).get("usable").asBoolean());
        assertTrue(node.get("snapshots").get(1).get("why").asText().contains("Splice bundle"));
        assertEquals(2, new ObjectMapper().readTree(send("GET", "/api/snapshots").body()).size());

        assertEquals(202, send("POST", "/api/snapshots/before-trade/save").statusCode());
        assertEquals(202, send("POST", "/api/snapshots/founded/restore").statusCode());
        assertEquals(200, send("POST", "/api/snapshots/old/delete").statusCode());
        assertEquals(List.of("snapshot save before-trade", "snapshot restore founded",
                "snapshot delete old"), lstActed);

        // WHAT IS NOT THERE, NOT A VERB, NOT A NAME.
        assertEquals(404, send("POST", "/api/snapshots/nobody/restore").statusCode());
        assertEquals(404, send("POST", "/api/snapshots/nobody/delete").statusCode());
        assertEquals(405, send("GET", "/api/snapshots/founded/restore").statusCode());
        assertEquals(405, send("POST", "/api/snapshots/founded/rename").statusCode());
        assertEquals(400, send("POST", "/api/snapshots/%20/save").statusCode());

        // ONE CYCLE AT A TIME.
        strBusyNow = "saving the snapshot before-trade";
        assertEquals(409, send("POST", "/api/snapshots/another/save").statusCode());
        assertEquals("saving the snapshot before-trade", new ObjectMapper().readTree(
                send("GET", "/api/setup").body()).get("busy").asText());
        assertEquals(3, lstActed.size());
    }
}
