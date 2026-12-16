// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.raposza.runtime.process.AppSpec;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * How a setup's identity provider is found and started, and what is sent to
 * it. Nothing is started and nothing is called.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T06:22:34Z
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
        assertNull(SetupIdentity.fileJarFound(dirTmp.resolve("no-such.jar")));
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
