// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The pieces of a server bundle that need no Splice on the machine: what the
 * scripts read, the scripts themselves on the classpath, and a directory of
 * classes as a jar.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:05:55Z
 */
class SetupBundleTest {

    @TempDir
    Path dirTmp;


    @Test
    void aNameIsWrittenForAShellAndAnythingElseIsRefused() {
        assertEquals("SETUP='demo'\n", SetupBundle.strEnvLine("SETUP", "demo"));
        assertEquals("OIDC_JAR='raposza-oidc-server-0.3.0-app.jar'\n",
                SetupBundle.strEnvLine("OIDC_JAR", "raposza-oidc-server-0.3.0-app.jar"));
        assertEquals("SCRIBE_JAR=''\n", SetupBundle.strEnvLine("SCRIBE_JAR", null));
        assertThrows(IllegalArgumentException.class,
                () -> SetupBundle.strEnvLine("SETUP", "a'; rm -rf x; '"));
        assertThrows(IllegalArgumentException.class,
                () -> SetupBundle.strEnvLine("SETUP", "../up"));
    }


    @Test
    void theScriptsAreOnTheClasspathAndReadWhatTheBundleWrites() throws IOException {
        for (String strScript : SetupBundle.LST_SCRIPT) {
            try (InputStream in = SetupBundle.class.getResourceAsStream("bundle/" + strScript)) {
                assertNotNull(in, strScript);
                String strText = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(strText.startsWith("#!/usr/bin/env bash\n"), strScript);
                assertTrue(strText.contains("bin/" + SetupBundle.STR_FILE_ENV), strScript);
                assertTrue(strText.contains("$SETUP"), strScript);
            }
        }
    }


    @Test
    void aDirectoryOfClassesBecomesAJar() throws IOException {
        Files.createDirectories(dirTmp.resolve("com/x"));
        Files.writeString(dirTmp.resolve("com/x/A.class"), "a");
        Files.writeString(dirTmp.resolve("top.txt"), "t");

        List<String> lstName = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(SetupBundle.arrJarOf(dirTmp)))) {
            ZipEntry entry = zip.getNextEntry();
            while (entry != null) {
                lstName.add(entry.getName());
                entry = zip.getNextEntry();
            }
        }

        assertEquals(List.of("com/x/A.class", "top.txt"), lstName);
    }


    @Test
    void theSecretsToSetAreNamedAndNoValueIsWritten() {
        List<String[]> lstRef = new ArrayList<>();
        lstRef.add(new String[] { "intermediary/demo-key", "intermediary-app",
                "demo.api.key" });

        String strText = SetupBundle.strSecretsText("demo", lstRef);

        assertTrue(strText.contains("home/labnet/secrets/demo.properties"), strText);
        assertTrue(strText.contains(
                "intermediary/demo-key    for intermediary-app, demo.api.key"), strText);
        assertTrue(SetupBundle.strSecretsText("demo", List.of())
                .contains("asks for no secret"));
    }


    @Test
    void theInstructionsNameOnlyWhatTheSetupNeeds() {
        String strPlain = SetupBundle.strInstructionsText("demo", "demo.local", false, true);
        assertTrue(strPlain.startsWith("# Start demo on this server\n"), strPlain);
        assertTrue(strPlain.contains("## 1. Say who may open the pages"), strPlain);
        assertTrue(strPlain.contains("## 2. Start\n\n    bin/start.sh\n"), strPlain);
        assertTrue(strPlain.contains("## 3. Sign in"), strPlain);
        assertTrue(strPlain.contains("`http://127.0.0.1:31230`"), strPlain);
        assertTrue(strPlain.contains("\n    semanage port -a -t http_port_t -p tcp 31230\n"),
                strPlain);
        assertTrue(strPlain.contains("`run/setup-demo/`"), strPlain);
        assertFalse(strPlain.contains("secrets"), strPlain);
        assertFalse(strPlain.contains("Java 21"), strPlain);

        String strAll = SetupBundle.strInstructionsText("demo", "demo.local", true, false);
        assertTrue(strAll.contains("## 1. Write the secrets"), strAll);
        assertTrue(strAll.contains("chmod 600 home/labnet/secrets/demo.properties"), strAll);
        assertTrue(strAll.contains("## 3. Start\n"), strAll);
        assertTrue(strAll.contains("Java 21 must be on the PATH"), strAll);
    }


    /** The two lines the instructions give are a settings file a start takes. */
    @Test
    void aSettingsFileOfTwoLinesIsTakenAndGetsItsPassword() throws IOException {
        Path file = dirTmp.resolve("labnet.properties");
        Files.writeString(file, "web.domain=demo.example\nweb.bind=0.0.0.0\n");

        SetupInstall install = SetupInstall.readOrWrite(file, "demo.local", strLine -> {
        });
        WebLogin.ofFile(file, strLine -> {
        });

        assertEquals("demo.example", install.strDomainWeb());
        assertEquals("0.0.0.0", install.strBindWeb());
        String strText = Files.readString(file);
        assertTrue(strText.startsWith("web.domain=demo.example\nweb.bind=0.0.0.0\n"), strText);
        assertTrue(strText.contains("\nlogin.password="), strText);
        assertEquals("demo.example", SetupInstall.read(file).strDomainWeb());
    }


    @Test
    void anOptionalConfFileThatIsNotThereDoesNotReadAsAnError() {
        String strLine = SetupBundle.strLineConfMissing(
                List.of("storage.conf", "parameters.conf"), Path.of("/x/canton-image"));

        assertTrue(strLine.contains("optional"), strLine);
        assertTrue(strLine.endsWith("storage.conf, parameters.conf"), strLine);
        assertFalse(strLine.contains("NOT"), strLine);
    }


    @Test
    void aDpmCachedScribeKeepsItsPlaceBelowTheDpmRootAndAnyOtherHasNone() {
        assertEquals("cache/components/scribe/3.8.0/pqs.jar", SetupBundle.strPathInDpm(
                Path.of("/home/x/.dpm/cache/components/scribe/3.8.0/pqs.jar")));
        assertEquals("cache/components/scribe/daml3.4/3.4.1/scribe.jar",
                SetupBundle.strPathInDpm(Path.of(
                        "/home/x/.dpm/cache/components/scribe/daml3.4/3.4.1/scribe.jar")));
        assertEquals(null, SetupBundle.strPathInDpm(Path.of("/home/x/.pqs/3.8.0/scribe.jar")));
        assertEquals(null, SetupBundle.strPathInDpm(Path.of("/opt/scribe.jar")));
    }


    @Test
    void aPathWithoutANameIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> SetupBundle.strFileName(Path.of("/")));
        assertEquals("a.jar", SetupBundle.strFileName(Path.of("/x/a.jar")));
    }
}
