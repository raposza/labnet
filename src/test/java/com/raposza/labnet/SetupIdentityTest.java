// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.raposza.runtime.process.AppSpec;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * How a setup's identity provider is found, downloaded and started, and what
 * is sent to it. No provider is started; the download is from a repository on
 * loopback.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T06:22:34Z, the download 2026-12-18T18:22:59Z
 */
class SetupIdentityTest {

    @TempDir
    Path dirTmp;


    @Test
    void theNewestAppJarOfAnyVersionIsTheOneThatRuns() throws IOException {
        Path fileOld = Files.createDirectories(dirTmp.resolve("0.5.0"))
                .resolve("raposza-oidc-server-0.5.0-app.jar");
        Path fileNew = Files.createDirectories(dirTmp.resolve("0.5.1"))
                .resolve("raposza-oidc-server-0.5.1-app.jar");
        Files.writeString(fileOld, "old");
        Files.writeString(fileNew, "new");
        Files.writeString(dirTmp.resolve("0.5.1").resolve("raposza-oidc-server-0.5.1.jar"),
                "not the app jar");
        Files.setLastModifiedTime(fileOld, FileTime.fromMillis(1_000_000L));
        Files.setLastModifiedTime(fileNew, FileTime.fromMillis(2_000_000L));

        assertEquals(fileNew, SetupIdentity.fileNewestBelow(dirTmp));
        assertNull(SetupIdentity.fileNewestBelow(dirTmp.resolve("absent")));
    }


    @Test
    void aPinnedJarThatIsNotThereIsNotReplacedByAnother() {
        Path fileJar = dirTmp.resolve("no-such.jar");

        assertNull(SetupIdentity.fileJarFound(fileJar));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupIdentity.fileJar(fileJar, strLine -> { }));
        assertTrue(ex.getMessage().contains("no-such.jar"), ex.getMessage());
    }


    @Test
    void aJarThatIsNotOnTheMachineIsDownloadedOnceAndKept() throws IOException {
        String strPath = "com/raposza/oidc/raposza-oidc-server/0.5.1/"
                + "raposza-oidc-server-0.5.1-app.jar";
        byte[] arrJar = "a jar".getBytes(StandardCharsets.UTF_8);
        List<String> lstAsked = new ArrayList<>();
        HttpServer server = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String strAsked = exchange.getRequestURI().getPath();
            lstAsked.add(strAsked + " "
                    + exchange.getRequestHeaders().containsKey("Authorization"));
            if (strAsked.equals("/maven2/" + strPath)) {
                exchange.sendResponseHeaders(200, arrJar.length);
                exchange.getResponseBody().write(arrJar);
            }
            else {
                exchange.sendResponseHeaders(404, -1);
            }
            exchange.close();
        });
        server.start();
        try {
            String strHost = "http://127.0.0.1:" + server.getAddress().getPort();
            SetupArtifacts.Repository repository =
                    new SetupArtifacts.Repository(strHost + "/maven2", "", "", "a test");
            Path dirRepo = dirTmp.resolve("repository");
            List<String> lstLine = new ArrayList<>();

            Path fileJar = SetupIdentity.fileJarFetched(repository, dirRepo, lstLine::add);

            assertEquals(dirRepo.resolve(strPath), fileJar);
            assertEquals("a jar", Files.readString(fileJar));
            assertTrue(lstLine.get(0).startsWith("  fetched  " + strPath), lstLine.get(0));
            // KEPT: not asked for again, and no login was sent.
            assertEquals(fileJar, SetupIdentity.fileJarFetched(repository, dirRepo, lstLine::add));
            assertTrue(lstLine.get(1).startsWith("  kept     " + strPath), lstLine.get(1));
            assertEquals(List.of("/maven2/" + strPath + " false"), lstAsked);

            // ONE THAT CANNOT BE DOWNLOADED says how to go on.
            Path dirOther = dirTmp.resolve("other");
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> SetupIdentity.fileJarFetched(new SetupArtifacts.Repository(
                            strHost + "/empty", "", "", "a test"), dirOther, lstLine::add));
            assertTrue(ex.getMessage().contains("answered 404"), ex.getMessage());
            assertTrue(ex.getMessage().contains("--oidc-jar"), ex.getMessage());
            assertFalse(Files.exists(dirOther.resolve(strPath)));
        }
        finally {
            server.stop(0);
        }
    }


    @Test
    void theProviderBindsLoopbackWithItsIssuerPinnedAndItsFilesInTheRunDirectory() {
        AppSpec spec = SetupIdentity.spec(dirTmp.resolve("oidc.jar"), dirTmp, 30360);

        assertEquals("raposza-oidc", spec.strName());
        assertEquals("30360", spec.mapProperty().get("server.port"));
        assertEquals("127.0.0.1", spec.mapProperty().get("server.address"));
        assertEquals("http://127.0.0.1:30360", spec.mapProperty().get("raposza.oidc.issuer"));
        assertEquals(dirTmp.resolve("oidc").toAbsolutePath().toString(),
                spec.mapProperty().get("raposza.oidc.dir-keys"));
        assertEquals(Map.of("RAPOSZA_OIDC_ADMIN_PASSWORD", "123456"), spec.mapSecret());
        assertEquals(URI.create("http://127.0.0.1:30360/oauth2/jwks"), spec.uriHealth());
    }


    @Test
    void aClientWithoutAFrontIsSentBackNowhere() {
        assertEquals("{\"client_id\":\"seller\",\"secret\":\"s\","
                + "\"redirect_uris\":\"http://127.0.0.1/no-redirect\"}",
                SetupIdentity.strBodyClient("seller", "s", List.of()));
        assertEquals("{\"client_id\":\"seller\",\"secret\":\"s\",\"redirect_uris\":\"a b\"}",
                SetupIdentity.strBodyClient("seller", "s", List.of("a", "b")));
        assertEquals("{\"name\":\"operator\",\"password\":\"123456\"}",
                SetupIdentity.strBodyUser("operator"));
    }
}
