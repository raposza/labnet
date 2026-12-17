// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Splice's pages as a browser reaches them through a reverse proxy with
 * https - his word of 2026-12-17 06:49: every address a page is given is on
 * that scheme and port, while each site still binds its own.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:01:45Z
 */
class LocalNetUiPublicTest {

    private static final int N_PORT_ENTRY = 31230;


    @Test
    void anOriginLeavesOutTheSchemesOwnPort() {
        assertEquals("https://sv.pontes.local",
                LocalNetUi.strOrigin(LocalNetUi.STR_SCHEME_HTTPS, "sv.pontes.local", 443));
        assertEquals("https://sv.pontes.local:8443",
                LocalNetUi.strOrigin(LocalNetUi.STR_SCHEME_HTTPS, "sv.pontes.local", 8443));
        assertEquals("http://sv.pontes.local",
                LocalNetUi.strOrigin(LocalNetUi.STR_SCHEME_HTTP, "sv.pontes.local", 80));
        assertEquals("http://sv.pontes.local:31230",
                LocalNetUi.strOrigin(LocalNetUi.STR_SCHEME_HTTP, "sv.pontes.local", 31230));
    }


    @Test
    void behindHttpsEveryConfigJsAndEveryPageIsHttpsWithoutTheEntryPort() {
        Map<String, Integer> mapPort = Map.of("sv", N_PORT_ENTRY, "app-provider", N_PORT_ENTRY,
                "app-user", N_PORT_ENTRY);
        List<LocalNetUi.Site> lstSite = LocalNetUi.lstSite("127.0.0.1",
                LocalNetPorts.ofDefaults(), mapPort, Map.of(), Map.of(), LocalNetAuth.ofUnsafe(),
                "pontes.local", LocalNetUi.STR_SCHEME_HTTPS, 443);

        String strConfigSv = null;
        String strConfigWallet = null;
        for (LocalNetUi.Site site : lstSite) {
            assertEquals(N_PORT_ENTRY, site.nPort());
            for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                if (vhost.strConfigJs() == null)
                    continue;
                assertFalse(vhost.strConfigJs().contains("http://"), vhost.strConfigJs());
                assertFalse(vhost.strConfigJs().contains(":" + N_PORT_ENTRY),
                        vhost.strConfigJs());
                if ("sv.pontes.local".equals(vhost.strHost()))
                    strConfigSv = vhost.strConfigJs();
                if ("app-user.wallet.pontes.local".equals(vhost.strHost()))
                    strConfigWallet = vhost.strConfigJs();
            }
        }
        assertTrue(String.valueOf(strConfigSv).contains("'https://sv.pontes.local/api/sv'"),
                strConfigSv);
        assertTrue(String.valueOf(strConfigWallet).contains(
                "'https://app-user.wallet.pontes.local/api/validator'"), strConfigWallet);

        for (LocalNetUi.Page page : LocalNetUi.lstPage(lstSite, LocalNetUi.STR_SCHEME_HTTPS,
                443)) {
            assertTrue(page.strUrl().startsWith("https://"), page.strUrl());
            assertTrue(page.strUrl().endsWith(".pontes.local"), page.strUrl());
        }
        // AND WITHOUT A PROXY, as before.
        assertTrue(LocalNetUi.lstPage(lstSite).get(0).strUrl().endsWith(":" + N_PORT_ENTRY));
    }
}
