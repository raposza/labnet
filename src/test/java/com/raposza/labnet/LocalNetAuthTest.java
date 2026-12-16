// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * What a setup's provider adds to the participants' verifiers, and that it
 * leaves the splice apps alone. Nothing is started.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T12:40:29Z
 */
class LocalNetAuthTest {

    private static final String STR_URL_JWKS = "http://127.0.0.1:30260/oauth2/jwks";


    @Test
    void forTheParticipantsOnlyTheProvidersEntryStandsBesideTheBundles() {
        LocalNetAuth auth = LocalNetAuth.ofJwksParticipants(STR_URL_JWKS, "labnet-pontes",
                Duration.ofHours(24));

        String strConf = auth.strConfCanton("seller");

        assertTrue(strConf.contains("type = unsafe-jwt-hmac-256"), strConf);
        assertTrue(strConf.contains("target-audience = ${AUTH_SELLER_AUDIENCE}"), strConf);
        assertTrue(strConf.contains("type = jwt-jwks"), strConf);
        assertTrue(strConf.contains("url = \"" + STR_URL_JWKS + "\""), strConf);
        assertTrue(strConf.contains("target-audience = \"labnet-pontes\""), strConf);
        assertTrue(strConf.contains("max-token-life = 86400s"), strConf);
        // THE BUNDLE'S ENTRY FIRST - the type comment.
        assertTrue(strConf.indexOf("unsafe-jwt-hmac-256") < strConf.indexOf("jwt-jwks"), strConf);
    }


    @Test
    void forTheParticipantsOnlyTheSpliceAppsKeepTheBundlesVerifier() {
        LocalNetAuth auth = LocalNetAuth.ofJwksParticipants(STR_URL_JWKS, "labnet-pontes",
                Duration.ofHours(24));

        assertEquals("", auth.strConfSpliceOverride(List.of("sv", "seller")));
        assertFalse(auth.isProvider());
        assertFalse(auth.withProvider("http://127.0.0.1:30260", "wallet").flagSpliceApps());
    }


    @Test
    void ofJwksStillMovesTheSpliceApps() {
        String strConf = LocalNetAuth.ofJwks(STR_URL_JWKS, "some-audience", null, null)
                .strConfSpliceOverride(List.of("sv", "seller"));

        assertTrue(strConf.contains("canton.validator-apps.seller-validator_backend.auth = {"),
                strConf);
        assertTrue(strConf.contains("algorithm = \"rs-256\""), strConf);
    }


    @Test
    void theBundlesAudienceIsRefusedForTheSecondEntry() {
        assertThrows(IllegalArgumentException.class, () -> LocalNetAuth.ofJwksParticipants(
                STR_URL_JWKS, LocalNetToken.STR_AUDIENCE, null));
    }
}
