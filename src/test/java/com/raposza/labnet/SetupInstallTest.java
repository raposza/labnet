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
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * An install's settings file: written with the defaults when there is none,
 * read as it was edited, and refused when it states what is not a setting.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:23:52Z
 */
class SetupInstallTest {

    @TempDir
    Path dirTmp;


    @Test
    void aFileThatIsNotThereIsWrittenWithTheDefaultsAndTheUserIsToldWhere() throws IOException {
        Path file = dirTmp.resolve("install/labnet.properties");
        List<String> lstSaid = new ArrayList<>();

        SetupInstall install = SetupInstall.readOrWrite(file, "pontes.localhost", lstSaid::add);

        assertTrue(Files.isRegularFile(file));
        assertEquals(2, lstSaid.size());
        assertTrue(lstSaid.get(0).contains(file.toString()), lstSaid.get(0));
        assertEquals("pontes.localhost", install.strDomainWeb());
        assertEquals("127.0.0.1", install.strBindWeb());
        assertEquals(30010, install.nPortFirst());
        assertEquals(31000, install.nPortUiFirst());
        assertEquals(32101, install.nPortPostgres());

        // AND A FILE THAT IS THERE IS LEFT AS IT IS, and nothing is said.
        String strWas = Files.readString(file);
        lstSaid.clear();
        SetupInstall.readOrWrite(file, "another.localhost", lstSaid::add);
        assertEquals(strWas, Files.readString(file));
        assertTrue(lstSaid.isEmpty());
    }


    @Test
    void anEditedFileIsReadAndAMissingLineIsItsDefault() throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        Files.writeString(file, "# the second install\nweb.domain = demo.corp.local\n"
                + "web.bind=0.0.0.0\nport.first=30310\nport.ui.first=31300\n");

        SetupInstall install = SetupInstall.read(file);

        assertEquals("demo.corp.local", install.strDomainWeb());
        assertEquals("0.0.0.0", install.strBindWeb());
        assertEquals(30310, install.nPortFirst());
        assertEquals(31300, install.nPortUiFirst());
        assertEquals(32101, install.nPortPostgres());
        // THE SECOND INSTALL'S PORTS ARE COUNTED FROM ITS OWN BLOCKS.
        assertEquals(30560, SetupPorts.nPortOidc(install.nPortFirst()));
        assertEquals(31531, SetupPorts.nPortControl(install.nPortUiFirst()));
    }


    @Test
    void whatIsNotASettingOrNotAPortIsRefused() throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        Files.writeString(file, "web.domian=demo.corp.local\n");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupInstall.read(file));
        assertTrue(ex.getMessage().contains("web.domian"), ex.getMessage());

        Files.writeString(file, "port.first=thirty\n");
        ex = assertThrows(IllegalArgumentException.class, () -> SetupInstall.read(file));
        assertTrue(ex.getMessage().contains("port.first"), ex.getMessage());
    }


    @Test
    void theCommandLineComesBeforeTheFileAndTheDefaultsNameNoDomain() {
        SetupInstall install = SetupInstall.ofDefaults();

        assertNull(install.strDomainWeb());
        assertNull(install.strBindWeb());
        assertEquals("x.local", install.withWeb(null, "x.local").strDomainWeb());
        assertEquals("0.0.0.0", install.withWeb("0.0.0.0", " ").strBindWeb());
        assertEquals(install, install.withWeb(null, null));
    }
}
