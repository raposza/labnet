// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.raposza.runtime.port.PortClass;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Where a setup's apps listen, and its one entry point for everything web.
 * The description file names no port; this is the rule that gives them.
 *
 * <pre>
 *   node first + 250           the setup's identity provider
 *   node first + 251 + index   an app: the standalone apps in the order the
 *                              file lists them, then every unit's app
 *                              servers, units and apps in file order
 *   ui first   + 230           the entry point: every unit's front and every
 *                              standalone app's pages, by name
 *   ui first   + 231           the control interface, on loopback behind the
 *                              entry point
 * </pre>
 *
 * NO LIMIT ON A UNIT'S APP SERVERS - his word of 2026-12-16, "4 app servers
 * will not be enough. No limit." Until then a unit's app servers sat in its
 * participant's own block of ten, slots 6 to 9, which held four. Now every
 * app is numbered in ONE range above the node block, and what bounds it is
 * the node block's thousand: a setup whose last app would leave it is
 * refused.
 *
 * AN APP'S PORT IS NOBODY'S BOOKMARK. An app is reached through the entry
 * point or by its `raposza.link.<name>.url`, so it binds loopback, and an app
 * that enters or leaves the file renumbers the ones after it; that costs
 * nothing.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T18:43:17Z, one range for every app 2026-12-16T08:05:25Z
 *
 * @param mapPortApp app name to port, an app server's or a standalone
 *        app's: an app's name is held once in the file
 * @param nPortEntry the entry point
 */
public record SetupPorts(Map<String, Integer> mapPortApp, int nPortEntry) {

    /** The identity provider, counted from the node block's first port. */
    public static final int N_OFFSET_OIDC = 250;

    /** The first app, counted from the node block's first port. */
    public static final int N_OFFSET_APP = N_OFFSET_OIDC + 1;

    /** The entry point, counted from the UI block's first port. */
    public static final int N_OFFSET_ENTRY = 230;

    /** The control interface, counted from the UI block's first port. */
    public static final int N_OFFSET_CONTROL = N_OFFSET_ENTRY + 1;


    public SetupPorts {
        mapPortApp = Collections.unmodifiableMap(new LinkedHashMap<>(mapPortApp));
    }


    /**
     * @param setup the setup
     * @return its ports on the default blocks
     */
    public static SetupPorts of(SetupDescription setup) {
        return of(setup, LocalNetPorts.N_PORT_FIRST_DEFAULT,
                LocalNetPorts.N_PORT_UI_FIRST_DEFAULT);
    }


    /**
     * @param setup the setup
     * @param nPortFirst the node block's first port
     * @param nPortUiFirst the web UI block's first port
     * @return its ports
     * @throws IllegalArgumentException when a port would leave its thousand:
     *         the file lists more apps than the node block has room for
     */
    public static SetupPorts of(SetupDescription setup, int nPortFirst, int nPortUiFirst) {
        Map<String, Integer> mapOut = new LinkedHashMap<>();
        int nPortNext = nPortFirst + N_OFFSET_APP;
        for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
            mapOut.put(standalone.strName(), Integer.valueOf(nPortNext++));
        }
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            for (SetupDescription.App app : unit.lstApp()) {
                mapOut.put(app.strName(), Integer.valueOf(nPortNext++));
            }
        }
        PortClass.NODE.requireFirst(nPortFirst, N_OFFSET_APP + Math.max(mapOut.size() - 1, 0),
                "first port, with " + mapOut.size() + " apps above the node block");
        PortClass.UI.requireFirst(nPortUiFirst, N_OFFSET_ENTRY, "first web UI port");
        return new SetupPorts(mapOut, nPortUiFirst + N_OFFSET_ENTRY);
    }


    /**
     * @return where a setup's identity provider listens, on the default
     *         node block
     */
    public static int nPortOidc() {
        return nPortOidc(LocalNetPorts.N_PORT_FIRST_DEFAULT);
    }


    /**
     * @param nPortFirst the node block's first port
     * @return where a setup's identity provider listens
     * @throws IllegalArgumentException when the port would leave its thousand
     */
    public static int nPortOidc(int nPortFirst) {
        PortClass.NODE.requireFirst(nPortFirst, N_OFFSET_OIDC, "first port");
        return nPortFirst + N_OFFSET_OIDC;
    }


    /**
     * @return where a setup's control interface listens, on the default UI
     *         block
     */
    public static int nPortControl() {
        return nPortControl(LocalNetPorts.N_PORT_UI_FIRST_DEFAULT);
    }


    /**
     * @param nPortUiFirst the web UI block's first port
     * @return where a setup's control interface listens
     * @throws IllegalArgumentException when the port would leave its thousand
     */
    public static int nPortControl(int nPortUiFirst) {
        PortClass.UI.requireFirst(nPortUiFirst, N_OFFSET_CONTROL, "first web UI port");
        return nPortUiFirst + N_OFFSET_CONTROL;
    }


    /**
     * @param strName an app's name, an app server's or a standalone app's
     * @return where that app listens
     * @throws IllegalArgumentException for a name that has no app
     */
    public int nPortApp(String strName) {
        Integer nPort = mapPortApp.get(strName);
        if (nPort == null)
            throw new IllegalArgumentException("no app is named " + strName);
        return nPort.intValue();
    }
}
