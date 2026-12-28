// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A Maven coordinate in a description file: what it is, where its file is,
 * and the fetch against a repository on loopback that asks for a login.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T07:50:16Z
 */
class SetupArtifactsTest {

    private static final String STR_PATH =
            "com/example/demo/demo-registry/0.1.0/demo-registry-0.1.0.dar";

    @TempDir
    Path dirTmp;


    @Test
    void aCoordinateHasExactlyTwoColonsAndNoSlash() {
        assertTrue(SetupArtifacts.isCoordinate(
                "com.example.demo:demo-registry:0.1.0"));
        assertFalse(SetupArtifacts.isCoordinate("dars/settlement.dar"));
        assertFalse(SetupArtifacts.isCoordinate("settlement.dar"));
        assertFalse(SetupArtifacts.isCoordinate("a:b"));
        assertFalse(SetupArtifacts.isCoordinate("a:b:c:d"));
        assertFalse(SetupArtifacts.isCoordinate("dir/a:b:c"));
    }


    @Test
    void itsFileIsWhereARepositoryKeepsIt() {
        assertEquals(STR_PATH, SetupArtifacts.strPathIn(
                "com.example.demo:demo-registry:0.1.0", SetupArtifacts.STR_EXT_DAR));
        assertEquals("com/raposza/x/app/1.2/app-1.2.jar",
                SetupArtifacts.strPathIn("com.raposza.x:app:1.2", SetupArtifacts.STR_EXT_JAR));
        assertThrows(IllegalArgumentException.class,
                () -> SetupArtifacts.strPathIn("com.raposza:..:1", SetupArtifacts.STR_EXT_JAR));
        assertThrows(IllegalArgumentException.class,
                () -> SetupArtifacts.strPathIn("com.raposza::1", SetupArtifacts.STR_EXT_JAR));
    }


    @Test
    void aDescriptionFileNamesADarByItsCoordinate() throws IOException {
        Path file = dirTmp.resolve("c.labnet.json");
        Files.writeString(file, "{ \"format\": 2, \"name\": \"c\", \"splice\": \"0.11.0\","
                + " \"web\": { \"domain\": \"c.local\" },"
                + " \"identity\": { \"provider\": \"raposza-oidc\" },"
                + " \"units\": [{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\","
                + " \"dars\": [\"com.example.demo:demo-registry:0.1.0\","
                + " \"dars/local.dar\"] }] }");

        SetupDescription setup = SetupDescription.read(file);

        Path fileKept = SetupArtifacts.fileKept(
                "com.example.demo:demo-registry:0.1.0", SetupArtifacts.STR_EXT_DAR);
        assertEquals(List.of(fileKept, dirTmp.toAbsolutePath().normalize().resolve("dars/local.dar")),
                setup.lstUnit().get(0).lstDar());
        // ONLY THE COORDINATE'S FILE IS ONE TO FETCH.
        assertEquals(List.of(fileKept), SetupArtifacts.lstFileKept(setup));
    }


    @Test
    void aFileIsFetchedWithTheLoginOnceAndKept() throws IOException {
        byte[] arrDar = "a dar".getBytes(StandardCharsets.UTF_8);
        String strWant = "Basic " + Base64.getEncoder()
                .encodeToString("reader:s3cr3t".getBytes(StandardCharsets.UTF_8));
        int[] arrCount = new int[1];
        HttpServer server = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/repo/", exchange -> {
            arrCount[0]++;
            boolean flagLogin = strWant.equals(
                    exchange.getRequestHeaders().getFirst("Authorization"));
            boolean flagPath = ("/repo/" + STR_PATH).equals(exchange.getRequestURI().getPath());
            if (flagLogin && flagPath) {
                exchange.sendResponseHeaders(200, arrDar.length);
                exchange.getResponseBody().write(arrDar);
            }
            else {
                exchange.sendResponseHeaders(flagLogin ? 404 : 401, -1);
            }
            exchange.close();
        });
        server.start();
        try {
            Path dirRepo = dirTmp.resolve("repository");
            Path fileSettings = dirTmp.resolve("maven.properties");
            String strUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/repo";
            Files.writeString(fileSettings, "url=" + strUrl + "\nuser=reader\npassword=s3cr3t\n");
            Path file = dirRepo.resolve(STR_PATH);

            List<String> lstLine = SetupArtifacts.lstFetch(List.of(file), dirRepo, fileSettings);

            assertTrue(lstLine.get(0).startsWith("  fetched  " + STR_PATH), lstLine.get(0));
            assertEquals("a dar", Files.readString(file));
            // A RELEASE IS NEVER OVERWRITTEN: not asked for again.
            lstLine = SetupArtifacts.lstFetch(List.of(file), dirRepo, fileSettings);
            assertTrue(lstLine.get(0).startsWith("  kept     " + STR_PATH), lstLine.get(0));
            assertEquals(1, arrCount[0]);

            // A WRONG LOGIN REFUSES THE SETUP, names the address, not the login.
            Files.writeString(fileSettings, "url=" + strUrl + "\nuser=reader\npassword=wrong\n");
            Path fileOther = dirRepo.resolve("com/raposza/x/app/1.2/app-1.2.jar");
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> SetupArtifacts.lstFetch(List.of(fileOther), dirRepo, fileSettings));
            assertTrue(ex.getMessage().contains("answered 401"), ex.getMessage());
            assertFalse(ex.getMessage().contains("wrong"), ex.getMessage());
            assertFalse(Files.exists(fileOther));
            assertFalse(Files.exists(fileOther.resolveSibling("app-1.2.jar.part")));
        }
        finally {
            server.stop(0);
        }
    }


    /**
     * @param fileZip the zip to write
     * @param arrName its entries' names; each holds its own name as text
     */
    private static void writeZip(Path fileZip, String... arrName) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(fileZip))) {
            for (String strName : arrName) {
                out.putNextEntry(new ZipEntry(strName));
                out.write(strName.getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
    }


    @Test
    void aWebRootByCoordinateIsItsWebZipUnpackedBesideIt() throws IOException {
        assertEquals("com/example/demo/seller-app/0.1.0/seller-app-0.1.0-web.zip",
                SetupArtifacts.strPathInWeb("com.example.demo:seller-app:0.1.0"));
        Path dirRepo = dirTmp.resolve("repository").toAbsolutePath().normalize();
        Path dirVersion = Files.createDirectories(
                dirRepo.resolve("com/example/demo/seller-app/0.1.0"));
        Path dirWeb = dirVersion.resolve("seller-app-0.1.0-web");
        assertEquals(dirVersion.resolve("seller-app-0.1.0-web.zip"),
                SetupArtifacts.fileZipOf(dirWeb));
        writeZip(SetupArtifacts.fileZipOf(dirWeb), "index.html", "assets/app.js");

        List<String> lstLine = SetupArtifacts.lstUnpack(List.of(dirWeb), dirRepo);

        assertTrue(lstLine.get(0).startsWith("  unpacked "), lstLine.get(0));
        assertTrue(lstLine.get(0).endsWith("2 files"), lstLine.get(0));
        assertEquals("index.html", Files.readString(dirWeb.resolve("index.html")));
        assertEquals("assets/app.js", Files.readString(dirWeb.resolve("assets/app.js")));
        assertFalse(Files.exists(dirVersion.resolve("seller-app-0.1.0-web.part")));
        // A RELEASE IS NEVER OVERWRITTEN: not unpacked again.
        lstLine = SetupArtifacts.lstUnpack(List.of(dirWeb), dirRepo);
        assertTrue(lstLine.get(0).startsWith("  kept     "), lstLine.get(0));
    }


    @Test
    void aZipEntryCannotLeaveTheDirectoryItIsUnpackedIn() throws IOException {
        Path dirRepo = dirTmp.resolve("repository").toAbsolutePath().normalize();
        Path dirVersion = Files.createDirectories(dirRepo.resolve("com/raposza/x/app/1.2"));
        Path dirWeb = dirVersion.resolve("app-1.2-web");
        writeZip(SetupArtifacts.fileZipOf(dirWeb), "index.html", "../evil.txt");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupArtifacts.lstUnpack(List.of(dirWeb), dirRepo));

        assertTrue(ex.getMessage().contains("../evil.txt"), ex.getMessage());
        assertFalse(Files.exists(dirWeb));
        assertFalse(Files.exists(dirVersion.resolve("evil.txt")));
    }


    @Test
    void aWebZipWithoutAnIndexAtTheTopIsRefused() throws IOException {
        Path dirRepo = dirTmp.resolve("repository").toAbsolutePath().normalize();
        Path dirVersion = Files.createDirectories(dirRepo.resolve("com/raposza/x/app/1.3"));
        Path dirWeb = dirVersion.resolve("app-1.3-web");
        writeZip(SetupArtifacts.fileZipOf(dirWeb), "site/index.html");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupArtifacts.lstUnpack(List.of(dirWeb), dirRepo));

        assertTrue(ex.getMessage().contains("no index.html"), ex.getMessage());
        assertFalse(Files.exists(dirWeb));
    }


    @Test
    void aLoginIsNotSentOverHttpToAnotherMachine() throws IOException {
        Path dirRepo = dirTmp.resolve("repository");
        Path fileSettings = dirTmp.resolve("maven.properties");
        Files.writeString(fileSettings,
                "url=http://repo.example.invalid/repo\nuser=reader\npassword=s3cr3t\n");
        Path file = dirRepo.resolve(STR_PATH);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupArtifacts.lstFetch(List.of(file), dirRepo, fileSettings));

        // REFUSED BEFORE A REQUEST: a request to that name would have failed as a GET.
        assertTrue(ex.getMessage().contains("only sent over https"), ex.getMessage());
        assertTrue(ex.getMessage().contains("maven.properties"), ex.getMessage());
        assertFalse(ex.getMessage().contains("GET "), ex.getMessage());
        assertFalse(ex.getMessage().contains("s3cr3t"), ex.getMessage());
        assertFalse(ex.getMessage().contains("reader"), ex.getMessage());
        assertFalse(Files.exists(file));

        assertTrue(SetupArtifacts.isLoginSendable("https://repo.example.com/repo"));
        assertTrue(SetupArtifacts.isLoginSendable("HTTPS://repo.example.com/repo"));
        assertTrue(SetupArtifacts.isLoginSendable("http://127.0.0.1:8081/repo"));
        assertTrue(SetupArtifacts.isLoginSendable("http://localhost:8081/repo"));
        assertTrue(SetupArtifacts.isLoginSendable("http://[::1]:8081/repo"));
        assertFalse(SetupArtifacts.isLoginSendable("http://repo.example.com/repo"));
        assertFalse(SetupArtifacts.isLoginSendable("http://127.0.0.1.example.com/repo"));
        assertFalse(SetupArtifacts.isLoginSendable("http://localhost.example.com/repo"));
        assertFalse(SetupArtifacts.isLoginSendable("http://10.0.0.5:8081/repo"));
        assertFalse(SetupArtifacts.isLoginSendable("ftp://127.0.0.1/repo"));
        assertFalse(SetupArtifacts.isLoginSendable("not a url"));
    }


    @Test
    void withoutARepositorySetMavenCentralIsAskedWithoutALogin() throws IOException {
        SetupArtifacts.Repository repository =
                SetupArtifacts.repositoryOf(dirTmp.resolve("absent.properties"));

        assertEquals("https://repo1.maven.org/maven2", repository.strUrl());
        assertEquals("", repository.strUser());
        assertEquals("", repository.strPassword());
        assertTrue(repository.strOrigin().contains("absent.properties"), repository.strOrigin());

        // A FILE WITHOUT A URL names no repository either.
        Path fileSettings = dirTmp.resolve("maven.properties");
        Files.writeString(fileSettings, "url=\nuser=\npassword=\n");
        assertEquals("https://repo1.maven.org/maven2",
                SetupArtifacts.repositoryOf(fileSettings).strUrl());

        // ONE THAT IS SET IS THE ONE ASKED, and its login is not printed.
        Files.writeString(fileSettings,
                "url=https://repo.example.com/repo\nuser=reader\npassword=s3cr3t\n");
        repository = SetupArtifacts.repositoryOf(fileSettings);
        assertEquals("https://repo.example.com/repo", repository.strUrl());
        assertEquals("reader", repository.strUser());
        assertEquals("https://repo.example.com/repo", repository.toString());
    }


    @Test
    void aLoginWithoutAnAddressIsRefusedAndNotSentToMavenCentral() throws IOException {
        Path dirRepo = dirTmp.resolve("repository");
        Path fileSettings = dirTmp.resolve("maven.properties");
        Files.writeString(fileSettings, "user=reader\npassword=s3cr3t\n");
        Path file = dirRepo.resolve(STR_PATH);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupArtifacts.lstFetch(List.of(file), dirRepo, fileSettings));

        assertTrue(ex.getMessage().contains("not sent to Maven Central"), ex.getMessage());
        assertTrue(ex.getMessage().contains("maven.properties"), ex.getMessage());
        assertFalse(ex.getMessage().contains("GET "), ex.getMessage());
        assertFalse(ex.getMessage().contains("s3cr3t"), ex.getMessage());
        assertFalse(ex.getMessage().contains("reader"), ex.getMessage());
        assertFalse(Files.exists(file));
    }
}
