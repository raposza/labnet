// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * How a browser reaches an install's pages behind a reverse proxy:
 * `web.public.scheme` and `web.public.port` of its settings file.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:01:45Z
 */
class SetupInstallPublicTest {

    @TempDir
    Path dirTmp;


    @Test
    void behindAProxyTheSchemeAndThePortAreTheProxys() throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        Files.writeString(file, "web.public.scheme=HTTPS\nweb.public.port=443\n");

        SetupInstall install = SetupInstall.read(file);

        assertEquals(LocalNetUi.STR_SCHEME_HTTPS, install.strSchemePublic());
        assertEquals(443, install.nPortPublic());
        assertEquals(443, install.nPortSeen(31230));
        assertEquals(file.toAbsolutePath().normalize(), install.file());
    }


    @Test
    void withoutThemItIsHttpOnTheEntryPointsOwnPort() throws IOException {
        SetupInstall installDefault = SetupInstall.ofDefaults();
        assertEquals(LocalNetUi.STR_SCHEME_HTTP, installDefault.strSchemePublic());
        assertEquals(31230, installDefault.nPortSeen(31230));
        assertNull(installDefault.file());

        // THE FILE AS IT IS WRITTEN names both, empty.
        Path file = dirTmp.resolve("written/labnet.properties");
        SetupInstall install = SetupInstall.readOrWrite(file, "pontes.local", strLine -> { });
        String strText = Files.readString(file);
        assertTrue(strText.contains(SetupInstall.STR_KEY_SCHEME_PUBLIC + "="), strText);
        assertTrue(strText.contains(SetupInstall.STR_KEY_PORT_PUBLIC + "="), strText);
        assertEquals(LocalNetUi.STR_SCHEME_HTTP, install.strSchemePublic());
        assertEquals(0, install.nPortPublic());
    }


    @Test
    void aSchemeThatIsNeitherHttpNorHttpsIsRefusedNamingTheFile() throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        Files.writeString(file, "web.public.scheme=ftp\n");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupInstall.read(file));

        assertTrue(ex.getMessage().contains(SetupInstall.STR_KEY_SCHEME_PUBLIC), ex.getMessage());
        assertTrue(ex.getMessage().contains(file.toString()), ex.getMessage());
    }
}
