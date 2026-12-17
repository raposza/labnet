// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The description file, format 2: what is read, and what is refused.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T17:54:31Z, format 2 2026-12-16T06:35:41Z
 */
class SetupDescriptionTest {

    /** The example of `plans/description-format-v2.md`, section 1. */
    static final String STR_EXAMPLE = """
            {
              "format": 2,
              "name": "pontes",
              "splice": "0.11.0",
              "web": { "domain": "pontes.local" },
              "identity": { "provider": "raposza-oidc" },
              "units": [
                {
                  "name": "intermediary",
                  "position": 3,
                  "scope": "deliverable",
                  "pqs": true,
                  "dars": ["dars/settlement.dar"],
                  "users": ["operator", "reporter"],
                  "apps": [
                    {
                      "name": "intermediary-api",
                      "jar": "apps/intermediary-api.jar",
                      "health": "/actuator/health",
                      "user": "operator",
                      "links": ["pontes-bridge"],
                      "settings": { "some.app.key": "value" },
                      "secrets": { "some.app.secret": "intermediary/some-secret" }
                    },
                    {
                      "name": "intermediary-reports",
                      "jar": "apps/intermediary-reports.jar",
                      "health": "/actuator/health",
                      "user": "reporter",
                      "links": ["intermediary-api"]
                    }
                  ],
                  "web": {
                    "host": "intermediary",
                    "root": "web/intermediary",
                    "fallback": "index.html",
                    "forward": { "/api": "intermediary-api", "/reports": "intermediary-reports" }
                  }
                }
              ],
              "standalone": [
                {
                  "name": "pontes-bridge",
                  "scope": "standalone",
                  "jar": "apps/pontes-bridge.jar",
                  "health": "/actuator/health",
                  "links": ["pontes-mock"],
                  "web": { "host": "bridge" }
                },
                {
                  "name": "pontes-mock",
                  "scope": "test",
                  "jar": "apps/pontes-mock.jar",
                  "health": "/mock/",
                  "web": { "host": "pontes" }
                }
              ]
            }
            """;

    @TempDir
    Path dirTmp;


    private Path fileOf(String strJson) throws IOException {
        Path file = dirTmp.resolve("pontes.labnet.json");
        Files.writeString(file, strJson);
        return file;
    }


    /**
     * @param strUnits the entries of `units`, comma separated
     * @param strStandalone the entries of `standalone`, comma separated
     * @return a whole file around them
     */
    private static String strSetup(String strUnits, String strStandalone) {
        return "{ \"format\": 2, \"name\": \"pontes\", \"splice\": \"0.11.0\","
                + " \"web\": { \"domain\": \"pontes.local\" },"
                + " \"identity\": { \"provider\": \"raposza-oidc\" },"
                + " \"units\": [" + strUnits + "], \"standalone\": [" + strStandalone + "] }";
    }


    private static String strUnit(String strName, int nPosition) {
        return "{ \"name\": \"" + strName + "\", \"position\": " + nPosition
                + ", \"scope\": \"test\" }";
    }


    /**
     * @param strName the unit's name
     * @param nPosition its position
     * @param strRest more keys of the unit, each with its leading comma
     * @return a unit with the users `operator` and `reporter`
     */
    private static String strUnitWith(String strName, int nPosition, String strRest) {
        return "{ \"name\": \"" + strName + "\", \"position\": " + nPosition
                + ", \"scope\": \"test\", \"users\": [\"operator\", \"reporter\"]" + strRest
                + " }";
    }


    private static String strApp(String strName, String strRest) {
        return "{ \"name\": \"" + strName + "\", \"jar\": \"apps/" + strName
                + ".jar\", \"health\": \"/h\"" + strRest + " }";
    }


    private String strRefusal(String strJson) throws IOException {
        Path file = fileOf(strJson);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupDescription.read(file));
        return ex.getMessage();
    }


    @Test
    void theFormatsOwnExampleIsRead() throws IOException {
        SetupDescription setup = SetupDescription.read(fileOf(STR_EXAMPLE));

        assertEquals("pontes", setup.strName());
        assertEquals("0.11.0", setup.strSplice());
        assertEquals("pontes.local", setup.strDomainWeb());
        assertEquals("raposza-oidc", setup.strIdentityProvider());

        assertEquals(1, setup.lstUnit().size());
        SetupDescription.Unit unit = setup.lstUnit().get(0);
        assertEquals("intermediary", unit.strName());
        assertEquals(3, unit.nPosition());
        assertEquals(SetupDescription.STR_SCOPE_DELIVERABLE, unit.strScope());
        assertTrue(unit.flagPqs());
        assertEquals(List.of(dirTmp.toAbsolutePath().normalize().resolve("dars/settlement.dar")),
                unit.lstDar());
        assertEquals(List.of("operator", "reporter"), unit.lstUser());

        assertEquals(2, unit.lstApp().size());
        SetupDescription.App appApi = unit.lstApp().get(0);
        assertEquals("intermediary-api", appApi.strName());
        assertEquals(dirTmp.toAbsolutePath().normalize().resolve("apps/intermediary-api.jar"),
                appApi.fileJar());
        assertEquals("/actuator/health", appApi.strHealth());
        assertEquals("operator", appApi.strUser());
        assertEquals(List.of("pontes-bridge"), appApi.lstLink());
        assertEquals(Map.of("some.app.key", "value"), appApi.mapSetting());
        assertEquals(Map.of("some.app.secret", "intermediary/some-secret"), appApi.mapSecret());
        SetupDescription.App appReports = unit.lstApp().get(1);
        assertEquals("intermediary-reports", appReports.strName());
        assertEquals("reporter", appReports.strUser());
        assertEquals(List.of("intermediary-api"), appReports.lstLink());

        assertEquals("intermediary", unit.front().strHost());
        assertEquals(dirTmp.toAbsolutePath().normalize().resolve("web/intermediary"),
                unit.front().dirRoot());
        assertEquals("index.html", unit.front().strFallback());
        assertEquals(Map.of("/api", "intermediary-api", "/reports", "intermediary-reports"),
                unit.front().mapForward());

        assertEquals(2, setup.lstStandalone().size());
        SetupDescription.Standalone bridge = setup.lstStandalone().get(0);
        assertEquals("pontes-bridge", bridge.strName());
        assertEquals("pontes-bridge", bridge.app().strName());
        assertNull(bridge.app().strUser());
        assertEquals(List.of("pontes-mock"), bridge.app().lstLink());
        assertEquals("bridge", bridge.front().strHost());
        assertNull(bridge.front().dirRoot());
        assertEquals(Map.of("/", "pontes-bridge"), bridge.front().mapForward());
        assertEquals("/mock/", setup.lstStandalone().get(1).app().strHealth());

        // A BLANK AT EVERY POSITION NO UNIT HOLDS.
        assertEquals(List.of("sv", "", "", "intermediary"), setup.lstRole());
    }


    @Test
    void aFormatItDoesNotKnowIsRefused() throws IOException {
        String strMessage = strRefusal("{ \"format\": 3, \"something\": \"new\" }");

        assertTrue(strMessage.contains("format"), strMessage);
        assertTrue(strMessage.contains("not 3"), strMessage);
    }


    @Test
    void formatOneIsRefusedByItsNumber() throws IOException {
        String strMessage = strRefusal("{ \"format\": 1, \"units\": [{ \"app\": {} }] }");

        assertTrue(strMessage.contains("reads format 2, not 1"), strMessage);
    }


    @Test
    void theUnitsReplaceTheStockParticipants() throws IOException {
        SetupDescription setup = SetupDescription.read(fileOf(strSetup(
                strUnit("seller", 1) + "," + strUnit("buyer", 2) + ","
                        + strUnit("intermediary", 3),
                "")));

        assertEquals(List.of("sv", "seller", "buyer", "intermediary"), setup.lstRole());
        assertTrue(setup.lstUnit().get(0).lstApp().isEmpty());
        assertNull(setup.lstUnit().get(0).front());

        LocalNetPorts ports = LocalNetPorts.ofRoles(setup.lstRole(),
                LocalNetPorts.N_PORT_FIRST_DEFAULT, LocalNetPorts.N_PORT_UI_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_POSTGRES_DEFAULT);
        assertEquals(LocalNetPorts.N_PORT_FIRST_DEFAULT + 30, ports.nPortLedger("intermediary"));
        // NO app-provider, so no second sequencer and mediator.
        assertFalse(ports.flagAppSynchronizer());
    }


    @Test
    void aUnitMayNotBeNamedSv() throws IOException {
        assertTrue(strRefusal(strSetup(strUnit("sv", 1), "")).contains("units[0].name"));
    }


    @Test
    void aUnitWithPqsAndANameTooLongForItsDatabaseIsRefused() throws IOException {
        String strFits = "a".repeat(SetupPqs.N_NAME_UNIT_MAX);
        String strTooLong = strFits + "a";
        assertEquals(37, SetupPqs.N_NAME_UNIT_MAX);

        String strMessage = strRefusal(strSetup("{ \"name\": \"" + strTooLong
                + "\", \"position\": 1, \"scope\": \"test\", \"pqs\": true }", ""));

        assertTrue(strMessage.contains("units[0].name"), strMessage);
        assertTrue(strMessage.contains("at most 37 characters"), strMessage);
        assertFalse(strMessage.contains("database prefix"), strMessage);
        // THE LONGEST THAT FITS IS READ, and its database is one PqsSpec takes.
        SetupDescription setup = SetupDescription.read(fileOf(strSetup("{ \"name\": \""
                + strFits + "\", \"position\": 1, \"scope\": \"test\", \"pqs\": true }", "")));
        assertTrue(setup.lstUnit().get(0).flagPqs());
        assertEquals(com.raposza.labnet.pqs.PqsSpec.N_PREFIX_MAX,
                SetupPqs.strDatabase(strFits).length());
        // A UNIT WITHOUT PQS KEEPS A NAME OF ANY LENGTH.
        setup = SetupDescription.read(fileOf(strSetup(strUnit(strTooLong, 1), "")));
        assertEquals(strTooLong, setup.lstUnit().get(0).strName());
    }


    @Test
    void aPositionIsHeldOnce() throws IOException {
        String strMessage = strRefusal(strSetup(strUnit("seller", 1) + "," + strUnit("buyer", 1),
                ""));

        assertTrue(strMessage.contains("position 1 is held twice"), strMessage);
    }


    @Test
    void aLinkNamesAStandaloneAppOfTheFile() throws IOException {
        String strMessage = strRefusal(strSetup("",
                "{ \"name\": \"pontes-bridge\", \"scope\": \"standalone\","
                        + " \"jar\": \"apps/bridge.jar\", \"health\": \"/h\","
                        + " \"links\": [\"pontes-mock\"] }"));

        assertTrue(strMessage.contains("links to pontes-mock"), strMessage);
    }


    @Test
    void anAppWithoutAUserTakesTheFirstOfItsUnit() throws IOException {
        SetupDescription setup = SetupDescription.read(fileOf(strSetup(
                strUnitWith("seller", 1, ", \"apps\": [" + strApp("seller", "") + "]"), "")));

        // A UNIT AND ITS APP MAY SHARE A NAME.
        assertEquals("seller", setup.lstUnit().get(0).lstApp().get(0).strName());
        assertEquals("operator", setup.lstUnit().get(0).lstApp().get(0).strUser());
    }


    @Test
    void anAppsUserIsOneOfItsUnitsUsers() throws IOException {
        String strMessage = strRefusal(strSetup(strUnitWith("seller", 1,
                ", \"apps\": [" + strApp("seller-api", ", \"user\": \"nobody\"") + "]"), ""));

        assertTrue(strMessage.contains("units[0].apps[0].user"), strMessage);
    }


    @Test
    void anAppIsNotNamedAsOneOfItsUnitsUsers() throws IOException {
        String strMessage = strRefusal(strSetup(strUnitWith("seller", 1,
                ", \"apps\": [" + strApp("operator", "") + "]"), ""));

        assertTrue(strMessage.contains("units[0].apps[0].name"), strMessage);
        assertTrue(strMessage.contains("operator"), strMessage);
    }


    @Test
    void aWebRootIsAPathOrACoordinate() throws IOException {
        String strCoordinate = "com.raposza.pontes:seller-app:0.1.0";
        SetupDescription setup = SetupDescription.read(fileOf(strSetup(strUnitWith("seller", 1,
                ", \"apps\": [" + strApp("seller-app", "") + "], \"web\": {"
                        + " \"host\": \"seller\", \"root\": \"" + strCoordinate + "\","
                        + " \"forward\": { \"/api\": \"seller-app\" } }"),
                "")));

        Path dirWeb = SetupArtifacts.dirWebKept(strCoordinate);
        assertTrue(dirWeb.endsWith("com/raposza/pontes/seller-app/0.1.0/seller-app-0.1.0-web"),
                dirWeb.toString());
        assertEquals(dirWeb, setup.lstUnit().get(0).front().dirRoot());
        // ITS ZIP IS ONE TO FETCH, the jar named by a path is not.
        assertEquals(List.of(SetupArtifacts.fileZipOf(dirWeb)),
                SetupArtifacts.lstFileKept(setup));
        assertEquals(List.of(dirWeb), SetupArtifacts.lstDirWebKept(setup));
    }


    @Test
    void anAppsNameIsHeldOnceInTheWholeFile() throws IOException {
        String strMessage = strRefusal(strSetup(
                strUnitWith("seller", 1, ", \"apps\": [" + strApp("api", "") + "]") + ","
                        + strUnitWith("buyer", 2, ", \"apps\": [" + strApp("api", "") + "]"),
                ""));

        assertTrue(strMessage.contains("held once in the file: api"), strMessage);
    }


    @Test
    void anAppServerOfAnotherUnitIsNotLinkedTo() throws IOException {
        String strMessage = strRefusal(strSetup(
                strUnitWith("seller", 1, ", \"apps\": [" + strApp("seller-api", "") + "]") + ","
                        + strUnitWith("buyer", 2, ", \"apps\": ["
                                + strApp("buyer-api", ", \"links\": [\"seller-api\"]") + "]"),
                ""));

        assertTrue(strMessage.contains("links to seller-api"), strMessage);
    }


    @Test
    void aPrefixIsForwardedToAnAppServerOfTheSameUnit() throws IOException {
        String strMessage = strRefusal(strSetup(strUnitWith("seller", 1,
                ", \"apps\": [" + strApp("seller-api", "") + "], \"web\": { \"host\": \"seller\","
                        + " \"root\": \"web\", \"forward\": { \"/api\": \"other-api\" } }"),
                ""));

        assertTrue(strMessage.contains("units[0].web.forward"), strMessage);
        assertTrue(strMessage.contains("other-api"), strMessage);
    }


    @Test
    void aKeyTheFormatDoesNotHaveIsRefused() throws IOException {
        String strMessage = strRefusal(strSetup(
                "{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\","
                        + " \"postion\": 2 }",
                ""));

        assertTrue(strMessage.contains("units[0].postion"), strMessage);
    }


    @Test
    void formatOnesAppKeyIsRefused() throws IOException {
        String strMessage = strRefusal(strSetup(
                "{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\","
                        + " \"app\": { \"jar\": \"a.jar\", \"health\": \"/h\" } }",
                ""));

        assertTrue(strMessage.contains("units[0].app"), strMessage);
    }


    @Test
    void aPathIsRelativeToTheFile() throws IOException {
        String strMessage = strRefusal(strSetup(
                "{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\","
                        + " \"dars\": [\"" + dirTmp.toAbsolutePath().toString().replace("\\", "/")
                        + "/x.dar\"] }",
                ""));

        assertTrue(strMessage.contains("units[0].dars[0]"), strMessage);
    }
}
