// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.raposza.runtime.settings.RaposzaHome;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Where a secret's reference resolves from in LabNet, and how the secret
 * reaches the app.
 *
 * THE DESCRIPTION FILE CARRIES NO SECRET, only a reference per property -
 * `"some.app.secret": "intermediary/some-secret"`. In LabNet the reference is
 * a key of ONE FILE PER SETUP, outside every repository:
 * `<Raposza home>/labnet/secrets/<setup name>.properties`, his OK of
 * 2026-12-15. A reference the file does not have REFUSES THE START and names
 * the reference and the file; nothing is started on an empty secret.
 *
 * IT REACHES THE APP AS AN ENVIRONMENT VARIABLE, never on the command line -
 * his decision of 2026-12-15, `AppSpec` in raposza-runtime. The variable is
 * the property's name in upper case with `.` and `-` as `_`:
 * `raposza.unit.oidc.client-secret` is `RAPOSZA_UNIT_OIDC_CLIENT_SECRET`.
 *
 * A key of a properties file is written with `\:` and `\=` where the
 * reference holds `:` or `=`.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T18:43:17Z
 */
public final class SetupSecrets {

    /** Under the Raposza home. */
    public static final String STR_DIR = "labnet/secrets";

    public static final String STR_SUFFIX = ".properties";


    private SetupSecrets() {
    }


    /**
     * @param strSetup a setup's name
     * @return its secrets file, whether or not it exists
     */
    public static Path file(String strSetup) {
        return RaposzaHome.dirHome().resolve(STR_DIR).resolve(strSetup + STR_SUFFIX);
    }


    /**
     * @param strProperty a property's name
     * @return the environment variable that carries it
     */
    public static String strEnvName(String strProperty) {
        return strProperty.toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_');
    }


    /**
     * @param fileSecrets the setup's secrets file; read when a secret is
     *        asked for, and it need not exist when none is
     * @param strNameApp the app, for the message
     * @param mapSecret property name to reference, as the description file
     *        states them
     * @return environment variable to secret, in the same order
     * @throws IllegalArgumentException when a reference is not in the file;
     *         the message carries no secret
     */
    public static Map<String, String> mapEnv(Path fileSecrets, String strNameApp,
            Map<String, String> mapSecret) {
        Map<String, String> mapOut = new LinkedHashMap<>();
        if (mapSecret.isEmpty())
            return mapOut;
        if (!Files.isRegularFile(fileSecrets))
            throw new IllegalArgumentException(strNameApp + " needs " + mapSecret.size()
                    + " secret(s) and there is no " + fileSecrets);
        Properties props = RaposzaHome.properties(fileSecrets);
        for (Map.Entry<String, String> entry : mapSecret.entrySet()) {
            String strValue = props.getProperty(entry.getValue());
            if (strValue == null || strValue.isBlank())
                throw new IllegalArgumentException(strNameApp + ": the secret "
                        + entry.getValue() + " for " + entry.getKey() + " is not in "
                        + fileSecrets);
            mapOut.put(strEnvName(entry.getKey()), strValue);
        }
        return mapOut;
    }
}
