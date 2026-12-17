// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;

/**
 * WHAT IS ONE INSTALL'S OWN, in one settings file - his words of 2026-12-16
 * 14:22: "It should all be described in a settings file used when the bundle
 * is installed on the server. If there is no settings file, one will be
 * written, the user will be told where it is. The settings file should
 * contain default values, but they can be edited."
 *
 * <pre>
 *   web.domain         the domain every page's host name ends in; the default
 *                      written is the description file's own
 *   web.bind           the address the pages listen on; 127.0.0.1
 *   web.public.scheme  how a browser reaches the pages: http, or https
 *                      behind a reverse proxy that terminates TLS; http
 *   web.public.port    the port a browser reaches them on; empty for the
 *                      entry point's own
 *   port.first         the node block's first port; 30010
 *   port.ui.first      the web block's first port; 31000
 *   port.postgres      the embedded PostgreSQL; 32101
 *   login.user         LabNet's login, {@link WebLogin}: written with a
 *   login.password     new password at the first start that finds none
 * </pre>
 *
 * THE DESCRIPTION FILE SAYS WHAT THE SETUP IS, THIS FILE WHERE IT RUNS. So
 * one description, and one server bundle ({@link SetupBundle}), is installed
 * several times for different purposes, and TWO INSTALLS RUN ON ONE MACHINE
 * AT THE SAME TIME when their three ports differ: the participants, the
 * identity provider and the apps are counted from `port.first`, the entry
 * point and the control interface from `port.ui.first` ({@link SetupPorts}).
 *
 * BEHIND A REVERSE PROXY - his word of 2026-12-17 06:49, LabNet runs "like
 * everything else - behind a Nginx reverse proxy with HTTPS": every address
 * a browser is given - a page's link, Splice's `config.js`, a sign-in's
 * return address - is `web.public.scheme://<host>` and `web.public.port`,
 * the port left out where it is the scheme's own.
 *
 * A SETTING THE FILE DOES NOT HAVE IS THE DEFAULT; one that is not a
 * setting, or not a number where a port is asked for, refuses the start and
 * names the file. Whether a port is inside its block's range is
 * {@link LocalNetPorts}'s and {@link SetupPorts}'s to say.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:23:52Z, the public address and the login
 * 2026-12-17T06:57:52Z
 *
 * @param strDomainWeb the domain in place of the description file's, or null
 *        for the file's
 * @param strBindWeb the address the pages listen on, or null for loopback
 * @param nPortFirst the node block's first port
 * @param nPortUiFirst the web block's first port
 * @param nPortPostgres the embedded PostgreSQL's port
 * @param strSchemePublic how a browser reaches the pages, http or https
 * @param nPortPublic the port a browser reaches them on, or 0 for the entry
 *        point's own
 * @param file the settings file, or null when there is none
 */
public record SetupInstall(String strDomainWeb, String strBindWeb, int nPortFirst,
        int nPortUiFirst, int nPortPostgres, String strSchemePublic, int nPortPublic,
        Path file) {

    public static final String STR_KEY_DOMAIN = "web.domain";

    public static final String STR_KEY_BIND = "web.bind";

    public static final String STR_KEY_SCHEME_PUBLIC = "web.public.scheme";

    public static final String STR_KEY_PORT_PUBLIC = "web.public.port";

    public static final String STR_KEY_PORT_FIRST = "port.first";

    public static final String STR_KEY_PORT_UI_FIRST = "port.ui.first";

    public static final String STR_KEY_PORT_POSTGRES = "port.postgres";

    private static final Set<String> SET_KEY = Set.of(STR_KEY_DOMAIN, STR_KEY_BIND,
            STR_KEY_SCHEME_PUBLIC, STR_KEY_PORT_PUBLIC, STR_KEY_PORT_FIRST,
            STR_KEY_PORT_UI_FIRST, STR_KEY_PORT_POSTGRES, WebLogin.STR_KEY_USER,
            WebLogin.STR_KEY_PASSWORD);


    public SetupInstall {
        if (strSchemePublic == null || strSchemePublic.isBlank())
            strSchemePublic = LocalNetUi.STR_SCHEME_HTTP;
        if (!LocalNetUi.STR_SCHEME_HTTP.equals(strSchemePublic)
                && !LocalNetUi.STR_SCHEME_HTTPS.equals(strSchemePublic))
            throw new IllegalArgumentException(STR_KEY_SCHEME_PUBLIC + " is "
                    + LocalNetUi.STR_SCHEME_HTTP + " or " + LocalNetUi.STR_SCHEME_HTTPS + ", not "
                    + strSchemePublic);
        if (nPortPublic < 0 || nPortPublic > 65535)
            throw new IllegalArgumentException(STR_KEY_PORT_PUBLIC + " is a port number, not "
                    + nPortPublic);
    }


    /**
     * An install reached as its pages are served, with no settings file.
     *
     * @param strDomainWeb the domain in place of the description file's, or
     *        null for the file's
     * @param strBindWeb the address the pages listen on, or null for loopback
     * @param nPortFirst the node block's first port
     * @param nPortUiFirst the web block's first port
     * @param nPortPostgres the embedded PostgreSQL's port
     */
    public SetupInstall(String strDomainWeb, String strBindWeb, int nPortFirst,
            int nPortUiFirst, int nPortPostgres) {
        this(strDomainWeb, strBindWeb, nPortFirst, nPortUiFirst, nPortPostgres, null, 0, null);
    }


    /**
     * @return LabNet's default blocks, loopback, the description file's domain
     */
    public static SetupInstall ofDefaults() {
        return new SetupInstall(null, null, LocalNetPorts.N_PORT_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_UI_FIRST_DEFAULT, LocalNetPorts.N_PORT_POSTGRES_DEFAULT);
    }


    /**
     * WHAT THE COMMAND LINE NAMES COMES BEFORE THE FILE.
     *
     * @param strBind an address, or null or blank to keep this one's
     * @param strDomain a domain, or null or blank to keep this one's
     * @return the same install with them
     */
    public SetupInstall withWeb(String strBind, String strDomain) {
        return new SetupInstall(
                strDomain == null || strDomain.isBlank() ? strDomainWeb : strDomain.trim(),
                strBind == null || strBind.isBlank() ? strBindWeb : strBind.trim(), nPortFirst,
                nPortUiFirst, nPortPostgres, strSchemePublic, nPortPublic, file);
    }


    /**
     * @param nPortEntry the entry point's port
     * @return the port a browser reaches the pages on
     */
    public int nPortSeen(int nPortEntry) {
        return nPortPublic > 0 ? nPortPublic : nPortEntry;
    }


    /**
     * @param file the settings file
     * @param strDomainDefault the description file's domain: the default
     *        that is written
     * @param out told, in two lines, when the file was written
     * @return what the file says, written first with the defaults when it
     *         was not there
     * @throws IOException when it cannot be written or read
     * @throws IllegalArgumentException when it states what is not a setting
     */
    public static SetupInstall readOrWrite(Path file, String strDomainDefault,
            Consumer<String> out) throws IOException {
        Path fileAbs = file.toAbsolutePath().normalize();
        if (!Files.isRegularFile(fileAbs)) {
            Path dirParent = fileAbs.getParent();
            if (dirParent != null)
                Files.createDirectories(dirParent);
            Files.writeString(fileAbs, strText(strDomainDefault,
                    Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            out.accept("NO SETTINGS FILE WAS THERE: " + fileAbs
                    + " was written with the defaults.");
            out.accept("  Edit it and start again to change the web domain, the address the"
                    + " pages listen on, or the ports.");
        }
        return read(fileAbs);
    }


    /**
     * @param file the settings file
     * @return what it says, the default for what it does not
     * @throws IOException when it cannot be read
     * @throws IllegalArgumentException when it states what is not a setting,
     *         a port that is not a number, or a scheme that is not http or
     *         https
     */
    public static SetupInstall read(Path file) throws IOException {
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(file + " cannot be read as settings: "
                    + ex.getMessage(), ex);
        }
        for (String strKey : props.stringPropertyNames()) {
            if (!SET_KEY.contains(strKey))
                throw new IllegalArgumentException(file + ": " + strKey + " is not a setting;"
                        + " the settings are " + STR_KEY_DOMAIN + ", " + STR_KEY_BIND + ", "
                        + STR_KEY_SCHEME_PUBLIC + ", " + STR_KEY_PORT_PUBLIC + ", "
                        + STR_KEY_PORT_FIRST + ", " + STR_KEY_PORT_UI_FIRST + ", "
                        + STR_KEY_PORT_POSTGRES + ", " + WebLogin.STR_KEY_USER + " and "
                        + WebLogin.STR_KEY_PASSWORD);
        }
        SetupInstall installDefault = ofDefaults();
        String strScheme = strOf(props, STR_KEY_SCHEME_PUBLIC);
        try {
            return new SetupInstall(strOf(props, STR_KEY_DOMAIN), strOf(props, STR_KEY_BIND),
                    nOf(file, props, STR_KEY_PORT_FIRST, installDefault.nPortFirst()),
                    nOf(file, props, STR_KEY_PORT_UI_FIRST, installDefault.nPortUiFirst()),
                    nOf(file, props, STR_KEY_PORT_POSTGRES, installDefault.nPortPostgres()),
                    strScheme == null ? null : strScheme.toLowerCase(java.util.Locale.ROOT),
                    nOf(file, props, STR_KEY_PORT_PUBLIC, 0), file.toAbsolutePath().normalize());
        }
        catch (IllegalArgumentException ex) {
            if (ex.getMessage() != null && ex.getMessage().startsWith(file.toString()))
                throw ex;
            throw new IllegalArgumentException(file + ": " + ex.getMessage(), ex);
        }
    }


    private static String strOf(Properties props, String strKey) {
        String strValue = props.getProperty(strKey);
        return strValue == null || strValue.isBlank() ? null : strValue.trim();
    }


    private static int nOf(Path file, Properties props, String strKey, int nDefault) {
        String strValue = strOf(props, strKey);
        if (strValue == null)
            return nDefault;
        try {
            return Integer.parseInt(strValue);
        }
        catch (NumberFormatException ex) {
            throw new IllegalArgumentException(file + ": " + strKey + " is a port number, not "
                    + strValue, ex);
        }
    }


    /**
     * @param strDomainDefault the description file's domain
     * @param strWhen when it is written, for its first line
     * @return the file as it is written when there is none: every setting,
     *         at its default, with what it is. The login is added by the
     *         start that reads it, {@link WebLogin#ofFile}
     */
    static String strText(String strDomainDefault, String strWhen) {
        SetupInstall install = ofDefaults();
        return "# LabNet - the settings of THIS install. Written with the defaults " + strWhen
                + ",\n"
                + "# because there was no settings file. Read at every start: edit it and start\n"
                + "# again. A line that is removed is its default.\n"
                + "\n"
                + "# The domain every page's host name ends in: labnet.<domain>, and each\n"
                + "# unit's front and Splice's own pages beside it. The default is the\n"
                + "# description file's own.\n"
                + STR_KEY_DOMAIN + "=" + (strDomainDefault == null ? "" : strDomainDefault) + "\n"
                + "\n"
                + "# The address the pages listen on. 127.0.0.1: this machine only, or a\n"
                + "# reverse proxy on it. 0.0.0.0: the other machines of the network reach\n"
                + "# them. NEVER on the Internet.\n"
                + STR_KEY_BIND + "=" + LocalNetWeb.STR_BIND_DEFAULT + "\n"
                + "\n"
                + "# How a browser reaches the pages. Behind a reverse proxy that terminates\n"
                + "# TLS: " + STR_KEY_SCHEME_PUBLIC + "=https and " + STR_KEY_PORT_PUBLIC
                + "=443. Every address a browser\n"
                + "# is given is made of them. Empty: http, on the entry point's own port.\n"
                + STR_KEY_SCHEME_PUBLIC + "=\n"
                + STR_KEY_PORT_PUBLIC + "=\n"
                + "\n"
                + "# THE PORTS. Two installs that run on one machine at the same time need\n"
                + "# different values in ALL THREE.\n"
                + "#\n"
                + "# The node block's first port, in 30010 to " + LocalNetPorts.N_PORT_FIRST_MAX
                + ". The participants, the\n"
                + "# identity provider (this + " + SetupPorts.N_OFFSET_OIDC
                + ") and the apps (from this + " + SetupPorts.N_OFFSET_APP + ") are counted\n"
                + "# from it: keep 300 between two installs, 30010 and 30310.\n"
                + STR_KEY_PORT_FIRST + "=" + install.nPortFirst() + "\n"
                + "\n"
                + "# The web block's first port, in 31000 to " + LocalNetPorts.N_PORT_UI_FIRST_MAX
                + ". The one entry point a\n"
                + "# browser opens is this + " + SetupPorts.N_OFFSET_ENTRY
                + ": keep 300 between two installs, 31000 and 31300.\n"
                + STR_KEY_PORT_UI_FIRST + "=" + install.nPortUiFirst() + "\n"
                + "\n"
                + "# The embedded PostgreSQL, on this machine only.\n"
                + STR_KEY_PORT_POSTGRES + "=" + install.nPortPostgres() + "\n";
    }
}
