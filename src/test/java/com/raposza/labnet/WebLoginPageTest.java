// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A login user per page - ticket labnet-23: what an install states, which
 * pages a session opens, and what the start prints.
 *
 * Author Claude/bentzn
 * Generated 2026-12-22T19:56:26Z
 */
class WebLoginPageTest {

    private static final String STR_USERS = "login.user=labnet\nlogin.password=pw\n"
            + "login.seller.user=anna\nlogin.buyer.user=bo\nlogin.buyer.password=other\n";

    /** A vhost without a route: signed in it is 404, without a session 401. */
    private static final int N_OPEN = 404;

    @TempDir
    Path dirTmp;


    private WebLogin login(String strSettings) throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        Files.writeString(file, strSettings);
        SetupInstall.read(file);
        WebLogin login = WebLogin.ofFile(file, strLine -> { });
        login.useDomain("demo.local");
        return login;
    }


    private static LocalNetUi.Vhost vhost(String strHost) {
        return new LocalNetUi.Vhost(strHost, null, null, List.of(), false);
    }


    /** RAW SOCKET: java.net.http does not let a caller set the Host header. */
    private static String strAnswer(int nPort, String strMethod, String strPath, String strHost,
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


    private static int nStatus(int nPort, String strHost, String strCookie) throws IOException {
        return Integer.parseInt(
                strAnswer(nPort, "GET", "/", strHost, strCookie, "").split(" ")[1]);
    }


    /**
     * @return the `Set-Cookie` value of a sign-in, or empty when it is refused
     */
    private static String strSignIn(int nPort, String strHost, String strUser,
            String strPassword) throws IOException {
        String strAnswer = strAnswer(nPort, "POST", WebLogin.STR_PATH_LOGIN, strHost, "",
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
    void aSessionOpensItsOwnUsersPagesOnly() throws IOException {
        LocalNetUi.Site site = new LocalNetUi.Site("entry", 0, null,
                List.of(vhost("seller.demo.local"), vhost("buyer.demo.local"),
                        vhost("labnet.demo.local"), vhost("seller-wallet.demo.local"),
                        vhost("ans.demo.local")));
        try (LocalNetWeb web = new LocalNetWeb("127.0.0.1", dirTmp, List.of(site), null,
                login(STR_USERS))) {
            web.useRoleOfHost(Map.of("ans.demo.local", "seller", "seller-wallet.demo.local",
                    "seller"));
            web.start();
            int nPort = web.lstPortBound().get(0).intValue();

            String strSetSeller = strSignIn(nPort, "seller.demo.local", "anna", "pw");
            // THE HOST'S OWN COOKIE, so that it does not replace another's.
            assertFalse(strSetSeller.contains("Domain="), strSetSeller);
            String strSeller = strSession(strSetSeller);
            assertEquals(N_OPEN, nStatus(nPort, "seller.demo.local", strSeller));
            assertEquals(N_OPEN, nStatus(nPort, "seller-wallet.demo.local", strSeller));
            assertEquals(N_OPEN, nStatus(nPort, "ans.demo.local", strSeller));
            assertEquals(401, nStatus(nPort, "buyer.demo.local", strSeller));
            assertEquals(401, nStatus(nPort, "labnet.demo.local", strSeller));

            String strSetMain = strSignIn(nPort, "labnet.demo.local", "labnet", "pw");
            assertTrue(strSetMain.contains("; Domain=demo.local"), strSetMain);
            String strMain = strSession(strSetMain);
            assertEquals(N_OPEN, nStatus(nPort, "labnet.demo.local", strMain));
            assertEquals(401, nStatus(nPort, "seller.demo.local", strMain));
            assertEquals(401, nStatus(nPort, "seller-wallet.demo.local", strMain));
            // A SHARED NAME IS THE PARTICIPANT'S, and A NAME NO PAGE HAS
            // reaches the first page: neither is another way in.
            assertEquals(401, nStatus(nPort, "ans.demo.local", strMain));
            assertEquals(401, nStatus(nPort, "other.demo.local", strMain));

            // ANOTHER PAGE'S USER does not sign in here.
            assertEquals("", strSignIn(nPort, "seller.demo.local", "labnet", "pw"));
            assertEquals("", strSignIn(nPort, "buyer.demo.local", "bo", "pw"));
            assertFalse(strSignIn(nPort, "buyer.demo.local", "bo", "other").isEmpty());

            // A SIGN-OUT IS THE PAGE'S: the domain's cookie comes along.
            strAnswer(nPort, "GET", WebLogin.STR_PATH_LOGOUT, "seller.demo.local",
                    strSeller + "; " + strMain, "");
            assertEquals(401, nStatus(nPort, "seller.demo.local", strSeller));
            assertEquals(N_OPEN, nStatus(nPort, "labnet.demo.local", strMain));
        }
    }


    @Test
    void aParticipantsOwnPortIsItsUsersUnderEveryName() throws IOException {
        LocalNetUi.Site site = new LocalNetUi.Site("seller", 0, null,
                List.of(vhost("seller-wallet.demo.local"), vhost("wallet.demo.local"),
                        vhost("json-ledger-api.demo.local")));
        try (LocalNetWeb web = new LocalNetWeb("127.0.0.1", dirTmp, List.of(site), null,
                login(STR_USERS + "login.wallet.user=walter\n"))) {
            web.start();
            int nPort = web.lstPortBound().get(0).intValue();

            assertEquals("", strSignIn(nPort, "wallet.demo.local", "walter", "pw"));
            String strSeller = strSession(strSignIn(nPort, "wallet.demo.local", "anna", "pw"));
            assertEquals(N_OPEN, nStatus(nPort, "json-ledger-api.demo.local", strSeller));
        }
    }


    @Test
    void theStartPrintsEachFrontsUserAndOnlyAStatedPassword() throws IOException {
        WebLogin login = login(STR_USERS);
        assertEquals("  front  http://seller.demo.local:31230  user anna  password pw",
                SetupRunner.strLineFront("http://seller.demo.local:31230",
                        login.accountOf("seller.demo.local", null)));
        assertEquals("  front  http://labnet.demo.local:31230  user labnet  password pw",
                SetupRunner.strLineFront("http://labnet.demo.local:31230",
                        login.accountOf("labnet.demo.local", null)));
        assertTrue(login.strSummary().contains("for seller user anna"), login.strSummary());

        // MADE BY LABNET: unprinted, at the start that made it and after.
        Path file = dirTmp.resolve("made.properties");
        Files.writeString(file, "login.seller.user=anna\n");
        for (int cntStart = 0; cntStart < 2; cntStart++) {
            WebLogin loginMade = WebLogin.ofFile(file, strLine -> { });
            assertEquals("  front  http://seller.demo.local:31230  user anna",
                    SetupRunner.strLineFront("http://seller.demo.local:31230",
                            loginMade.accountOf("seller.demo.local", null)));
        }
    }


    @Test
    void whatCannotBeMeantRefusesTheStart() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> login("login.seller.name=anna\n"));
        IllegalArgumentException exUser = assertThrows(IllegalArgumentException.class,
                () -> login("login.password=pw\nlogin.seller.password=x\n"));
        assertTrue(exUser.getMessage().contains("login.seller.user"), exUser.getMessage());
        IllegalArgumentException exTwo = assertThrows(IllegalArgumentException.class,
                () -> login(STR_USERS + "login.other.user=bo\n"));
        assertTrue(exTwo.getMessage().contains("two passwords"), exTwo.getMessage());

        Path file = dirTmp.resolve("demo.labnet.json");
        Files.writeString(file, SetupDescriptionTest.STR_EXAMPLE);
        SetupDescription setup = SetupDescription.read(file);
        List<LocalNetUi.Site> lstSite = SetupRunner.lstSiteEntry(setup, SetupPorts.of(setup),
                true);
        SetupRunner.requirePagesKnown(login("login.password=pw\nlogin.intermediary.user=i\n"
                + "login.bridge.user=b\nlogin.labnet.user=l\nlogin.scan.user=s\n"), setup, lstSite);
        WebLogin loginTypo = login("login.password=pw\nlogin.intermediray.user=i\n");
        IllegalArgumentException exPage = assertThrows(IllegalArgumentException.class,
                () -> SetupRunner.requirePagesKnown(loginTypo, setup, lstSite));
        assertTrue(exPage.getMessage().contains("login.intermediray.user"), exPage.getMessage());
    }


    @Test
    void aPageBehindTheEntryPointIsItsParticipants() throws IOException {
        Path file = dirTmp.resolve("demo.labnet.json");
        Files.writeString(file, SetupDescriptionTest.STR_EXAMPLE);
        SetupDescription setup = SetupDescription.read(file);
        List<LocalNetUi.Vhost> lstFront = SetupRunner
                .lstSiteEntry(setup, SetupPorts.of(setup), true).get(0).lstVhost();
        List<LocalNetUi.Site> lstSplice = List.of(
                new LocalNetUi.Site("sv", 0, null, List.of(vhost("wallet.demo.local"))),
                new LocalNetUi.Site("intermediary", 0, null, List.of(vhost("wallet.demo.local"),
                        vhost("ans.demo.local"), vhost("bridge.demo.local"))));

        Map<String, String> mapRole = SetupRunner.mapRoleOfHost(setup, lstFront, lstSplice);

        assertEquals("intermediary", mapRole.get("intermediary.demo.local"));
        assertEquals("sv", mapRole.get("wallet.demo.local"));
        assertEquals("intermediary", mapRole.get("ans.demo.local"));
        // A STANDALONE APP'S PAGE AND THE CONTROL PAGE are nobody's.
        assertNull(mapRole.get("bridge.demo.local"));
        assertNull(mapRole.get("labnet.demo.local"));
    }
}
