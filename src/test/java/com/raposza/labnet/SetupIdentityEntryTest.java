// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The identity provider's page behind the entry point - ticket labnet-28:
 * what of the provider is reached through it, and who opens it.
 *
 * NOT SHOWN HERE: Raposza OIDC itself behind it, and a browser.
 *
 * Author Claude/bentzn
 * Generated 2026-12-23T20:33:11Z
 */
class SetupIdentityEntryTest {

    private static final String STR_OIDC = "oidc.demo.local";

    @TempDir
    Path dirTmp;

    /** What reached the provider, as it was sent. */
    private final List<String> lstAsked = new CopyOnWriteArrayList<>();

    private HttpServer serverOidc;
    private HttpServer serverControl;
    private LocalNetWeb web;
    private int nPort;


    private static HttpServer server(String strName, List<String> lstTo) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.getRequestBody().readAllBytes();
            lstTo.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            byte[] arrBody = strName.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, arrBody.length);
            try (OutputStream stream = exchange.getResponseBody()) {
                stream.write(arrBody);
            }
        });
        server.start();
        return server;
    }


    @BeforeEach
    void start() throws IOException {
        serverOidc = server("THE PROVIDER", lstAsked);
        serverControl = server("THE CONTROL INTERFACE", new CopyOnWriteArrayList<>());
        Path file = dirTmp.resolve("labnet.properties");
        Files.writeString(file, "login.user=labnet\nlogin.password=pw\n"
                + "login.seller.user=anna\nlogin.buyer.user=bo\nlogin.buyer.password=other\n");
        WebLogin login = WebLogin.ofFile(file, strLine -> { });
        login.useDomain("demo.local");
        login.useHostOfAnyUser(STR_OIDC);
        LocalNetUi.Site site = new LocalNetUi.Site("entry", 0, null, List.of(
                new LocalNetUi.Vhost("seller.demo.local", null, null, List.of(), false),
                new LocalNetUi.Vhost("labnet.demo.local", null, null, List.of(), false),
                SetupRunner.vhostIdentity("demo.local", serverOidc.getAddress().getPort(),
                        serverControl.getAddress().getPort())));
        web = new LocalNetWeb("127.0.0.1", dirTmp, List.of(site), null, login);
        web.start();
        nPort = web.lstPortBound().get(0).intValue();
    }


    @AfterEach
    void stop() {
        web.close();
        serverOidc.stop(0);
        serverControl.stop(0);
    }


    /** RAW SOCKET: java.net.http sets neither Host nor a path with dots. */
    private String strAnswer(String strMethod, String strPath, String strHost,
            String strCookie, String strForm) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", nPort), 2000);
            socket.setSoTimeout(5000);
            OutputStream stream = socket.getOutputStream();
            stream.write((strMethod + " " + strPath + " HTTP/1.1\r\nHost: " + strHost + "\r\n"
                    + (strCookie.isEmpty() ? "" : "Cookie: " + strCookie + "\r\n")
                    + "Content-Length: " + strForm.length() + "\r\nConnection: close\r\n\r\n"
                    + strForm).getBytes(StandardCharsets.UTF_8));
            stream.flush();
            return new String(socket.getInputStream().readAllBytes(),
                    StandardCharsets.ISO_8859_1);
        }
    }


    private int nStatus(String strPath, String strHost, String strCookie) throws IOException {
        return Integer.parseInt(strAnswer("GET", strPath, strHost, strCookie, "")
                .split(" ")[1]);
    }


    /**
     * @return the `Set-Cookie` value of a sign-in, or empty when it is refused
     */
    private String strSignIn(String strHost, String strUser, String strPassword)
            throws IOException {
        String strAnswer = strAnswer("POST", WebLogin.STR_PATH_LOGIN, strHost, "",
                "user=" + strUser + "&password=" + strPassword);
        for (String strLine : strAnswer.split("\r\n")) {
            if (strLine.toLowerCase(Locale.ROOT).startsWith("set-cookie:"))
                return strLine.substring(strLine.indexOf(':') + 1).trim();
        }
        return "";
    }


    private static String strSession(String strSetCookie) {
        return strSetCookie.substring(0, strSetCookie.indexOf(';'));
    }


    @Test
    void onlyTheSignInAndTheSignOutReachTheProvider() throws IOException {
        String strCookie = strSession(strSignIn(STR_OIDC, "labnet", "pw"));

        assertTrue(strAnswer("GET", "/oauth2/authorize?client_id=a&state=b%2Fc", STR_OIDC,
                strCookie, "").endsWith("THE PROVIDER"));
        assertTrue(strAnswer("POST", "/oauth2/authorize", STR_OIDC, strCookie, "user=x")
                .endsWith("THE PROVIDER"));
        assertTrue(strAnswer("GET", "/oauth2/logout", STR_OIDC, strCookie, "")
                .endsWith("THE PROVIDER"));
        List<String> lstWanted = List.of("GET /oauth2/authorize?client_id=a&state=b%2Fc",
                "POST /oauth2/authorize", "GET /oauth2/logout");
        assertEquals(lstWanted, lstAsked);

        for (String strPath : List.of("/", "/ui", "/ui/", "/api", "/api/ui/users", "/mint",
                "/oauth2/token", "/oauth2/jwks", "/oauth2/jwks-private",
                "/.well-known/openid-configuration", "/oauth2/authorize/",
                "/oauth2/authorize/../jwks-private", "/oauth2/authorize/..;/jwks-private",
                "/oauth2/authorize/%2e%2e/jwks-private", "/oauth2/authorize;/../jwks-private",
                "/oauth2/%61uthorize", "/oauth2/logout/../../ui", "/oauth2/logout/../../api")) {
            assertEquals(404, nStatus(strPath, STR_OIDC, strCookie), strPath);
        }
        assertEquals(lstWanted, lstAsked);

        // THE DESIGN FILES ARE LABNET'S OWN, not the provider's.
        assertTrue(strAnswer("GET", "/raposza/tokens.css", STR_OIDC, strCookie, "")
                .endsWith("THE CONTROL INTERFACE"));
    }


    @Test
    void everyUserOfTheFileOpensItAndNobodyElse() throws IOException {
        String strPath = "/oauth2/authorize";
        assertEquals(401, nStatus(strPath, STR_OIDC, ""));
        assertEquals("", strSignIn(STR_OIDC, "any", "pw"));
        assertEquals("", strSignIn(STR_OIDC, "bo", "pw"));
        assertEquals(List.of(), lstAsked);

        // SIGNED IN HERE as a page's own user: that user's session, no other.
        String strSetAnna = strSignIn(STR_OIDC, "anna", "pw");
        assertFalse(strSetAnna.contains("Domain="), strSetAnna);
        String strAnna = strSession(strSetAnna);
        assertEquals(200, nStatus(strPath, STR_OIDC, strAnna));
        assertEquals(401, nStatus("/", "labnet.demo.local", strAnna));
        assertEquals(200, nStatus(strPath, STR_OIDC,
                strSession(strSignIn(STR_OIDC, "bo", "other"))));

        // SIGNED IN ELSEWHERE as the user of the other pages: no form here.
        String strSetMain = strSignIn("labnet.demo.local", "labnet", "pw");
        assertTrue(strSetMain.contains("; Domain=demo.local"), strSetMain);
        assertEquals(200, nStatus(strPath, STR_OIDC, strSession(strSetMain)));

        strAnswer("GET", WebLogin.STR_PATH_LOGOUT, STR_OIDC, strAnna, "");
        assertEquals(401, nStatus(strPath, STR_OIDC, strAnna));
    }
}
