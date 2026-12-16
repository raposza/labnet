// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * One participant's JSON Ledger API, for what a setup puts on a unit's
 * participant: its DARs and its users.
 *
 * THE BUNDLE'S OWN TOKEN, {@link LocalNetToken}: the participant's admin user
 * and the audience its HS256 verifier demands. So no gRPC client enters the
 * build - his OK of 2026-12-15, labnet-3.
 *
 * THE CALLS ARE RAPOSZA TECH'S, measured there on 2026-09-22 (`PharmaLedger`,
 * `rights_probe.py`, `user_probe.py`) and the same in the JSON Ledger API
 * reference as updated for 3.8, read 2026-12-16:
 *
 * <pre>
 *   POST /v2/dars?vetAllPackages=true   the archive, application/octet-stream
 *   POST /v2/parties                    {"partyIdHint": ...}
 *   POST /v2/users                      {"user": {"id", "primaryParty"}, "rights": [...]}
 *   GET  /v2/users/&lt;id&gt;                 200 when the user exists; its
 *                                       `primaryParty` is read from it
 * </pre>
 *
 * AN APP SERVER'S OWN USER, format 2, section 8, is a second user on a
 * party that exists: {@link #strPartyOf} and {@link #createUserOn}.
 *
 * NOT MEASURED ON CANTON 3.8.1 by this class: no gate starts a stack.
 *
 * A USER'S PARTY HINT IS THE USER'S NAME, as the description file writes it.
 * It ends up in a party id and never changes after a founding.
 *
 * A SECOND START CHANGES NOTHING: a user that exists is left as it is, and
 * a DAR uploaded again is the participant's to recognise.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T06:22:34Z, a user on an existing party
 * 2026-12-16T12:40:29Z
 */
public final class SetupLedger {

    public static final String STR_PATH_DARS = "/v2/dars?vetAllPackages=true";

    public static final String STR_PATH_PARTIES = "/v2/parties";

    public static final String STR_PATH_USERS = "/v2/users";

    private static final Duration TIMEOUT_CONNECT = Duration.ofSeconds(10);

    private static final Duration TIMEOUT_CALL = Duration.ofSeconds(120);

    private static final Duration TIMEOUT_UPLOAD = Duration.ofSeconds(300);

    private static final long N_MS_RETRY = 2000L;

    private static final int N_CHARS_ERROR = 400;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT_CONNECT).build();

    private final String strBase;

    private final String strToken;


    /**
     * @param strBase the participant's JSON Ledger API, no trailing slash
     * @param strToken the bearer token of a participant admin
     */
    public SetupLedger(String strBase, String strToken) {
        if (strBase == null || strBase.isBlank())
            throw new IllegalArgumentException("a base url is required");
        this.strBase = strBase;
        this.strToken = strToken;
    }


    /**
     * @param nPortJson a participant's JSON Ledger API port
     * @return that participant, asked as the bundle's own admin user
     */
    public static SetupLedger ofBundle(int nPortJson) {
        return new SetupLedger("http://" + LocalNetRunner.STR_HOST + ":" + nPortJson,
                LocalNetToken.mint(LocalNetToken.STR_SUBJECT_LEDGER, LocalNetToken.STR_AUDIENCE));
    }


    /**
     * A PARTICIPANT THAT LISTENS HAS NOT NECESSARILY JOINED - Tech's
     * measurement of 2026-09-22: uploads and allocations are refused until
     * the synchronizer is connected. The party list is refused by the same
     * condition and changes nothing.
     *
     * @param timeout how long to keep asking
     * @throws IOException the last refusal, when the time is up
     * @throws InterruptedException when interrupted
     */
    public void awaitJoined(Duration timeout) throws IOException, InterruptedException {
        long nMsEnd = System.currentTimeMillis() + timeout.toMillis();
        IOException exLast = null;
        while (exLast == null || System.currentTimeMillis() < nMsEnd) {
            try {
                strSend("GET", STR_PATH_PARTIES, null, null, TIMEOUT_CALL);
                return;
            }
            catch (IOException ex) {
                exLast = ex;
                Thread.sleep(N_MS_RETRY);
            }
        }
        throw exLast;
    }


    /**
     * @param fileDar the archive
     * @throws IOException when it cannot be read or the participant refuses it
     * @throws InterruptedException when interrupted
     */
    public void uploadDar(Path fileDar) throws IOException, InterruptedException {
        strSend("POST", STR_PATH_DARS, Files.readAllBytes(fileDar), "application/octet-stream",
                TIMEOUT_UPLOAD);
    }


    /**
     * @param strUser a ledger user's id
     * @return whether the participant has that user
     * @throws IOException when the participant cannot be reached
     * @throws InterruptedException when interrupted
     */
    public boolean isUser(String strUser) throws IOException, InterruptedException {
        HttpResponse<String> response = response("GET",
                STR_PATH_USERS + "/" + URLEncoder.encode(strUser, StandardCharsets.UTF_8), null,
                null, TIMEOUT_CALL);
        return response.statusCode() == 200;
    }


    /**
     * Creates a user with a party of its own, unless the user exists.
     *
     * THE PARTY FIRST, then the user with it as primary party and the rights
     * to act and read as it, in the one call that Tech measured to honour
     * `rights`. A party left behind by a start that died between the two
     * calls is found again by its hint and used.
     *
     * @param strUser the user's id, which is also its party hint
     * @return the party id when the user was created, null when it existed
     * @throws IOException when the participant refuses
     * @throws InterruptedException when interrupted
     */
    public String strCreateUser(String strUser) throws IOException, InterruptedException {
        if (isUser(strUser))
            return null;
        String strParty = strAllocate(strUser);
        strSend("POST", STR_PATH_USERS, strBodyUser(strUser, strParty)
                .getBytes(StandardCharsets.UTF_8), "application/json", TIMEOUT_CALL);
        return strParty;
    }


    /**
     * @param strUser a ledger user's id
     * @return its primary party, or null when the participant has no such
     *         user or the user has no primary party
     * @throws IOException when the participant cannot be reached
     * @throws InterruptedException when interrupted
     */
    public String strPartyOf(String strUser) throws IOException, InterruptedException {
        HttpResponse<String> response = response("GET",
                STR_PATH_USERS + "/" + URLEncoder.encode(strUser, StandardCharsets.UTF_8), null,
                null, TIMEOUT_CALL);
        if (response.statusCode() != 200)
            return null;
        return strPrimaryPartyIn(response.body());
    }


    /**
     * Creates a user on a party that exists, with that party as its primary
     * party and the rights to act and read as it, unless the user exists.
     *
     * @param strUser the user's id
     * @param strParty the party it acts as
     * @return whether it was created; false when it existed and was left
     * @throws IOException when the participant refuses
     * @throws InterruptedException when interrupted
     */
    public boolean createUserOn(String strUser, String strParty)
            throws IOException, InterruptedException {
        if (isUser(strUser))
            return false;
        strSend("POST", STR_PATH_USERS, strBodyUser(strUser, strParty)
                .getBytes(StandardCharsets.UTF_8), "application/json", TIMEOUT_CALL);
        return true;
    }


    /**
     * @param strJson what `GET /v2/users/<id>` answered
     * @return the `primaryParty` it carries, or null for none or a blank
     */
    static String strPrimaryPartyIn(String strJson) throws IOException {
        JsonNode nodeParty = MAPPER.readTree(strJson).findValue("primaryParty");
        String strParty = nodeParty == null ? "" : nodeParty.asText("");
        return strParty.isBlank() ? null : strParty;
    }


    /**
     * @param strHint the party hint
     * @return the party id: allocated now, or the one party the participant
     *         already lists under that hint
     */
    private String strAllocate(String strHint) throws IOException, InterruptedException {
        try {
            String strOut = strSend("POST", STR_PATH_PARTIES, strBodyParty(strHint)
                    .getBytes(StandardCharsets.UTF_8), "application/json", TIMEOUT_CALL);
            List<String> lstParty = lstPartyIn(strOut, strHint);
            if (lstParty.size() != 1)
                throw new IOException("no party in the allocation response: "
                        + strShort(strOut));
            return lstParty.get(0);
        }
        catch (IOException ex) {
            List<String> lstParty = lstPartyIn(
                    strSend("GET", STR_PATH_PARTIES, null, null, TIMEOUT_CALL), strHint);
            if (lstParty.size() == 1)
                return lstParty.get(0);
            throw ex;
        }
    }


    /**
     * @param strHint a party hint
     * @return the body `POST /v2/parties` takes
     */
    static String strBodyParty(String strHint) {
        ObjectNode nodeRoot = MAPPER.createObjectNode();
        nodeRoot.put("partyIdHint", strHint);
        return nodeRoot.toString();
    }


    /**
     * THE `user` WRAPPER IS REQUIRED and a right's `kind` is an object keyed
     * by its name - Tech's `user_probe.py` Q2 and `rights_probe.py` R3.
     *
     * @param strUser the user's id
     * @param strParty its primary party
     * @return the body `POST /v2/users` takes
     */
    static String strBodyUser(String strUser, String strParty) {
        ObjectNode nodeRoot = MAPPER.createObjectNode();
        ObjectNode nodeUser = nodeRoot.putObject("user");
        nodeUser.put("id", strUser);
        nodeUser.put("primaryParty", strParty);
        ArrayNode nodeRights = nodeRoot.putArray("rights");
        for (String strKind : List.of("CanActAs", "CanReadAs")) {
            nodeRights.addObject().putObject("kind").putObject(strKind).putObject("value")
                    .put("party", strParty);
        }
        return nodeRoot.toString();
    }


    /**
     * @param strJson a response that carries party ids under `party`
     * @param strHint a party hint
     * @return every party id of that hint, `<hint>::<namespace>`, each once
     */
    static List<String> lstPartyIn(String strJson, String strHint) throws IOException {
        List<String> lstOut = new ArrayList<>();
        for (JsonNode nodeParty : MAPPER.readTree(strJson).findValues("party")) {
            String strParty = nodeParty.asText("");
            if (strParty.startsWith(strHint + "::") && !lstOut.contains(strParty))
                lstOut.add(strParty);
        }
        return lstOut;
    }


    private String strSend(String strMethod, String strPath, byte[] arrBody, String strType,
            Duration timeout) throws IOException, InterruptedException {
        HttpResponse<String> response = response(strMethod, strPath, arrBody, strType, timeout);
        if (response.statusCode() / 100 != 2)
            throw new IOException(strMethod + " " + strBase + strPath + " answered "
                    + response.statusCode() + ": " + strShort(response.body()));
        return response.body();
    }


    private HttpResponse<String> response(String strMethod, String strPath, byte[] arrBody,
            String strType, Duration timeout) throws IOException, InterruptedException {
        HttpRequest.Builder bld = HttpRequest.newBuilder(URI.create(strBase + strPath))
                .timeout(timeout);
        if (strToken != null)
            bld.header("Authorization", "Bearer " + strToken);
        if (arrBody == null) {
            bld.method(strMethod, HttpRequest.BodyPublishers.noBody());
        }
        else {
            bld.header("Content-Type", strType);
            bld.method(strMethod, HttpRequest.BodyPublishers.ofByteArray(arrBody));
        }
        return client.send(bld.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }


    private static String strShort(String strBody) {
        if (strBody == null)
            return "";
        return strBody.length() <= N_CHARS_ERROR ? strBody
                : strBody.substring(0, N_CHARS_ERROR) + "...";
    }
}
