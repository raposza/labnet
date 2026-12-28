// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A setup whose files are named by path in a server bundle - ticket
 * labnet-27: packed, unpacked somewhere else, and read there.
 *
 * NOT SHOWN HERE: the whole of a bundle, which needs a Splice bundle.
 *
 * Author Claude/bentzn
 * Generated 2026-12-23T14:43:13Z
 */
class SetupBundlePathsTest {

    private static final String STR_COORDINATE = "com.demo:shared:1.0.0";

    @TempDir
    Path dirTmp;

    private final List<String> lstLog = new ArrayList<>();


    private Path write(String strPath, String strText) throws IOException {
        Path file = dirTmp.resolve(strPath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, strText);
        return file;
    }


    @BeforeEach
    void files() throws IOException {
        write("work/dars/a/model.dar", "A");
        write("work/dars/b/model.dar", "B");
        write("apps/seller-app.jar", "JAR");
        write("work/web/seller/index.html", "INDEX");
        write("work/web/seller/assets/app.js", "SCRIPT");
    }


    private SetupDescription setup(String strDars) throws IOException {
        return SetupDescription.read(write("work/demo.labnet.json",
                "{ \"format\": 2, \"name\": \"demo\", \"splice\": \"0.11.0\","
                        + " \"web\": { \"domain\": \"demo.local\" },"
                        + " \"identity\": { \"provider\": \"raposza-oidc\" },"
                        + " \"units\": [{ \"name\": \"seller\", \"position\": 1,"
                        + " \"scope\": \"test\", \"dars\": [" + strDars + "],"
                        + " \"users\": [\"operator\"], \"apps\": [{ \"name\": \"seller-app\","
                        + " \"jar\": \"../apps/seller-app.jar\", \"health\": \"/h\","
                        + " \"settings\": { \"some.number\": 1.5, \"some.text\": \"\u00e6\" } }],"
                        + " \"web\": { \"host\": \"seller\", \"root\": \"web/seller\","
                        + " \"fallback\": \"index.html\" } }],"
                        + " \"standalone\": [{ \"name\": \"other\", \"scope\": \"test\","
                        + " \"jar\": \"../apps/seller-app.jar\", \"health\": \"/h\" }] }"));
    }


    private static String strField(byte[] arr, int nAt, int cntMax) {
        int cnt = 0;
        while (cnt < cntMax && arr[nAt + cnt] != 0) {
            cnt++;
        }
        return new String(arr, nAt, cnt, StandardCharsets.UTF_8);
    }


    /**
     * @return how many files the archive held
     */
    static int cntUnpack(byte[] arr, Path dirOut) throws IOException {
        int cntFile = 0;
        int nAt = 0;
        String strLong = null;
        while (nAt < arr.length && arr[nAt] != 0) {
            int nSize = Integer.parseInt(strField(arr, nAt + 124, 12).trim(), 8);
            int nAtContent = nAt + TarOut.N_BLOCK;
            if (arr[nAt + 156] == 'L') {
                strLong = strField(arr, nAtContent, nSize);
            }
            else {
                Path file = dirOut.resolve(strLong != null ? strLong : strField(arr, nAt, 100));
                strLong = null;
                Files.createDirectories(file.getParent());
                Files.write(file, Arrays.copyOfRange(arr, nAtContent, nAtContent + nSize));
                cntFile++;
            }
            nAt = nAtContent + (nSize + TarOut.N_BLOCK - 1) / TarOut.N_BLOCK * TarOut.N_BLOCK;
        }
        return cntFile;
    }


    @Test
    void filesNamedByPathArePackedAndThePackedDescriptionNamesThem() throws IOException {
        SetupDescription setup = setup("\"dars/a/model.dar\", \"dars/b/model.dar\", \""
                + STR_COORDINATE + "\"");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        List<String> lstManifest;
        try (TarOut tar = new TarOut(bytes)) {
            SetupBundle bundle = new SetupBundle(tar, "labnet-demo", lstLog::add);
            bundle.setup("demo", setup.file(), SetupBundleFiles.of(setup), 1000L);
            lstManifest = bundle.lstManifest();
        }
        Path dirOut = dirTmp.resolve("server");
        // The description, two DARs, ONE jar though two apps name it, two web files.
        assertEquals(6, cntUnpack(bytes.toByteArray(), dirOut));

        Path dirSetups = dirOut.resolve("labnet-demo/setups").toAbsolutePath().normalize();
        SetupDescription setupOut = SetupDescription.read(
                dirSetups.resolve("demo.labnet.json"));
        SetupDescription.Unit unit = setupOut.lstUnit().get(0);
        assertEquals("A", Files.readString(unit.lstDar().get(0)));
        assertEquals("B", Files.readString(unit.lstDar().get(1)));
        assertEquals(SetupArtifacts.fileKept(STR_COORDINATE, SetupArtifacts.STR_EXT_DAR),
                unit.lstDar().get(2));
        assertEquals("JAR", Files.readString(unit.lstApp().get(0).fileJar()));
        assertEquals(unit.lstApp().get(0).fileJar(),
                setupOut.lstStandalone().get(0).app().fileJar());
        Path dirRoot = unit.front().dirRoot();
        assertEquals("INDEX", Files.readString(dirRoot.resolve("index.html")));
        assertEquals("SCRIPT", Files.readString(dirRoot.resolve("assets/app.js")));
        for (Path path : List.of(unit.lstDar().get(0), unit.lstDar().get(1),
                unit.lstApp().get(0).fileJar(), dirRoot)) {
            assertTrue(path.startsWith(dirSetups), path.toString());
        }
        // NOTHING ELSE OF THE FILE HAS CHANGED.
        assertEquals(setup.lstUnit().get(0).lstApp().get(0).mapSetting(),
                unit.lstApp().get(0).mapSetting());
        assertEquals(setup.strDomainWeb(), setupOut.strDomainWeb());

        String strManifest = String.join("\n", lstManifest);
        for (Path file : List.of(unit.lstDar().get(0), unit.lstDar().get(1),
                unit.lstApp().get(0).fileJar(), dirRoot.resolve("index.html"),
                dirRoot.resolve("assets/app.js"), setupOut.file())) {
            String strPath = "setups/" + dirSetups.relativize(file).toString()
                    .replace('\\', '/');
            assertTrue(strManifest.contains(strPath + "  sha256 "
                    + SetupArtifacts.strSha256(file)), strPath + " in " + strManifest);
        }
        assertFalse(lstLog.isEmpty());
    }


    @Test
    void aDescriptionWithoutPathsIsPackedAsItIs() throws IOException {
        SetupDescription setup = SetupDescription.read(write("work/plain.labnet.json",
                "{\"format\":2,   \"name\":\"plain\",\"splice\":\"0.11.0\","
                        + "\"web\":{\"domain\":\"p.local\"},"
                        + "\"identity\":{\"provider\":\"raposza-oidc\"},\"units\":[{\"name\":\"seller\","
                        + "\"position\":1,\"scope\":\"test\",\"dars\":[\"" + STR_COORDINATE
                        + "\"]}]}"));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (TarOut tar = new TarOut(bytes)) {
            new SetupBundle(tar, "labnet-plain", lstLog::add).setup("plain", setup.file(),
                    SetupBundleFiles.of(setup), 1000L);
        }
        Path dirOut = dirTmp.resolve("server");
        assertEquals(1, cntUnpack(bytes.toByteArray(), dirOut));
        assertEquals(Files.readString(setup.file()), Files.readString(
                dirOut.resolve("labnet-plain/setups/plain.labnet.json")));
    }


    @Test
    void theInstructionsAreAtTheTopOfTheArchive() throws IOException {
        SetupDescription setup = setup("\"dars/a/model.dar\"");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (TarOut tar = new TarOut(bytes)) {
            new SetupBundle(tar, "labnet-demo", lstLog::add).instructions(setup, false, true,
                    1000L);
        }
        Path dirOut = dirTmp.resolve("server");
        assertEquals(1, cntUnpack(bytes.toByteArray(), dirOut));

        String strText = Files.readString(dirOut.resolve("labnet-demo/instructions.md"));
        assertTrue(strText.startsWith("# Start demo on this server\n"), strText);
        assertTrue(strText.contains("under `demo.local`"), strText);
    }


    @Test
    void aPathThatDoesNotExistIsRefusedByName() throws IOException {
        Files.delete(dirTmp.resolve("apps/seller-app.jar"));
        SetupDescription setup = setup("\"dars/a/model.dar\", \"dars/none.dar\"");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupBundleFiles.of(setup));

        assertTrue(ex.getMessage().contains("seller: the DAR dars/none.dar"), ex.getMessage());
        assertTrue(ex.getMessage().contains("seller-app: the jar ../apps/seller-app.jar"),
                ex.getMessage());
        assertFalse(ex.getMessage().contains("model.dar"), ex.getMessage());
    }
}
