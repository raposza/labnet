// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The control interface behind the entry point, as a browser on another
 * machine reaches it, without and with LabNet's login - ticket labnet-8.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:01:45Z
 */
class SetupControlLoginTest {

    private static final String STR_USER = "labnet";

    private static final String STR_PASSWORD = "s3cr3t-password";

    @TempDir
    Path dirTmp;

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final WebLogin login = new WebLogin(STR_USER, STR_PASSWORD, null);
    private SetupControl control;
    private LocalNetWeb web;


    /** A setup that is not one: what the control interface reports. */
    private static final class Target implements SetupControl.Target {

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
            return List.of("sv");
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
            return strApp + " " + strVerb;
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
            return strName + " " + strVerb;
        }
    }


    @BeforeEach
    void start() throws IOException {
        control = new SetupControl(new Target(), 0);
        control.start();
        LocalNetUi.Site site = new LocalNetUi.Site("entry", 0, null, List.of(
                new LocalNetUi.Vhost("labnet.localhost", null, null,
                        List.of(new LocalNetUi.Route("/",
                                "http://127.0.0.1:" + control.nPortBound())),
                        false)));
        web = new LocalNetWeb("127.0.0.1", dirTmp, List.of(site), null, login);
        web.start();
    }


    @AfterEach
    void stop() {
        web.stop();
        control.stop();
    }


    private URI uri(String strPath) {
        return URI.create("http://127.0.0.1:" + web.lstPortBound().get(0) + strPath);
    }


    private HttpResponse<String> get(String strPath, String... arrHeader)
            throws IOException, InterruptedException {
        HttpRequest.Builder bld = HttpRequest.newBuilder(uri(strPath)).GET();
        if (arrHeader.length > 0)
            bld.headers(arrHeader);
        return client.send(bld.build(), HttpResponse.BodyHandlers.ofString());
    }


    private HttpResponse<String> signIn(String strPassword, String strNext, String... arrHeader)
            throws IOException, InterruptedException {
        String strForm = "user=" + STR_USER + "&password="
                + URLEncoder.encode(strPassword, StandardCharsets.UTF_8) + "&next="
                + URLEncoder.encode(strNext, StandardCharsets.UTF_8);
        HttpRequest.Builder bld = HttpRequest.newBuilder(uri(WebLogin.STR_PATH_LOGIN))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(strForm));
        if (arrHeader.length > 0)
            bld.headers(arrHeader);
        return client.send(bld.build(), HttpResponse.BodyHandlers.ofString());
    }


    /**
     * @param response a sign-in's answer
     * @return the `Cookie` header that carries its session
     */
    private static String strCookie(HttpResponse<String> response) {
        String strSet = response.headers().firstValue("Set-Cookie").orElse("");
        return strSet.substring(0, strSet.indexOf(';'));
    }


    @Test
    void aRequestToApiSetupWithoutTheLoginIsAnswered401AndWithIt200()
            throws IOException, InterruptedException {
        assertEquals(401, get("/api/setup").statusCode());

        HttpResponse<String> response = signIn(STR_PASSWORD, "/api/setup");

        assertEquals(303, response.statusCode());
        assertEquals("/api/setup", response.headers().firstValue("Location").orElse(""));
        HttpResponse<String> responseSetup = get("/api/setup", "Cookie", strCookie(response));
        assertEquals(200, responseSetup.statusCode());
        assertTrue(responseSetup.body().contains("\"pontes\""), responseSetup.body());
    }


    @Test
    void aPageABrowserOpensGoesToTheFormAndAWrongPasswordIsRefused()
            throws IOException, InterruptedException {
        HttpResponse<String> response = get("/", "Accept", "text/html");
        assertEquals(303, response.statusCode());
        assertEquals(WebLogin.STR_PATH_LOGIN + "?next=%2F",
                response.headers().firstValue("Location").orElse(""));
        HttpResponse<String> responseForm = get(WebLogin.STR_PATH_LOGIN + "?next=%2Fapi%2Fsetup");
        assertEquals(200, responseForm.statusCode());
        assertTrue(responseForm.body().contains("value=\"/api/setup\""), responseForm.body());

        HttpResponse<String> responseWrong = signIn("wrong", "/");
        assertEquals(401, responseWrong.statusCode());
        assertTrue(responseWrong.headers().firstValue("Set-Cookie").isEmpty());
    }


    @Test
    void theCookieIsHttpOnlyStrictAndSecureOnlyBehindHttps()
            throws IOException, InterruptedException {
        String strPlain = signIn(STR_PASSWORD, "/").headers().firstValue("Set-Cookie")
                .orElse("");
        assertTrue(strPlain.startsWith(WebLogin.STR_COOKIE + "="), strPlain);
        assertTrue(strPlain.contains("HttpOnly"), strPlain);
        assertTrue(strPlain.contains("SameSite=Strict"), strPlain);
        assertFalse(strPlain.contains("Secure"), strPlain);
        assertFalse(strPlain.contains("Domain="), strPlain);

        String strHttps = signIn(STR_PASSWORD, "/", WebLogin.STR_HEADER_PROTO, "https")
                .headers().firstValue("Set-Cookie").orElse("");
        assertTrue(strHttps.contains("; Secure"), strHttps);
    }


    @Test
    void aSignOutEndsTheSession() throws IOException, InterruptedException {
        String strCookie = strCookie(signIn(STR_PASSWORD, "/"));
        assertEquals(200, get("/api/setup", "Cookie", strCookie).statusCode());

        assertEquals(303, get(WebLogin.STR_PATH_LOGOUT, "Cookie", strCookie).statusCode());

        assertEquals(401, get("/api/setup", "Cookie", strCookie).statusCode());
    }
}
