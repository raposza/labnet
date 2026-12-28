// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.raposza.runtime.process.AppSpec;
import com.raposza.runtime.process.AppSupervisor;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What a setup's apps are wired with and what its entry point serves, with
 * nothing started.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T18:50:57Z
 */
class SetupRunnerTest {

    @TempDir
    Path dirTmp;


    private SetupDescription setupExample() throws IOException {
        Path file = dirTmp.resolve("demo.labnet.json");
        Files.writeString(file, SetupDescriptionTest.STR_EXAMPLE);
        return SetupDescription.read(file);
    }


    private List<AppSpec> lstSpecExample(SetupDescription setup) throws IOException {
        Path fileSecrets = dirTmp.resolve("demo.properties");
        Files.writeString(fileSecrets, "intermediary/some-secret=s3cr3t\n");
        LocalNetPorts portsNode = LocalNetPorts.ofRoles(setup.lstRole(),
                LocalNetPorts.N_PORT_FIRST_DEFAULT, LocalNetPorts.N_PORT_UI_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_POSTGRES_DEFAULT);
        return SetupRunner.lstSpec(setup, portsNode, SetupPorts.of(setup),
                dirTmp.resolve("run"), fileSecrets);
    }


    @Test
    void aUnitsAppServerIsWiredAsTheFormatSays() throws IOException {
        List<AppSpec> lstSpec = lstSpecExample(setupExample());

        assertEquals(4, lstSpec.size());
        AppSpec spec = lstSpec.get(2);
        assertEquals("intermediary-api", spec.strName());
        Map<String, String> map = spec.mapProperty();
        assertEquals("30263", map.get("server.port"));
        assertEquals("127.0.0.1", map.get("server.address"));
        assertEquals("intermediary-api", map.get("raposza.app.name"));
        assertEquals("intermediary", map.get("raposza.unit.name"));
        assertNull(map.get("raposza.unit.oidc.issuer"));
        assertEquals("127.0.0.1", map.get("raposza.unit.ledger.host"));
        assertEquals("30040", map.get("raposza.unit.ledger.port"));
        assertEquals("http://127.0.0.1:30042", map.get("raposza.unit.ledger.json-url"));
        assertEquals("http://127.0.0.1:30043", map.get("raposza.unit.validator.url"));
        assertEquals("http://127.0.0.1:30250", map.get("raposza.unit.scan.url"));
        // THE UNIT HAS `pqs` TRUE: its own database on the stack's cluster.
        assertEquals("jdbc:postgresql://127.0.0.1:32101/pqs_intermediary?currentSchema=pqs",
                map.get("raposza.unit.pqs.jdbc-url"));
        assertEquals(LocalNetSpec.STR_DB_USER, map.get("raposza.unit.pqs.user"));
        assertEquals(LocalNetSpec.STR_DB_PASSWORD, map.get("raposza.unit.pqs.password"));
        // THE APP'S OWN LEDGER USER, named as the app - format 2, section 8.
        assertEquals("intermediary-api", map.get("raposza.unit.ledger.user"));
        assertEquals("http://127.0.0.1:30261", map.get("raposza.link.demo-bridge.url"));
        assertEquals("value", map.get("some.app.key"));
        assertEquals(Map.of("SOME_APP_SECRET", "s3cr3t"), spec.mapSecret());
        assertEquals(URI.create("http://127.0.0.1:30263/actuator/health"), spec.uriHealth());
        assertEquals(dirTmp.resolve("run").resolve("apps").resolve("intermediary-api"),
                spec.dirWork());
    }


    @Test
    void eachAppServerHasItsOwnPortUserAndLinkWithinTheUnit() throws IOException {
        AppSpec spec = lstSpecExample(setupExample()).get(3);

        assertEquals("intermediary-reports", spec.strName());
        assertEquals("30264", spec.mapProperty().get("server.port"));
        assertEquals("intermediary", spec.mapProperty().get("raposza.unit.name"));
        assertEquals("intermediary-reports",
                spec.mapProperty().get("raposza.unit.ledger.user"));
        assertEquals("http://127.0.0.1:30263",
                spec.mapProperty().get("raposza.link.intermediary-api.url"));
        assertEquals(List.of("intermediary-api"), spec.lstDependsOn());
        assertEquals(Map.of(), spec.mapSecret());
    }


    @Test
    void withAProviderEachAppServerGetsItsOwnClient() throws IOException {
        SetupDescription setup = setupExample();
        Path fileSecrets = dirTmp.resolve("demo.properties");
        Files.writeString(fileSecrets, "intermediary/some-secret=s3cr3t\n");
        LocalNetPorts portsNode = LocalNetPorts.ofRoles(setup.lstRole(),
                LocalNetPorts.N_PORT_FIRST_DEFAULT, LocalNetPorts.N_PORT_UI_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_POSTGRES_DEFAULT);

        List<AppSpec> lstSpec = SetupRunner.lstSpec(setup, portsNode, SetupPorts.of(setup),
                dirTmp.resolve("run"), fileSecrets, "http://127.0.0.1:30360",
                Map.of("intermediary-api", "one", "intermediary-reports", "two"));

        AppSpec specApi = lstSpec.get(2);
        assertEquals("http://127.0.0.1:30360",
                specApi.mapProperty().get("raposza.unit.oidc.issuer"));
        assertEquals("intermediary-api", specApi.mapProperty().get("raposza.unit.oidc.client-id"));
        // ONE AUDIENCE FOR THE SETUP, which its participants demand.
        assertEquals("labnet-demo", specApi.mapProperty().get("raposza.unit.oidc.audience"));
        assertEquals("labnet-demo",
                lstSpec.get(3).mapProperty().get("raposza.unit.oidc.audience"));
        assertEquals(Map.of("SOME_APP_SECRET", "s3cr3t", "RAPOSZA_UNIT_OIDC_CLIENT_SECRET", "one"),
                specApi.mapSecret());
        AppSpec specReports = lstSpec.get(3);
        assertEquals("intermediary-reports",
                specReports.mapProperty().get("raposza.unit.oidc.client-id"));
        assertEquals(Map.of("RAPOSZA_UNIT_OIDC_CLIENT_SECRET", "two"), specReports.mapSecret());
        // A STANDALONE APP GETS NOTHING OF THE PROVIDER.
        assertNull(lstSpec.get(0).mapProperty().get("raposza.unit.oidc.issuer"));
        assertEquals(Map.of(), lstSpec.get(0).mapSecret());
    }


    @Test
    void anAppServerGetsTheProvidersBrowserAddressAndItsOwnRedirect() throws IOException {
        SetupDescription setup = setupExample();
        Path fileSecrets = dirTmp.resolve("demo.properties");
        Files.writeString(fileSecrets, "intermediary/some-secret=s3cr3t\n");
        LocalNetPorts portsNode = LocalNetPorts.ofRoles(setup.lstRole(),
                LocalNetPorts.N_PORT_FIRST_DEFAULT, LocalNetPorts.N_PORT_UI_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_POSTGRES_DEFAULT);

        List<AppSpec> lstSpec = SetupRunner.lstSpec(setup, portsNode, SetupPorts.of(setup),
                dirTmp.resolve("run"), fileSecrets, "http://127.0.0.1:30260", Map.of(),
                strHost -> LocalNetUi.strOrigin("https", strHost, 443));

        Map<String, String> mapApi = lstSpec.get(2).mapProperty();
        assertEquals("http://127.0.0.1:30260", mapApi.get("raposza.unit.oidc.issuer"));
        assertEquals("https://oidc.demo.local", mapApi.get("raposza.unit.oidc.browser-url"));
        assertEquals("https://intermediary.demo.local/api/oidc/callback",
                mapApi.get("raposza.unit.oidc.redirect-url"));
        assertEquals("https://intermediary.demo.local/reports/oidc/callback",
                lstSpec.get(3).mapProperty().get("raposza.unit.oidc.redirect-url"));
        assertNull(lstSpec.get(0).mapProperty().get("raposza.unit.oidc.browser-url"));
        // NOTHING IS FORWARDED TO IT: no address.
        assertNull(SetupRunner.strUrlRedirect(setup.lstUnit().get(0), "other", "demo.local",
                strHost -> strHost));
    }


    @Test
    void aFrontNamedAsTheProvidersPageIsRefused() throws IOException {
        Path file = dirTmp.resolve("o.labnet.json");
        Files.writeString(file, "{ \"format\": 2, \"name\": \"o\", \"splice\": \"0.11.0\","
                + " \"web\": { \"domain\": \"o.local\" },"
                + " \"identity\": { \"provider\": \"raposza-oidc\" },"
                + " \"units\": [{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\","
                + " \"users\": [\"operator\"],"
                + " \"web\": { \"host\": \"oidc\", \"root\": \"web\" } }] }");
        SetupDescription setup = SetupDescription.read(file);

        IllegalArgumentException ex = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class, () -> SetupRunner.requireFrontsFree(setup));

        assertTrue(ex.getMessage().contains("identity provider"), ex.getMessage());
    }


    @Test
    void aStandaloneAppGetsNothingOfAUnit() throws IOException {
        AppSpec spec = lstSpecExample(setupExample()).get(0);

        assertEquals("demo-bridge", spec.strName());
        assertEquals("demo-bridge", spec.mapProperty().get("raposza.app.name"));
        assertEquals("30261", spec.mapProperty().get("server.port"));
        assertEquals("http://127.0.0.1:30262",
                spec.mapProperty().get("raposza.link.demo-mock.url"));
        for (String strKey : spec.mapProperty().keySet()) {
            assertFalse(strKey.startsWith("raposza.unit."), strKey);
        }
    }


    @Test
    void aUnitsPqsNameIsNoAppsName() throws IOException {
        Path file = dirTmp.resolve("p.labnet.json");
        Files.writeString(file, "{ \"format\": 2, \"name\": \"p\", \"splice\": \"0.11.0\","
                + " \"web\": { \"domain\": \"p.local\" },"
                + " \"identity\": { \"provider\": \"raposza-oidc\" },"
                + " \"units\": [{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\","
                + " \"pqs\": true }],"
                + " \"standalone\": [{ \"name\": \"pqs-seller\", \"scope\": \"test\","
                + " \"jar\": \"a.jar\", \"health\": \"/h\" }] }");
        SetupDescription setup = SetupDescription.read(file);

        IllegalArgumentException ex = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class, () -> SetupRunner.requirePqsNamesFree(setup));

        assertTrue(ex.getMessage().contains("pqs-seller"), ex.getMessage());
        // THE FORMAT'S OWN EXAMPLE, PQS on the intermediary, is free of it.
        SetupRunner.requirePqsNamesFree(setupExample());
    }


    @Test
    void aFrontNamedAsAParticipantsPageIsRefused() throws IOException {
        for (String strHost : List.of("seller-wallet", "seller-ans", "sv-wallet")) {
            Path file = dirTmp.resolve("f.labnet.json");
            Files.writeString(file, "{ \"format\": 2, \"name\": \"f\", \"splice\": \"0.11.0\","
                    + " \"web\": { \"domain\": \"f.local\" },"
                    + " \"identity\": { \"provider\": \"raposza-oidc\" },"
                    + " \"units\": [{ \"name\": \"seller\", \"position\": 1, \"scope\": \"test\" },"
                    + " { \"name\": \"buyer\", \"position\": 3, \"scope\": \"test\","
                    + " \"web\": { \"host\": \"" + strHost + "\", \"root\": \"web\" } }] }");
            SetupDescription setup = SetupDescription.read(file);

            IllegalArgumentException ex = org.junit.jupiter.api.Assertions.assertThrows(
                    IllegalArgumentException.class, () -> SetupRunner.requireFrontsFree(setup));

            assertTrue(ex.getMessage().contains(strHost), ex.getMessage());
            // UNDER .localhost NO PAGE HAS THAT NAME, so the front may.
            SetupRunner.requireFrontsFree(SetupRunner.setupOn(setup, "localhost"));
        }
        SetupRunner.requireFrontsFree(setupExample());
    }


    @Test
    void theAppsStartInTheOrderTheirLinksRequire() throws IOException {
        AppSupervisor supervisor = new AppSupervisor(lstSpecExample(setupExample()));

        assertEquals(List.of("demo-mock", "demo-bridge", "intermediary-api",
                "intermediary-reports"), supervisor.lstStartOrder());
    }


    @Test
    void everyFrontIsAVhostOfTheOneEntryPoint() throws IOException {
        SetupDescription setup = setupExample();

        List<LocalNetUi.Site> lstSite = SetupRunner.lstSiteEntry(setup, SetupPorts.of(setup));

        assertEquals(1, lstSite.size());
        assertEquals(31230, lstSite.get(0).nPort());
        List<LocalNetUi.Vhost> lstVhost = lstSite.get(0).lstVhost();
        assertEquals(3, lstVhost.size());

        LocalNetUi.Vhost vhostUnit = lstVhost.get(0);
        assertEquals("intermediary.demo.local", vhostUnit.strHost());
        assertTrue(Path.of(vhostUnit.strApp()).isAbsolute());
        assertEquals(List.of(new LocalNetUi.Route("/api", "http://127.0.0.1:30263"),
                new LocalNetUi.Route("/reports", "http://127.0.0.1:30264")),
                vhostUnit.lstRoute());

        LocalNetUi.Vhost vhostBridge = lstVhost.get(1);
        assertEquals("bridge.demo.local", vhostBridge.strHost());
        assertNull(vhostBridge.strApp());
        assertEquals(List.of(new LocalNetUi.Route("/", "http://127.0.0.1:30261")),
                vhostBridge.lstRoute());
        assertEquals("demo.demo.local", lstVhost.get(2).strHost());
    }


    @Test
    void splicesOwnPagesStandBehindTheEntryPointEachHostOnce() throws IOException {
        SetupDescription setup = setupExample();
        LocalNetPorts portsNode = LocalNetPorts.ofRoles(setup.lstRole(),
                LocalNetPorts.N_PORT_FIRST_DEFAULT, LocalNetPorts.N_PORT_UI_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_POSTGRES_DEFAULT);
        Map<String, Integer> mapPort = new LinkedHashMap<>();
        for (String strRole : portsNode.lstRoleLive()) {
            mapPort.put(strRole, Integer.valueOf(31230));
        }
        List<LocalNetUi.Site> lstSiteSplice = LocalNetUi.lstSite("127.0.0.1", portsNode, mapPort,
                Map.of(), Map.of(), LocalNetAuth.ofUnsafe(), "demo.local");
        List<LocalNetUi.Vhost> lstTaken = SetupRunner
                .lstSiteEntry(setup, SetupPorts.of(setup), true).get(0).lstVhost();

        List<LocalNetUi.Vhost> lstAdded = SetupRunner.lstVhostSplice(lstSiteSplice,
                dirTmp.resolve("web-uis"), lstTaken);

        Set<String> setHost = new LinkedHashSet<>();
        String strConfigSv = null;
        for (LocalNetUi.Vhost vhost : lstAdded) {
            assertTrue(setHost.add(vhost.strHost()), vhost.strHost());
            if (vhost.strApp() != null)
                assertTrue(Path.of(vhost.strApp()).isAbsolute(), vhost.strApp());
            if ("sv.demo.local".equals(vhost.strHost()))
                strConfigSv = vhost.strConfigJs();
        }
        assertTrue(setHost.contains("sv.demo.local"), setHost.toString());
        assertTrue(setHost.contains("scan.demo.local"), setHost.toString());
        assertTrue(setHost.contains("sv-wallet.demo.local"), setHost.toString());
        assertTrue(setHost.contains("intermediary-wallet.demo.local"), setHost.toString());
        assertTrue(setHost.contains("intermediary-ans.demo.local"), setHost.toString());
        // A FRONT'S NAME IS THE FRONT'S, and the control interface's its own.
        assertFalse(setHost.contains("intermediary.demo.local"), setHost.toString());
        assertFalse(setHost.contains("labnet.demo.local"), setHost.toString());
        // EACH PAGE IS CONFIGURED FOR THE ENTRY PORT, so it calls back there.
        assertTrue(strConfigSv != null
                && strConfigSv.contains("http://sv.demo.local:31230/api/sv"), strConfigSv);
    }


    @Test
    void theControlInterfaceIsTheLastFrontOfTheEntryPoint() throws IOException {
        SetupDescription setup = setupExample();

        List<LocalNetUi.Vhost> lstVhost = SetupRunner
                .lstSiteEntry(setup, SetupPorts.of(setup), true).get(0).lstVhost();

        assertEquals(4, lstVhost.size());
        assertEquals("labnet.demo.local", lstVhost.get(3).strHost());
        assertEquals(List.of(new LocalNetUi.Route("/", "http://127.0.0.1:31231")),
                lstVhost.get(3).lstRoute());
    }
}
