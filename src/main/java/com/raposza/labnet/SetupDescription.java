// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One setup, as its description file states it: the Splice version, the
 * units, the standalone apps and the one web domain.
 *
 * THE FORMAT IS NOT THIS CLASS'S TO CHANGE. It is format 2 of
 * `plans/description-format-v2.md` in the motherspace
 * `raposza/infra/infra-plans`, approved by him on 2026-12-16, and BaseNet's
 * converter reads the same file. This class reads it and refuses what it
 * does not state. Format 1, one app server per unit, is refused as any
 * other number is.
 *
 * WHAT IS REFUSED, each with the place in the file: a `format` other than 2;
 * a key the format does not have, which is nearly always a typing error; a
 * name outside `[a-z][a-z0-9-]*`, and `sv`; the name of a unit that runs PQS
 * longer than {@link SetupPqs#N_NAME_UNIT_MAX}; a unit's name used twice; an
 * app's name - an app server's or a standalone app's - used twice in the
 * file; a position outside 1 to 22 or held twice; a web host used twice; an
 * app's `user` that is not one of its unit's users; an app named as one of
 * its unit's users, both being ledger user ids on one participant (section
 * 8); a link to anything but a
 * standalone app or an app server of the same unit; a `forward` to anything
 * but an app server of the same unit; a path that is not relative to the
 * file. A cycle of links is refused where the apps are ordered, by
 * raposza-runtime's `AppSupervisor`.
 *
 * A DAR OR A JAR IS A PATH OR A MAVEN COORDINATE - the format's section 7.
 * A coordinate is read as the path its file is kept at once fetched,
 * {@link SetupArtifacts#fileKept}; fetching is the start's. A `web.root`
 * is a path or a coordinate likewise, read as the directory its `-web.zip`
 * is unpacked in, {@link SetupArtifacts#dirWebKept}.
 *
 * WHAT IS NOT LOOKED AT: whether a jar, a DAR or a web root exists. The file
 * is read where it may not run - BaseNet's converter, a test - so existence
 * is the start's question.
 *
 * A UNIT WITHOUT `apps` OR WITHOUT `web` IS READ, as a participant with
 * nothing behind it: the format says none, one or several app servers.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T17:54:31Z, format 2 2026-12-16T06:35:41Z, sections 7
 * and 8 as amended at 09:09 2026-12-16T12:40:29Z, a PQS unit's longest name
 * 2026-12-17T06:21:08Z
 *
 * @param file the description file, absolute
 * @param strName the setup's name
 * @param strSplice THE Splice version; nothing else names it
 * @param strDomainWeb the wildcard host name every front ends in, lower case
 * @param strIdentityProvider `raposza-oidc`, or a corporate provider's name
 * @param lstUnit the units, in file order
 * @param lstStandalone the standalone apps, in file order
 */
public record SetupDescription(Path file, String strName, String strSplice, String strDomainWeb,
        String strIdentityProvider, List<Unit> lstUnit, List<Standalone> lstStandalone) {

    /** The one format this class reads. */
    public static final int N_FORMAT = 2;

    /** Only a unit of this scope is promoted. */
    public static final String STR_SCOPE_DELIVERABLE = "deliverable";

    public static final String STR_SCOPE_TEST = "test";

    public static final String STR_SCOPE_STANDALONE = "standalone";

    /** The highest position a unit may hold; `sv` is 0. */
    public static final int N_POSITION_MAX = LocalNetPorts.N_ROLE_MAX - 1;

    private static final Set<String> SET_SCOPE =
            Set.of(STR_SCOPE_DELIVERABLE, STR_SCOPE_TEST, STR_SCOPE_STANDALONE);

    /** The format's section 2, and the same rule for a standalone app. */
    private static final Pattern PAT_NAME = Pattern.compile("[a-z][a-z0-9-]*");

    /** One DNS label. */
    private static final Pattern PAT_HOST =
            Pattern.compile("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?");

    /** A user's name is also its party hint, so it is kept to what both take. */
    private static final Pattern PAT_USER = Pattern.compile("[a-zA-Z0-9_-]+");

    private static final Set<String> SET_KEY_ROOT =
            Set.of("format", "name", "splice", "web", "identity", "units", "standalone");

    private static final Set<String> SET_KEY_UNIT =
            Set.of("name", "position", "scope", "pqs", "dars", "users", "apps", "web");

    private static final Set<String> SET_KEY_APP =
            Set.of("name", "jar", "health", "user", "links", "settings", "secrets");

    private static final Set<String> SET_KEY_FRONT =
            Set.of("host", "root", "fallback", "forward");

    private static final Set<String> SET_KEY_STANDALONE =
            Set.of("name", "scope", "jar", "health", "links", "settings", "secrets", "web");


    /**
     * @param strName the app's name, unique in the file: what a link, a
     *        forward, a log and a command name
     * @param fileJar the runnable jar, absolute
     * @param strHealth the path that answers 200 when the app is up
     * @param strUser an app server's ledger user, one of its unit's users;
     *        null for a standalone app and in a unit without users
     * @param lstLink the apps this app calls: standalone apps, or app
     *        servers of the same unit
     * @param mapSetting properties handed to the app unchanged
     * @param mapSecret property name to a secret's reference
     */
    public record App(String strName, Path fileJar, String strHealth, String strUser,
            List<String> lstLink, Map<String, String> mapSetting,
            Map<String, String> mapSecret) {

        public App {
            lstLink = List.copyOf(lstLink);
            mapSetting = Collections.unmodifiableMap(new LinkedHashMap<>(mapSetting));
            mapSecret = Collections.unmodifiableMap(new LinkedHashMap<>(mapSecret));
        }
    }


    /**
     * @param strHost the label in front of the web domain
     * @param dirRoot the static files, absolute, or null when every path is
     *        forwarded
     * @param strFallback the file served for an unknown path, or null
     * @param mapForward path prefix to the name of the app it is forwarded
     *        to, in file order: an app server of the unit, or for a
     *        standalone app `/` to itself
     */
    public record Front(String strHost, Path dirRoot, String strFallback,
            Map<String, String> mapForward) {

        public Front {
            mapForward = Collections.unmodifiableMap(new LinkedHashMap<>(mapForward));
        }
    }


    /**
     * @param strName the participant's name, which becomes part of its party
     *        hint and never changes after a founding
     * @param nPosition the participant's index, 1 to 22
     * @param strScope deliverable, test or standalone
     * @param flagPqs whether the unit runs PQS
     * @param lstDar uploaded to the unit's participant, in order, absolute
     * @param lstUser the organization's users, at the identity provider and
     *        on the ledger
     * @param lstApp the unit's app servers, none, one or several, in file
     *        order; each is started, stopped and restarted on its own
     * @param front the unit's web front, or null
     */
    public record Unit(String strName, int nPosition, String strScope, boolean flagPqs,
            List<Path> lstDar, List<String> lstUser, List<App> lstApp, Front front) {

        public Unit {
            lstDar = List.copyOf(lstDar);
            lstUser = List.copyOf(lstUser);
            lstApp = List.copyOf(lstApp);
        }
    }


    /**
     * @param strName the app's name, which a link names
     * @param strScope deliverable, test or standalone
     * @param app the jar and what it is started with
     * @param front where its pages are reached, every path forwarded, or null
     */
    public record Standalone(String strName, String strScope, App app, Front front) {
    }


    public SetupDescription {
        lstUnit = List.copyOf(lstUnit);
        lstStandalone = List.copyOf(lstStandalone);
    }


    /**
     * THE PARTICIPANT LIST: `sv` at 0, each unit at its position, a blank at
     * every position no unit holds. It is what {@link LocalNetPorts#ofRoles}
     * numbers, so the units REPLACE the stock app-provider and app-user.
     *
     * @return the list, a new one each call
     */
    public List<String> lstRole() {
        int nPositionMax = 0;
        for (Unit unit : lstUnit) {
            nPositionMax = Math.max(nPositionMax, unit.nPosition());
        }
        List<String> lstOut = new ArrayList<>();
        lstOut.add(LocalNetPorts.STR_ROLE_SV);
        for (int idxRole = 1; idxRole <= nPositionMax; idxRole++) {
            lstOut.add("");
        }
        for (Unit unit : lstUnit) {
            lstOut.set(unit.nPosition(), unit.strName());
        }
        return lstOut;
    }


    /**
     * @param file a description file
     * @return what it states
     * @throws IOException when the file cannot be read
     * @throws IllegalArgumentException when it is not JSON, is not format 1,
     *         or states something the format refuses; the message names the
     *         file and the place in it
     */
    public static SetupDescription read(Path file) throws IOException {
        if (file == null)
            throw new IllegalArgumentException("a description file is required");
        Path fileAbs = file.toAbsolutePath().normalize();
        ObjectMapper mapper = new ObjectMapper()
                .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        JsonNode nodeRoot;
        try (InputStream in = Files.newInputStream(fileAbs)) {
            nodeRoot = mapper.readTree(in);
        }
        catch (JsonProcessingException ex) {
            throw new IllegalArgumentException(fileAbs + ": not JSON: "
                    + ex.getOriginalMessage(), ex);
        }
        if (nodeRoot == null || !nodeRoot.isObject())
            throw new IllegalArgumentException(fileAbs + ": a JSON object is required");
        try {
            return of(fileAbs, nodeRoot);
        }
        catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(fileAbs + ": " + ex.getMessage(), ex);
        }
    }


    /**
     * @param fileAbs the file, absolute
     * @param nodeRoot its content, an object
     * @return what it states
     * @throws IllegalArgumentException naming the place in the file
     */
    private static SetupDescription of(Path fileAbs, JsonNode nodeRoot) {
        // THE FORMAT FIRST: a later format may carry keys this one refuses,
        // and the answer to such a file is its format, not its keys.
        JsonNode nodeFormat = nodeGet(nodeRoot, "format");
        if (nodeFormat == null || !nodeFormat.isInt())
            throw fail("format", "a whole number is required");
        if (nodeFormat.intValue() != N_FORMAT)
            throw fail("format", "this LabNet reads format " + N_FORMAT + ", not "
                    + nodeFormat.intValue());
        requireKeys(nodeRoot, "", SET_KEY_ROOT);

        Path dirParent = fileAbs.getParent();
        Path dirBase = dirParent == null ? fileAbs : dirParent;

        JsonNode nodeWeb = nodeObject(nodeRoot, "web", "", true);
        requireKeys(nodeWeb, "web", Set.of("domain"));
        String strDomain;
        try {
            strDomain = LocalNetUi.strDomainRequired(strOf(nodeWeb, "domain", "web"));
        }
        catch (IllegalArgumentException ex) {
            throw fail("web.domain", ex.getMessage());
        }
        JsonNode nodeIdentity = nodeObject(nodeRoot, "identity", "", true);
        requireKeys(nodeIdentity, "identity", Set.of("provider"));

        List<Unit> lstUnitNew = new ArrayList<>();
        List<JsonNode> lstNodeUnit = lstNode(nodeRoot, "units", "");
        for (int idxUnit = 0; idxUnit < lstNodeUnit.size(); idxUnit++) {
            lstUnitNew.add(unit(lstNodeUnit.get(idxUnit), "units[" + idxUnit + "]", dirBase));
        }
        List<Standalone> lstStandaloneNew = new ArrayList<>();
        List<JsonNode> lstNodeStandalone = lstNode(nodeRoot, "standalone", "");
        for (int idxApp = 0; idxApp < lstNodeStandalone.size(); idxApp++) {
            lstStandaloneNew.add(standalone(lstNodeStandalone.get(idxApp),
                    "standalone[" + idxApp + "]", dirBase));
        }
        requireConsistent(lstUnitNew, lstStandaloneNew);

        return new SetupDescription(fileAbs, strOf(nodeRoot, "name", ""),
                strOf(nodeRoot, "splice", ""), strDomain,
                strOf(nodeIdentity, "provider", "identity"), lstUnitNew, lstStandaloneNew);
    }


    /**
     * @param node one entry of `units`
     * @param strWhere its place in the file
     * @param dirBase what its paths are relative to
     * @return the unit
     */
    private static Unit unit(JsonNode node, String strWhere, Path dirBase) {
        if (!node.isObject())
            throw fail(strWhere, "an object is required");
        requireKeys(node, strWhere, SET_KEY_UNIT);
        String strNameUnit = strName(node, strWhere);

        JsonNode nodePosition = nodeGet(node, "position");
        if (nodePosition == null || !nodePosition.isInt())
            throw fail(strAt(strWhere, "position"), "a whole number is required");
        int nPosition = nodePosition.intValue();
        if (nPosition < 1 || nPosition > N_POSITION_MAX)
            throw fail(strAt(strWhere, "position"), "1 to " + N_POSITION_MAX
                    + " is required, sv is 0: " + nPosition);

        boolean flagPqs = false;
        JsonNode nodePqs = nodeGet(node, "pqs");
        if (nodePqs != null) {
            if (!nodePqs.isBoolean())
                throw fail(strAt(strWhere, "pqs"), "true or false is required");
            flagPqs = nodePqs.booleanValue();
        }
        // ITS PQS DATABASE IS NAMED AFTER IT - ticket labnet-4: refused here,
        // not when the unit's PQS is prepared on a network that is up.
        if (flagPqs && strNameUnit.length() > SetupPqs.N_NAME_UNIT_MAX)
            throw fail(strAt(strWhere, "name"), "at most " + SetupPqs.N_NAME_UNIT_MAX
                    + " characters for a unit that runs PQS, whose database is named after"
                    + " it: " + strNameUnit + " has " + strNameUnit.length());

        List<Path> lstDar = new ArrayList<>();
        List<String> lstDarText = lstText(node, "dars", strWhere);
        for (int idxDar = 0; idxDar < lstDarText.size(); idxDar++) {
            lstDar.add(fileOf(dirBase, lstDarText.get(idxDar),
                    strAt(strWhere, "dars[" + idxDar + "]"), SetupArtifacts.STR_EXT_DAR));
        }

        List<String> lstUser = lstText(node, "users", strWhere);
        Set<String> setUser = new LinkedHashSet<>();
        for (String strUser : lstUser) {
            if (!PAT_USER.matcher(strUser).matches())
                throw fail(strAt(strWhere, "users"), "letters, digits, - and _ only: "
                        + strUser);
            if (!setUser.add(strUser))
                throw fail(strAt(strWhere, "users"), "named twice: " + strUser);
        }

        List<App> lstAppNew = new ArrayList<>();
        Set<String> setNameApp = new LinkedHashSet<>();
        List<JsonNode> lstNodeApp = lstNode(node, "apps", strWhere);
        for (int idxApp = 0; idxApp < lstNodeApp.size(); idxApp++) {
            JsonNode nodeApp = lstNodeApp.get(idxApp);
            String strWhereApp = strAt(strWhere, "apps[" + idxApp + "]");
            if (!nodeApp.isObject())
                throw fail(strWhereApp, "an object is required");
            requireKeys(nodeApp, strWhereApp, SET_KEY_APP);
            // LEFT OUT, THE FIRST of the unit's users - the format.
            String strUserApp = strOfOr(nodeApp, "user", strWhereApp,
                    lstUser.isEmpty() ? null : lstUser.get(0));
            if (strUserApp != null && !lstUser.contains(strUserApp))
                throw fail(strAt(strWhereApp, "user"), "is not one of the unit's users: "
                        + strUserApp);
            App appNew = app(nodeApp, strWhereApp, dirBase, strName(nodeApp, strWhereApp),
                    strUserApp);
            // BOTH ARE LEDGER USER IDS ON ONE PARTICIPANT - section 8.
            if (lstUser.contains(appNew.strName()))
                throw fail(strAt(strWhereApp, "name"), "is also one of the unit's users,"
                        + " and both are ledger users on the unit's participant: "
                        + appNew.strName());
            setNameApp.add(appNew.strName());
            lstAppNew.add(appNew);
        }

        Front front = null;
        JsonNode nodeFront = nodeObject(node, "web", strWhere, false);
        if (nodeFront != null) {
            String strWhereFront = strAt(strWhere, "web");
            requireKeys(nodeFront, strWhereFront, SET_KEY_FRONT);
            Map<String, String> mapForward = mapOf(nodeFront, "forward", strWhereFront, false);
            for (Map.Entry<String, String> entry : mapForward.entrySet()) {
                if (!entry.getKey().startsWith("/"))
                    throw fail(strAt(strWhereFront, "forward"),
                            "a prefix starts with /: " + entry.getKey());
                if (!setNameApp.contains(entry.getValue()))
                    throw fail(strAt(strWhereFront, "forward"), entry.getKey()
                            + " is forwarded to " + entry.getValue()
                            + ", which is not an app server of this unit");
            }
            front = new Front(strHost(nodeFront, strWhereFront),
                    dirRootOf(dirBase, strOf(nodeFront, "root", strWhereFront),
                            strAt(strWhereFront, "root")),
                    strOfOr(nodeFront, "fallback", strWhereFront, null), mapForward);
        }
        return new Unit(strNameUnit, nPosition, strScope(node, strWhere), flagPqs, lstDar,
                lstUser, lstAppNew, front);
    }


    /**
     * @param node one entry of `standalone`
     * @param strWhere its place in the file
     * @param dirBase what its paths are relative to
     * @return the standalone app
     */
    private static Standalone standalone(JsonNode node, String strWhere, Path dirBase) {
        if (!node.isObject())
            throw fail(strWhere, "an object is required");
        requireKeys(node, strWhere, SET_KEY_STANDALONE);
        String strNameApp = strName(node, strWhere);
        Front front = null;
        JsonNode nodeFront = nodeObject(node, "web", strWhere, false);
        if (nodeFront != null) {
            String strWhereFront = strAt(strWhere, "web");
            requireKeys(nodeFront, strWhereFront, Set.of("host"));
            // EVERY PATH IS THE APP'S: a standalone app serves its own pages.
            front = new Front(strHost(nodeFront, strWhereFront), null, null,
                    Map.of("/", strNameApp));
        }
        return new Standalone(strNameApp, strScope(node, strWhere),
                app(node, strWhere, dirBase, strNameApp, null), front);
    }


    /**
     * @param node the object that carries `jar`, `health` and the rest
     * @param strWhere its place in the file
     * @param dirBase what its paths are relative to
     * @param strNameApp the app's name
     * @param strUserApp an app server's ledger user, or null
     * @return the app
     */
    private static App app(JsonNode node, String strWhere, Path dirBase, String strNameApp,
            String strUserApp) {
        String strHealth = strOf(node, "health", strWhere);
        if (!strHealth.startsWith("/"))
            throw fail(strAt(strWhere, "health"), "a path starts with /: " + strHealth);
        return new App(strNameApp,
                fileOf(dirBase, strOf(node, "jar", strWhere), strAt(strWhere, "jar"),
                        SetupArtifacts.STR_EXT_JAR),
                strHealth, strUserApp, lstText(node, "links", strWhere),
                mapOf(node, "settings", strWhere, true),
                mapOf(node, "secrets", strWhere, false));
    }


    /**
     * What one entry cannot say about itself: a unit's name, a position and
     * a host held once, an app's name held once in the WHOLE file, and links
     * that name a standalone app or an app server of the same unit.
     *
     * A UNIT AND AN APP MAY SHARE A NAME: the format gives each its own rule,
     * and a unit with one app server is often named as it.
     *
     * @param lstUnitNew the units
     * @param lstStandaloneNew the standalone apps
     */
    private static void requireConsistent(List<Unit> lstUnitNew,
            List<Standalone> lstStandaloneNew) {
        Set<String> setUnit = new LinkedHashSet<>();
        Set<String> setApp = new LinkedHashSet<>();
        Set<String> setStandalone = new LinkedHashSet<>();
        Set<Integer> setPosition = new LinkedHashSet<>();
        Set<String> setHost = new LinkedHashSet<>();
        for (Standalone standalone : lstStandaloneNew) {
            if (!setApp.add(standalone.strName()))
                throw fail("standalone", "named twice: " + standalone.strName());
            setStandalone.add(standalone.strName());
            requireHostOnce(setHost, standalone.front());
        }
        for (Unit unit : lstUnitNew) {
            if (!setUnit.add(unit.strName()))
                throw fail("units", "named twice: " + unit.strName());
            if (!setPosition.add(Integer.valueOf(unit.nPosition())))
                throw fail("units", "position " + unit.nPosition() + " is held twice");
            requireHostOnce(setHost, unit.front());
            for (App app : unit.lstApp()) {
                if (!setApp.add(app.strName()))
                    throw fail("apps", "an app's name is held once in the file: "
                            + app.strName());
            }
        }
        for (Unit unit : lstUnitNew) {
            Set<String> setCallable = new LinkedHashSet<>(setStandalone);
            for (App app : unit.lstApp()) {
                setCallable.add(app.strName());
            }
            for (App app : unit.lstApp()) {
                requireLinks(app, setCallable,
                        "neither a standalone app nor an app server of the same unit");
            }
        }
        for (Standalone standalone : lstStandaloneNew) {
            requireLinks(standalone.app(), setStandalone,
                    "not a standalone app of this file");
        }
    }


    private static void requireHostOnce(Set<String> setHost, Front front) {
        if (front != null && !setHost.add(front.strHost()))
            throw fail("web.host", "used twice: " + front.strHost());
    }


    private static void requireLinks(App app, Set<String> setCallable, String strWhatNot) {
        for (String strLink : app.lstLink()) {
            if (strLink.equals(app.strName()))
                throw fail(app.strName(), "links to itself");
            if (!setCallable.contains(strLink))
                throw fail(app.strName(), "links to " + strLink + ", which is " + strWhatNot);
        }
    }


    private static String strName(JsonNode node, String strWhere) {
        String strValue = strOf(node, "name", strWhere);
        if (!PAT_NAME.matcher(strValue).matches())
            throw fail(strAt(strWhere, "name"), "[a-z][a-z0-9-]* is required: " + strValue);
        if (LocalNetPorts.STR_ROLE_SV.equals(strValue))
            throw fail(strAt(strWhere, "name"), "sv is the super validator's own name");
        return strValue;
    }


    private static String strScope(JsonNode node, String strWhere) {
        String strValue = strOf(node, "scope", strWhere);
        if (!SET_SCOPE.contains(strValue))
            throw fail(strAt(strWhere, "scope"), STR_SCOPE_DELIVERABLE + ", " + STR_SCOPE_TEST
                    + " or " + STR_SCOPE_STANDALONE + " is required: " + strValue);
        return strValue;
    }


    private static String strHost(JsonNode node, String strWhere) {
        String strValue = strOf(node, "host", strWhere);
        if (!PAT_HOST.matcher(strValue).matches())
            throw fail(strAt(strWhere, "host"), "one lower-case DNS label is required: "
                    + strValue);
        return strValue;
    }


    /**
     * @param dirBase the directory of the description file
     * @param strValue a path or a Maven coordinate, as the file states it
     * @param strWhere its place in the file
     * @param strExt what a coordinate's file ends in: dar or jar
     * @return the path, absolute and normalised; for a coordinate, where its
     *         file is kept on this machine once fetched
     */
    private static Path fileOf(Path dirBase, String strValue, String strWhere, String strExt) {
        if (!SetupArtifacts.isCoordinate(strValue))
            return pathOf(dirBase, strValue, strWhere);
        try {
            return SetupArtifacts.fileKept(strValue, strExt);
        }
        catch (IllegalArgumentException ex) {
            throw fail(strWhere, ex.getMessage());
        }
    }


    /**
     * @param dirBase the directory of the description file
     * @param strValue a `web.root`: a path to a directory, or a Maven
     *        coordinate of a `-web.zip`
     * @param strWhere its place in the file
     * @return the directory, absolute and normalised; for a coordinate,
     *         where its zip is unpacked on this machine once fetched
     */
    private static Path dirRootOf(Path dirBase, String strValue, String strWhere) {
        if (!SetupArtifacts.isCoordinate(strValue))
            return pathOf(dirBase, strValue, strWhere);
        try {
            return SetupArtifacts.dirWebKept(strValue);
        }
        catch (IllegalArgumentException ex) {
            throw fail(strWhere, ex.getMessage());
        }
    }


    /**
     * @param dirBase the directory of the description file
     * @param strValue a path as the file states it
     * @param strWhere its place in the file
     * @return it, absolute and normalised
     */
    private static Path pathOf(Path dirBase, String strValue, String strWhere) {
        Path pathValue;
        try {
            pathValue = Path.of(strValue);
        }
        catch (InvalidPathException ex) {
            throw fail(strWhere, "not a path: " + strValue);
        }
        if (pathValue.isAbsolute())
            throw fail(strWhere, "a path relative to the description file is required: "
                    + strValue);
        return dirBase.resolve(pathValue).normalize();
    }


    /**
     * @return the value of a key, or null when it is absent or JSON null
     */
    private static JsonNode nodeGet(JsonNode node, String strKey) {
        JsonNode nodeValue = node.get(strKey);
        return nodeValue == null || nodeValue.isNull() ? null : nodeValue;
    }


    private static JsonNode nodeObject(JsonNode node, String strKey, String strWhere,
            boolean flagRequired) {
        JsonNode nodeValue = nodeGet(node, strKey);
        if (nodeValue == null) {
            if (flagRequired)
                throw fail(strAt(strWhere, strKey), "is required");
            return null;
        }
        if (!nodeValue.isObject())
            throw fail(strAt(strWhere, strKey), "an object is required");
        return nodeValue;
    }


    private static String strOf(JsonNode node, String strKey, String strWhere) {
        String strValue = strOfOr(node, strKey, strWhere, null);
        if (strValue == null)
            throw fail(strAt(strWhere, strKey), "is required");
        return strValue;
    }


    private static String strOfOr(JsonNode node, String strKey, String strWhere,
            String strElse) {
        JsonNode nodeValue = nodeGet(node, strKey);
        if (nodeValue == null)
            return strElse;
        if (!nodeValue.isTextual() || nodeValue.asText().isBlank())
            throw fail(strAt(strWhere, strKey), "a text that is not blank is required");
        return nodeValue.asText();
    }


    /**
     * @return the entries of an array, or none when the key is absent
     */
    private static List<JsonNode> lstNode(JsonNode node, String strKey, String strWhere) {
        JsonNode nodeValue = nodeGet(node, strKey);
        List<JsonNode> lstOut = new ArrayList<>();
        if (nodeValue == null)
            return lstOut;
        if (!nodeValue.isArray())
            throw fail(strAt(strWhere, strKey), "a list is required");
        for (JsonNode nodeEntry : nodeValue) {
            lstOut.add(nodeEntry);
        }
        return lstOut;
    }


    private static List<String> lstText(JsonNode node, String strKey, String strWhere) {
        List<String> lstOut = new ArrayList<>();
        for (JsonNode nodeEntry : lstNode(node, strKey, strWhere)) {
            if (!nodeEntry.isTextual() || nodeEntry.asText().isBlank())
                throw fail(strAt(strWhere, strKey), "every entry is a text that is not blank");
            lstOut.add(nodeEntry.asText());
        }
        return lstOut;
    }


    /**
     * @param flagScalar whether a number or true and false are taken as
     *        their text, as a property is; a secret's reference is text only
     * @return key to value, in file order; empty when the key is absent
     */
    private static Map<String, String> mapOf(JsonNode node, String strKey, String strWhere,
            boolean flagScalar) {
        Map<String, String> mapOut = new LinkedHashMap<>();
        JsonNode nodeValue = nodeObject(node, strKey, strWhere, false);
        if (nodeValue == null)
            return mapOut;
        Iterator<String> itName = nodeValue.fieldNames();
        while (itName.hasNext()) {
            String strName = itName.next();
            JsonNode nodeEntry = nodeValue.get(strName);
            boolean flagOk = nodeEntry.isTextual()
                    || (flagScalar && (nodeEntry.isNumber() || nodeEntry.isBoolean()));
            if (strName.isBlank() || strName.indexOf('=') >= 0 || !flagOk
                    || (!flagScalar && nodeEntry.asText().isBlank()))
                throw fail(strAt(strAt(strWhere, strKey), strName),
                        "a name without = and a text value are required");
            mapOut.put(strName, nodeEntry.asText());
        }
        return mapOut;
    }


    private static void requireKeys(JsonNode node, String strWhere, Set<String> setKnown) {
        Iterator<String> itName = node.fieldNames();
        while (itName.hasNext()) {
            String strName = itName.next();
            if (!setKnown.contains(strName))
                throw fail(strAt(strWhere, strName), "format " + N_FORMAT
                        + " has no such key");
        }
    }


    private static String strAt(String strWhere, String strKey) {
        return strWhere.isEmpty() ? strKey : strWhere + "." + strKey;
    }


    private static IllegalArgumentException fail(String strWhere, String strWhat) {
        return new IllegalArgumentException(strWhere + ": " + strWhat);
    }
}
