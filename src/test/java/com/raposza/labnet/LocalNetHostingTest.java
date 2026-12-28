// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The pages under a domain of a private network and on an interface the other
 * machines reach - his decision of 2026-12-10, AGENTS.md section 1.
 *
 * THE CONTROL CAN FAIL: a name left on `.localhost` anywhere - a page, an
 * alias, a config.js origin - shows up in the assertions below, and a check
 * that dialled the wildcard address itself would not answer as loopback does.
 *
 * Author Claude/bentzn
 * Generated 2026-12-13T17:20:17Z
 */
class LocalNetHostingTest {

    private static final String STR_DOMAIN = "demo.corp.local";

    private static final Map<String, Integer> MAP_PORT = Map.of("sv", 4000,
            "app-provider", 3000, "app-user", 2000);


    @Test
    void everyPageIsNamedUnderTheDomain() {
        List<LocalNetUi.Site> lstSite = LocalNetUi.lstSite("127.0.0.1",
                LocalNetPorts.ofBundle(), MAP_PORT, Map.of(), Map.of(),
                LocalNetAuth.ofUnsafe(), STR_DOMAIN);

        List<String> lstUrl = LocalNetUi.lstPage(lstSite).stream()
                .map(LocalNetUi.Page::strUrl).toList();
        assertEquals(List.of("http://sv." + STR_DOMAIN + ":4000",
                "http://scan." + STR_DOMAIN + ":4000",
                "http://sv-wallet." + STR_DOMAIN + ":4000",
                "http://app-provider-wallet." + STR_DOMAIN + ":3000",
                "http://app-provider-ans." + STR_DOMAIN + ":3000",
                "http://app-user-wallet." + STR_DOMAIN + ":2000",
                "http://app-user-ans." + STR_DOMAIN + ":2000"), lstUrl);

        for (LocalNetUi.Site site : lstSite) {
            for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                assertTrue(vhost.strHost().endsWith("." + STR_DOMAIN), vhost.strHost());
                if (vhost.strConfigJs() != null)
                    assertFalse(vhost.strConfigJs().contains(".localhost"),
                            vhost.strHost() + " points at .localhost");
            }
        }
        assertTrue(LocalNetUi.lstHostName(List.of("sv", "app-user"), STR_DOMAIN)
                .contains("app-user-ans." + STR_DOMAIN));
        // THE DEFAULT IS UNCHANGED.
        assertEquals(LocalNetUi.lstHostName(), LocalNetUi.lstHostName(LocalNetPorts.LST_ROLE,
                null));
    }


    /**
     * A certificate for `*.<domain>` covers one label - ticket labnet-26.
     */
    @Test
    void noPageHasMoreThanOneLabelBeforeTheDomain() {
        List<LocalNetUi.Site> lstSite = LocalNetUi.lstSite("127.0.0.1",
                LocalNetPorts.ofBundle(), MAP_PORT, Map.of(), Map.of(),
                LocalNetAuth.ofUnsafe(), STR_DOMAIN);
        List<String> lstHost = new ArrayList<>(
                LocalNetUi.lstHostName(LocalNetPorts.LST_ROLE, STR_DOMAIN));
        for (LocalNetUi.Site site : lstSite) {
            for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                lstHost.add(vhost.strHost());
                // AND WHAT A PAGE CALLS: every address in its config.js.
                if (vhost.strConfigJs() != null)
                    assertFalse(vhost.strConfigJs().matches(
                            "(?s).*http://[^/.:]+\\.[^/.:]+\\." + STR_DOMAIN + ".*"),
                            vhost.strConfigJs());
            }
        }
        for (String strHost : lstHost) {
            assertTrue(strHost.endsWith("." + STR_DOMAIN), strHost);
            String strLabel = strHost.substring(0, strHost.length() - STR_DOMAIN.length() - 1);
            assertFalse(strLabel.contains("."), strHost);
        }
        assertTrue(lstHost.contains("app-user-wallet." + STR_DOMAIN), lstHost.toString());
        // UNDER .localhost THE NAMES OF 2026-10-04 STAY.
        assertTrue(LocalNetUi.lstHostName().contains("app-user.wallet.localhost"));
    }


    @Test
    void aDomainIsTakenAsTypedOrRefused() {
        assertEquals(LocalNetUi.STR_DOMAIN_DEFAULT, LocalNetUi.strDomainRequired(null));
        assertEquals(LocalNetUi.STR_DOMAIN_DEFAULT, LocalNetUi.strDomainRequired(" "));
        assertEquals(STR_DOMAIN, LocalNetUi.strDomainRequired("*.Demo.Corp.Local"));
        assertEquals(STR_DOMAIN, LocalNetUi.strDomainRequired(".demo.corp.local"));
        assertThrows(IllegalArgumentException.class,
                () -> LocalNetUi.strDomainRequired("demo corp"));
        assertThrows(IllegalArgumentException.class,
                () -> LocalNetUi.strDomainRequired("demo..local"));
        assertThrows(IllegalArgumentException.class,
                () -> LocalNetUi.strDomainRequired("-demo.local"));
    }


    @Test
    void anInterfaceIsAnAddressOrRefused() {
        assertEquals(LocalNetWeb.STR_BIND_DEFAULT, LocalNetWeb.strBindRequired(null));
        assertEquals("0.0.0.0", LocalNetWeb.strBindRequired(" 0.0.0.0 "));
        assertEquals("10.1.2.3", LocalNetWeb.strBindRequired("10.1.2.3"));
        assertEquals("::1", LocalNetWeb.strBindRequired("[::1]"));
        // A NAME IS NOT AN INTERFACE: it would be resolved, and could move.
        assertThrows(IllegalArgumentException.class,
                () -> LocalNetWeb.strBindRequired("localhost"));
        assertThrows(IllegalArgumentException.class,
                () -> LocalNetWeb.strBindRequired("300.1.2.3"));
    }


    /**
     * Bound to every interface, the check still reaches each page - on
     * loopback.
     */
    @Test
    void pagesOnEveryInterfaceAreChecked(@TempDir Path dirTmp) throws Exception {
        Path dirWebUis = dirTmp.resolve("web-uis");
        Files.createDirectories(dirWebUis.resolve("wallet"));
        Files.writeString(dirWebUis.resolve("wallet").resolve("index.html"),
                "<html>WALLET</html>");

        LocalNetUi.Site site = new LocalNetUi.Site("app-user", 0, "app-user", List.of(
                new LocalNetUi.Vhost("app-user.wallet." + STR_DOMAIN, "wallet",
                        "window.splice_config = {};\n", List.of(), false)));

        LocalNetWeb web = new LocalNetWeb("0.0.0.0", dirWebUis, List.of(site), null);
        web.start();
        List<LocalNetWeb.Check> lstCheck;
        try {
            lstCheck = web.lstCheck();
        }
        finally {
            web.stop();
        }

        assertEquals(1, lstCheck.size());
        assertTrue(lstCheck.get(0).flagOk(), lstCheck.get(0).strNote());
        assertTrue(lstCheck.get(0).strUrl().startsWith("http://app-user.wallet." + STR_DOMAIN),
                lstCheck.get(0).strUrl());
    }


    @Test
    void theRunnerTakesTheHostingBeforeItStarts(@TempDir Path dirTmp) {
        LocalNetRunner runner = new LocalNetRunner(dirTmp.resolve("bundle"),
                dirTmp.resolve("run"), new CantonImage(dirTmp.resolve("image")), false, true,
                true);
        runner.useWebHosting(STR_DOMAIN, "0.0.0.0");
        assertThrows(IllegalArgumentException.class,
                () -> runner.useWebHosting("bad domain", null));
        runner.stop();
        assertThrows(IllegalStateException.class,
                () -> runner.useWebHosting(STR_DOMAIN, null));
    }
}
