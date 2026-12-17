// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * LabNet's login - ticket labnet-8: where it is kept, what its cookie is
 * set for, where a sign-in returns to, and what is passed on.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:01:45Z
 */
class WebLoginTest {

    @TempDir
    Path dirTmp;


    @Test
    void aFileWithoutAPasswordGetsOneWrittenThereForTheOwnerOnly() throws IOException {
        Path file = dirTmp.resolve("home/labnet/login.properties");
        List<String> lstSaid = new ArrayList<>();

        WebLogin login = WebLogin.ofFile(file, lstSaid::add);

        assertEquals(WebLogin.STR_USER_DEFAULT, login.strUser());
        assertEquals(1, lstSaid.size());
        assertTrue(lstSaid.get(0).contains(file.toString()), lstSaid.get(0));
        String strText = Files.readString(file);
        assertTrue(strText.contains(WebLogin.STR_KEY_USER + "=" + WebLogin.STR_USER_DEFAULT),
                strText);
        assertTrue(strText.contains(WebLogin.STR_KEY_PASSWORD + "="), strText);
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix"))
            assertEquals("rw-------",
                    PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));

        // READ AGAIN: the same password, and nothing is said.
        lstSaid.clear();
        String strPassword = strText.substring(strText.indexOf(WebLogin.STR_KEY_PASSWORD + "=")
                + WebLogin.STR_KEY_PASSWORD.length() + 1).trim();
        WebLogin loginAgain = WebLogin.ofFile(file, lstSaid::add);
        assertTrue(loginAgain.isCredentials(WebLogin.STR_USER_DEFAULT, strPassword));
        assertFalse(loginAgain.isCredentials(WebLogin.STR_USER_DEFAULT, strPassword + "x"));
        assertFalse(loginAgain.isCredentials("someone", strPassword));
        assertTrue(lstSaid.isEmpty());
    }


    @Test
    void anInstallsSettingsFileTakesTheLoginAndIsStillReadAsSettings() throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        SetupInstall.readOrWrite(file, "pontes.local", strLine -> { });
        Files.writeString(file, Files.readString(file) + WebLogin.STR_KEY_USER + "=demo\n");

        WebLogin login = WebLogin.ofFile(file, strLine -> { });

        assertEquals("demo", login.strUser());
        SetupInstall install = SetupInstall.read(file);
        assertEquals("pontes.local", install.strDomainWeb());
        assertEquals(file.toAbsolutePath().normalize(), install.file());
    }


    @Test
    void theSessionIsNotPassedOnAndASignInReturnsOnlyToAPathOfThisHost() {
        assertEquals("a=1; b=2", WebLogin.strCookieWithout("a=1; labnet_session=x; b=2"));
        assertEquals("", WebLogin.strCookieWithout("labnet_session=x"));
        assertEquals("a=1", WebLogin.strCookieWithout("a=1"));

        assertEquals("/api/setup?x=1", WebLogin.strNextSafe("/api/setup?x=1"));
        assertEquals("/", WebLogin.strNextSafe(null));
        assertEquals("/", WebLogin.strNextSafe("https://evil.example/"));
        assertEquals("/", WebLogin.strNextSafe("//evil.example/"));
        assertEquals("/", WebLogin.strNextSafe("/\\evil.example"));
        assertEquals("/", WebLogin.strNextSafe("/a\r\nSet-Cookie: x=1"));
        assertEquals("/", WebLogin.strNextSafe(WebLogin.STR_PATH_LOGIN));
    }


    /**
     * RAW SOCKET: the case turns on the Host header, which java.net.http
     * does not let a caller set.
     *
     * @return the `Set-Cookie` line of a sign-in sent with that Host, or empty
     */
    private static String strSetCookie(int nPort, String strHost) throws IOException {
        String strForm = "user=labnet&password=pw";
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", nPort), 2000);
            socket.setSoTimeout(5000);
            OutputStream stream = socket.getOutputStream();
            stream.write(("POST " + WebLogin.STR_PATH_LOGIN + " HTTP/1.1\r\nHost: " + strHost
                    + "\r\nContent-Type: application/x-www-form-urlencoded\r\nContent-Length: "
                    + strForm.length() + "\r\nConnection: close\r\n\r\n" + strForm)
                    .getBytes(StandardCharsets.UTF_8));
            stream.flush();
            String strAnswer = new String(socket.getInputStream().readAllBytes(),
                    StandardCharsets.ISO_8859_1);
            for (String strLine : strAnswer.split("\r\n")) {
                if (strLine.toLowerCase(java.util.Locale.ROOT).startsWith("set-cookie:"))
                    return strLine;
            }
            return "";
        }
    }


    @Test
    void theCookieIsTheDomainsWhenTheHostIsUnderItAndTheHostsOwnOtherwise()
            throws IOException {
        WebLogin login = new WebLogin("labnet", "pw", null);
        login.useDomain("pontes.local");
        LocalNetUi.Site site = new LocalNetUi.Site("entry", 0, null, List.of(
                new LocalNetUi.Vhost("labnet.pontes.local", null, null, List.of(), false)));
        LocalNetWeb web = new LocalNetWeb("127.0.0.1", dirTmp, List.of(site), null, login);
        web.start();
        try {
            int nPort = web.lstPortBound().get(0).intValue();

            String strUnder = strSetCookie(nPort, "labnet.pontes.local:" + nPort);
            assertTrue(strUnder.contains("; Domain=pontes.local"), strUnder);
            String strOther = strSetCookie(nPort, "127.0.0.1:" + nPort);
            assertTrue(strOther.contains(WebLogin.STR_COOKIE + "="), strOther);
            assertFalse(strOther.contains("Domain="), strOther);
        }
        finally {
            web.stop();
        }

        // UNDER localhost THE COOKIE IS ALWAYS THE HOST'S OWN.
        login.useDomain(LocalNetUi.STR_DOMAIN_DEFAULT);
        web = new LocalNetWeb("127.0.0.1", dirTmp, List.of(site), null, login);
        web.start();
        try {
            int nPort = web.lstPortBound().get(0).intValue();
            assertFalse(strSetCookie(nPort, "labnet.localhost:" + nPort).contains("Domain="));
        }
        finally {
            web.stop();
        }
    }
}
