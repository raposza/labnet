// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A running setup's control interface: what runs, and one app started,
 * stopped or restarted on its own - his decisions 5 and 6 of 2026-12-15 and
 * 21 of 2026-12-16 (`raposza/infra/infra-plans`,
 * `plans/labnet-app-platform.md`).
 *
 * THE INTERFACE IS HTTP WITH STABLE NAMES, and the page is one client of it:
 * the Sandbox GUI becomes another later. Everything the page shows came from
 * one of these calls.
 *
 * <pre>
 *   GET  /api/setup                 the setup: name, Splice, participants,
 *                                   the identity provider, the apps, the
 *                                   nodes and the pages
 *   GET  /api/nodes                 every participant and the identity
 *                                   provider: name, kind, port, healthy,
 *                                   url, log
 *   GET  /api/nodes/&lt;name&gt;          one of them
 *   GET  /api/nodes/&lt;name&gt;/log      the end of its log, where it has one
 *   GET  /api/apps                  every app: name, unit, port, running,
 *                                   healthy
 *   GET  /api/apps/&lt;name&gt;           one app
 *   GET  /api/apps/&lt;name&gt;/log       the end of its log, text; ?lines=200
 *   POST /api/apps/&lt;name&gt;/start     ) one app on its own; the others and
 *   POST /api/apps/&lt;name&gt;/stop      ) the participants keep running. The
 *   POST /api/apps/&lt;name&gt;/restart   ) answer comes when it is done
 *   GET  /api/snapshots             every snapshot of the setup: name,
 *                                   created, usable, why
 *   POST /api/snapshots/&lt;name&gt;/save     ) 202: the apps and the network
 *   POST /api/snapshots/&lt;name&gt;/restore  ) stop, the cluster is copied, they
 *                                       ) start again; `busy` and `last` of
 *                                       ) /api/setup say how it goes and went
 *   POST /api/snapshots/&lt;name&gt;/delete   done when it answers
 *   POST /api/fresh                 202: reset to fresh - the apps and the
 *                                   network stop, the cluster is deleted, a
 *                                   new network is founded; `busy` and
 *                                   `last` of /api/setup say how it goes
 *   GET  /api/init                  the running network's parties and users
 *                                   as an init file, to save
 *   POST /api/init?name=&lt;file&gt;     202: the body, an init file, is loaded
 *                                   into the network; 400 when it does not
 *                                   fit the setup or one was loaded already;
 *                                   `init` of /api/setup says what was
 *   GET  /                          the control page
 *   GET  /raposza/...               the page's fonts, tokens and logo
 * </pre>
 *
 * THE PAGE FOLLOWS RAPOSZA DESIGN - his word of 2026-12-16, "We should use
 * the Design". `com.raposza.design:raposza-design` is carried on the
 * classpath and its `META-INF/resources/raposza/` is answered here as
 * `/raposza/...`, so nothing is loaded from another host - its
 * `GUIDELINE.md`, section 2. The page uses the `--rz-*` properties and
 * writes no colour, font or radius of its own. It is ONE CENTRED COLUMN OF
 * LIMITED WIDTH, section 3 of the same guideline: `--rz-page-width`, which
 * is raposza-design 0.6.0. LabNet carries 0.4.0, where the property is not
 * defined, so its value, 1120px, stands here as the fallback until LabNet
 * takes 0.6.0.
 *
 * A BUTTON THAT CANNOT BE USED IS DISABLED - his word of 2026-12-16: Start
 * on a running app, Stop and Restart on a stopped one, an app's buttons
 * while it is acted on, and every button while a snapshot cycle runs.
 *
 * IT LISTENS ON LOOPBACK and is reached through the setup's one entry point,
 * as `labnet.<web.domain>`: {@link SetupRunner#lstSiteEntry} forwards that
 * host here, as it forwards a standalone app's.
 *
 * NO LOGIN. LabNet is insecure by design at runtime and never runs on the
 * Internet - `AGENTS.md` section 1, `SUITE.md` B1.
 *
 * A POST FROM A PAGE OF ANOTHER ORIGIN IS REFUSED, 403 - ticket labnet-5.
 * The POSTs take no body and no header of their own, so a form or a script
 * of any page the user's browser has open could send them, and a login in
 * front of LabNet would not stop it: the browser sends the user's session
 * along. {@link #isOwnOrigin} says what is taken. A GET is left as it is.
 *
 * THE JDK'S OWN HTTP SERVER, `com.sun.net.httpserver`: no dependency enters
 * the build for it.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T08:15:59Z, the nodes and the pages 2026-12-16T13:01:46Z,
 * the origin of a POST 2026-12-17T06:21:08Z, reset to fresh and the init file
 * 2026-12-17T07:43:39Z
 */
public final class SetupControl {

    /** The label of the control page's host, in front of the web domain. */
    public static final String STR_HOST_LABEL = "labnet";

    public static final String STR_VERB_START = "start";

    public static final String STR_VERB_STOP = "stop";

    public static final String STR_VERB_RESTART = "restart";

    /** A snapshot's verb: take it. */
    public static final String STR_VERB_SAVE = "save";

    /** A snapshot's verb: reset the setup to it. */
    public static final String STR_VERB_RESTORE = "restore";

    /** A snapshot's verb: remove it. */
    public static final String STR_VERB_DELETE = "delete";

    private static final String STR_PATH_API_SETUP = "/api/setup";

    private static final String STR_PATH_API_APPS = "/api/apps";

    private static final String STR_PATH_API_NODES = "/api/nodes";

    private static final String STR_PATH_API_SNAPSHOTS = "/api/snapshots";

    private static final String STR_PATH_API_FRESH = "/api/fresh";

    private static final String STR_PATH_API_INIT = "/api/init";

    /** What an uploaded init file is called when the request does not say. */
    static final String STR_SOURCE_DEFAULT = "the uploaded file";

    /** The most of a name an uploaded init file is reported under. */
    private static final int N_SOURCE_MAX = 128;

    /** Where the design package's files are answered. */
    private static final String STR_PATH_DESIGN = "/raposza/";

    /** Where a jar keeps what is served as it is. */
    private static final String STR_RESOURCE_ROOT = "META-INF/resources";

    /** What the design package holds, by the end of its name. */
    private static final Map<String, String> MAP_TYPE_DESIGN = Map.of(
            ".css", "text/css; charset=utf-8",
            ".woff2", "font/woff2",
            ".ttf", "font/ttf",
            ".svg", "image/svg+xml",
            ".ico", "image/x-icon",
            ".png", "image/png",
            ".txt", "text/plain; charset=utf-8",
            ".md", "text/plain; charset=utf-8");

    /** A node's kind: a participant with its validator app. */
    public static final String STR_KIND_PARTICIPANT = "participant";

    /** A node's kind: the setup's identity provider. */
    public static final String STR_KIND_IDENTITY = "identity";

    /** A node's kind: a unit's PQS. */
    public static final String STR_KIND_PQS = "pqs";

    private static final int N_LINES_DEFAULT = 200;

    private static final int N_LINES_MAX = 5000;

    /** How much of a log's end is read to find its last lines. */
    private static final long N_BYTES_TAIL = 1L << 20;

    private static final int N_THREADS = 4;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Target target;
    private final int nPort;

    private HttpServer server;
    private ExecutorService executor;


    /**
     * One app, as the interface reports it.
     *
     * @param strName the app's name
     * @param strUnit its unit, or null for a standalone app
     * @param nPort where it listens
     * @param flagRunning whether its process is alive
     * @param flagHealthy whether its health path answers 200
     * @param fileLog its log
     */
    public record AppState(String strName, String strUnit, int nPort, boolean flagRunning,
            boolean flagHealthy, Path fileLog) {
    }


    /**
     * What runs under the apps, as the interface reports it: a participant
     * or the identity provider. It is reported, not started or stopped.
     *
     * @param strName its name: the participant's, or the provider's
     * @param strKind {@link #STR_KIND_PARTICIPANT}, {@link #STR_KIND_PQS} or
     *        {@link #STR_KIND_IDENTITY}
     * @param nPort a participant's JSON Ledger API, a PQS's health port, the
     *        provider's own port
     * @param flagHealthy a participant: its validator app's readyz answers
     *        200, which it does only on a participant that is up; the
     *        provider: it runs and serves its public keys
     * @param strUrl a page of its own to open, or null
     * @param fileLog its log, or null when it has none of its own
     */
    public record NodeState(String strName, String strKind, int nPort, boolean flagHealthy,
            String strUrl, Path fileLog) {
    }


    /**
     * One page a browser can open.
     *
     * @param strTitle what it is
     * @param strUrl where it is
     */
    public record PageLink(String strTitle, String strUrl) {
    }


    /**
     * One snapshot of the setup.
     *
     * @param strName its name
     * @param strCreated when it was taken, as it recorded it; empty when it
     *        did not
     * @param strWhyNot why the setup cannot be reset to it, or null when it
     *        can
     */
    public record SnapshotState(String strName, String strCreated, String strWhyNot) {
    }


    /** What is asked for cannot be done NOW: answered 409. */
    public static final class BusyException extends RuntimeException {

        private static final long serialVersionUID = 1L;


        /**
         * @param strWhy what is in the way
         */
        public BusyException(String strWhy) {
            super(strWhy);
        }
    }


    /**
     * What the interface is an interface TO. {@link SetupRunner} is the one
     * implementation that runs; a test gives another.
     */
    public interface Target {

        /** @return the setup's name */
        String strName();

        /** @return THE Splice version */
        String strSplice();

        /** @return the participants that run, `sv` first */
        List<String> lstParticipant();

        /** @return the identity provider's issuer, or null when the setup runs none */
        String strIssuer();

        /** @return every app, in start order */
        List<AppState> lstApp();

        /** @return the participants, `sv` first, then the identity provider when the setup runs one */
        List<NodeState> lstNode();

        /** @return every page a browser can open: the fronts, then Splice's own */
        List<PageLink> lstPage();

        /**
         * Blocks until it is done.
         *
         * @param strVerb start, stop or restart
         * @param strApp an app's name
         * @return what happened, one line
         * @throws IllegalArgumentException for an app or a verb there is not
         * @throws RuntimeException when the app does not come up or go down
         */
        String strAct(String strVerb, String strApp);

        /** @return every snapshot of the setup, by name */
        List<SnapshotState> lstSnapshot();

        /** @return what a snapshot cycle is doing now, or null when none runs */
        String strBusy();

        /** @return how the last snapshot cycle ended, or null before the first */
        String strLastCycle();

        /**
         * A delete is done when this returns; a save and a restore are
         * started and this returns at once.
         *
         * @param strVerb save, restore or delete
         * @param strName the snapshot
         * @return what was done or started, one line
         * @throws IllegalArgumentException for a name that cannot be used or
         *         a snapshot that does not fit the setup
         * @throws BusyException while another cycle runs
         */
        String strSnapshot(String strVerb, String strName);

        /**
         * Started, and this returns at once; `busy` and `last` say how it
         * goes and went.
         *
         * @return what was started, one line
         * @throws BusyException while something else runs
         */
        default String strFresh() {
            throw new UnsupportedOperationException("this setup is not reset to fresh");
        }

        /**
         * Checked, then started, and this returns at once.
         *
         * @param strJson an init file's text
         * @param strSource what it is called
         * @return what was started, one line
         * @throws IllegalArgumentException when it does not fit the setup or
         *         one was loaded already
         * @throws BusyException while something else runs
         */
        default String strLoad(String strJson, String strSource) {
            throw new UnsupportedOperationException("this setup loads no init file");
        }

        /**
         * @return the running network's parties and users as an init file
         * @throws BusyException while something else runs
         */
        default String strExport() {
            throw new UnsupportedOperationException("this setup exports no init file");
        }

        /** @return what was loaded into the running network, or null for nothing */
        default String strInit() {
            return null;
        }
    }


    /**
     * @param target the running setup
     * @param nPort the loopback port to listen on; 0 for any free one
     */
    public SetupControl(Target target, int nPort) {
        this.target = target;
        this.nPort = nPort;
    }


    /**
     * @throws IOException when the port cannot be bound
     */
    public synchronized void start() throws IOException {
        if (server != null)
            return;
        HttpServer serverNew = HttpServer.create(new InetSocketAddress(
                InetAddress.getByName(LocalNetRunner.STR_HOST), nPort), 0);
        ExecutorService executorNew = Executors.newFixedThreadPool(N_THREADS, runnable -> {
            Thread thread = new Thread(runnable, "setup-control");
            thread.setDaemon(true);
            return thread;
        });
        serverNew.setExecutor(executorNew);
        serverNew.createContext("/", this::handle);
        serverNew.start();
        server = serverNew;
        executor = executorNew;
    }


    /**
     * @return the port it listens on; 0 before the start
     */
    public synchronized int nPortBound() {
        return server == null ? 0 : server.getAddress().getPort();
    }


    /** Safe to call twice, and before a start. */
    public synchronized void stop() {
        if (server != null)
            server.stop(0);
        if (executor != null)
            executor.shutdownNow();
        server = null;
        executor = null;
    }


    private void handle(HttpExchange exchange) throws IOException {
        try {
            route(exchange);
        }
        catch (IllegalArgumentException ex) {
            sendError(exchange, 404, ex.getMessage());
        }
        catch (BusyException ex) {
            sendError(exchange, 409, ex.getMessage());
        }
        catch (RuntimeException ex) {
            sendError(exchange, 500, ex.getMessage());
        }
        finally {
            exchange.close();
        }
    }


    private void route(HttpExchange exchange) throws IOException {
        String strMethod = exchange.getRequestMethod();
        String strPath = exchange.getRequestURI().getPath();
        boolean flagGet = "GET".equals(strMethod);
        if ("POST".equals(strMethod) && !isOwnOrigin(exchange)) {
            sendError(exchange, 403, "a request that changes something is taken from this"
                    + " interface's own page, not from a page of another origin");
            return;
        }
        if (flagGet && ("/".equals(strPath) || "/index.html".equals(strPath))) {
            send(exchange, 200, "text/html; charset=utf-8", STR_PAGE);
            return;
        }
        if (flagGet && strPath.startsWith(STR_PATH_DESIGN)) {
            sendDesign(exchange, strPath);
            return;
        }
        if (flagGet && STR_PATH_API_SETUP.equals(strPath)) {
            send(exchange, 200, "application/json", strJsonSetup());
            return;
        }
        if (flagGet && STR_PATH_API_APPS.equals(strPath)) {
            send(exchange, 200, "application/json", nodeApps().toString());
            return;
        }
        if (flagGet && STR_PATH_API_NODES.equals(strPath)) {
            send(exchange, 200, "application/json", nodeNodes().toString());
            return;
        }
        if (strPath.startsWith(STR_PATH_API_NODES + "/")) {
            String[] arrNode = strPath.substring(STR_PATH_API_NODES.length() + 1)
                    .split("/", -1);
            NodeState node = node(arrNode[0]);
            if (arrNode.length == 1 && flagGet) {
                send(exchange, 200, "application/json", nodeNode(node).toString());
            }
            else if (arrNode.length == 2 && "log".equals(arrNode[1]) && flagGet) {
                send(exchange, 200, "text/plain; charset=utf-8", strTail(node.fileLog(),
                        nLines(exchange.getRequestURI().getQuery())));
            }
            else {
                sendError(exchange, 405, strMethod + " is not what " + strPath + " takes");
            }
            return;
        }
        if (STR_PATH_API_FRESH.equals(strPath)) {
            if (!"POST".equals(strMethod)) {
                sendError(exchange, 405, strMethod + " is not what " + strPath + " takes");
                return;
            }
            ObjectNode nodeOut = MAPPER.createObjectNode();
            nodeOut.put("result", target.strFresh());
            send(exchange, 202, "application/json", nodeOut.toString());
            return;
        }
        if (STR_PATH_API_INIT.equals(strPath)) {
            routeInit(exchange, strMethod);
            return;
        }
        if (flagGet && STR_PATH_API_SNAPSHOTS.equals(strPath)) {
            send(exchange, 200, "application/json", nodeSnapshots().toString());
            return;
        }
        if (strPath.startsWith(STR_PATH_API_SNAPSHOTS + "/")) {
            routeSnapshot(exchange, strMethod, strPath);
            return;
        }
        if (!strPath.startsWith(STR_PATH_API_APPS + "/")) {
            sendError(exchange, 404, "no such path: " + strPath);
            return;
        }
        String[] arrPart = strPath.substring(STR_PATH_API_APPS.length() + 1).split("/", -1);
        AppState app = app(arrPart[0]);
        if (arrPart.length == 1 && flagGet) {
            send(exchange, 200, "application/json", nodeApp(app).toString());
        }
        else if (arrPart.length == 2 && "log".equals(arrPart[1]) && flagGet) {
            send(exchange, 200, "text/plain; charset=utf-8", strTail(app.fileLog(),
                    nLines(exchange.getRequestURI().getQuery())));
        }
        else if (arrPart.length == 2 && "POST".equals(strMethod) && isVerb(arrPart[1])) {
            ObjectNode nodeOut = MAPPER.createObjectNode();
            nodeOut.put("name", app.strName());
            nodeOut.put("verb", arrPart[1]);
            nodeOut.put("result", target.strAct(arrPart[1], app.strName()));
            nodeOut.set("app", nodeApp(app(app.strName())));
            send(exchange, 200, "application/json", nodeOut.toString());
        }
        else {
            sendError(exchange, 405, strMethod + " is not what " + strPath + " takes");
        }
    }


    /**
     * @param exchange a request
     * @return whether it may change something: {@link #isOwnOrigin(String,
     *         String, String)} on its `Origin`, its `Sec-Fetch-Site` and the
     *         host it was addressed to - behind the entry point the host the
     *         entry point was asked for, which it states as
     *         {@link LocalNetWeb#STR_HEADER_FORWARDED_HOST}, else `Host`
     */
    private static boolean isOwnOrigin(HttpExchange exchange) {
        String strHost = exchange.getRequestHeaders()
                .getFirst(LocalNetWeb.STR_HEADER_FORWARDED_HOST);
        if (strHost == null || strHost.isBlank())
            strHost = exchange.getRequestHeaders().getFirst("Host");
        return isOwnOrigin(exchange.getRequestHeaders().getFirst("Origin"),
                exchange.getRequestHeaders().getFirst("Sec-Fetch-Site"), strHost);
    }


    /**
     * WHAT A BROWSER SAYS ABOUT THE PAGE A REQUEST COMES FROM. A request
     * with neither header - curl, the Sandbox GUI as a client, a test - is
     * taken: the check stops a page of another site, it is no login.
     *
     * A PAGE CANNOT SET THE FORWARDED HOST ITSELF: a form sends no header of
     * its own, a script that sets one is asked first by the browser and this
     * interface answers no such question, and the entry point replaces the
     * caller's.
     *
     * @param strOrigin the request's `Origin`, or null
     * @param strFetchSite its `Sec-Fetch-Site`, or null
     * @param strHost the host it was addressed to, with its port when it
     *        named one, or null
     * @return false when `Sec-Fetch-Site` is there and is neither
     *         `same-origin` nor `none`, or `Origin` is there and what follows
     *         its scheme is not that host
     */
    static boolean isOwnOrigin(String strOrigin, String strFetchSite, String strHost) {
        if (strFetchSite != null && !strFetchSite.isBlank()) {
            String strSite = strFetchSite.trim().toLowerCase(Locale.ROOT);
            if (!"same-origin".equals(strSite) && !"none".equals(strSite))
                return false;
        }
        if (strOrigin == null || strOrigin.isBlank())
            return true;
        if (strHost == null || strHost.isBlank())
            return false;
        String strFrom = strOrigin.trim().toLowerCase(Locale.ROOT);
        int nScheme = strFrom.indexOf("://");
        if (nScheme < 0)
            return false;
        return strFrom.substring(nScheme + 3).equals(strHost.trim().toLowerCase(Locale.ROOT));
    }


    /**
     * ONE FILE OF THE DESIGN PACKAGE, read off the classpath. Only a name
     * that ends as one of its files do, and never one that climbs: the
     * answer to anything else is 404.
     *
     * @param exchange the request
     * @param strPath its path, which starts with {@link #STR_PATH_DESIGN}
     */
    private static void sendDesign(HttpExchange exchange, String strPath) throws IOException {
        String strType = null;
        for (Map.Entry<String, String> entry : MAP_TYPE_DESIGN.entrySet()) {
            if (strPath.endsWith(entry.getKey()))
                strType = entry.getValue();
        }
        if (strType == null || strPath.contains("..") || strPath.indexOf('\\') >= 0) {
            sendError(exchange, 404, "no such path: " + strPath);
            return;
        }
        byte[] arrBody;
        try (InputStream in = SetupControl.class.getClassLoader()
                .getResourceAsStream(STR_RESOURCE_ROOT + strPath)) {
            if (in == null) {
                sendError(exchange, 404, "no such path: " + strPath);
                return;
            }
            arrBody = in.readAllBytes();
        }
        exchange.getResponseHeaders().set("Content-Type", strType);
        exchange.getResponseHeaders().set("Cache-Control", "max-age=3600");
        exchange.sendResponseHeaders(200, arrBody.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(arrBody);
        }
    }


    /**
     * @param exchange the request
     * @param strMethod its method
     * @param strPath its path, below {@link #STR_PATH_API_SNAPSHOTS}
     */
    private void routeSnapshot(HttpExchange exchange, String strMethod, String strPath)
            throws IOException {
        String[] arrPart = strPath.substring(STR_PATH_API_SNAPSHOTS.length() + 1)
                .split("/", -1);
        boolean flagSave = arrPart.length == 2 && STR_VERB_SAVE.equals(arrPart[1]);
        boolean flagDelete = arrPart.length == 2 && STR_VERB_DELETE.equals(arrPart[1]);
        boolean flagRestore = arrPart.length == 2 && STR_VERB_RESTORE.equals(arrPart[1]);
        if (!"POST".equals(strMethod) || !(flagSave || flagDelete || flagRestore)) {
            sendError(exchange, 405, strMethod + " is not what " + strPath + " takes");
            return;
        }
        if (!flagSave) {
            boolean flagFound = false;
            for (SnapshotState snapshot : target.lstSnapshot()) {
                if (snapshot.strName().equals(arrPart[0]))
                    flagFound = true;
            }
            if (!flagFound)
                throw new IllegalArgumentException("no snapshot is named " + arrPart[0]);
        }
        String strResult;
        try {
            strResult = target.strSnapshot(arrPart[1], arrPart[0]);
        }
        catch (IllegalArgumentException ex) {
            sendError(exchange, 400, ex.getMessage());
            return;
        }
        ObjectNode nodeOut = MAPPER.createObjectNode();
        nodeOut.put("name", arrPart[0]);
        nodeOut.put("verb", arrPart[1]);
        nodeOut.put("result", strResult);
        send(exchange, flagDelete ? 200 : 202, "application/json", nodeOut.toString());
    }


    /**
     * @param exchange a request for {@link #STR_PATH_API_INIT}
     * @param strMethod its method
     */
    private void routeInit(HttpExchange exchange, String strMethod) throws IOException {
        if ("GET".equals(strMethod)) {
            String strExport = target.strExport();
            exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\""
                    + target.strName() + SetupInit.STR_SUFFIX + "\"");
            send(exchange, 200, "application/json", strExport);
            return;
        }
        if (!"POST".equals(strMethod)) {
            sendError(exchange, 405, strMethod + " is not what " + STR_PATH_API_INIT + " takes");
            return;
        }
        byte[] arrBody;
        try (InputStream in = exchange.getRequestBody()) {
            arrBody = in.readNBytes(SetupInit.N_BYTES_MAX + 1);
        }
        if (arrBody.length > SetupInit.N_BYTES_MAX) {
            sendError(exchange, 413, "an init file is at most " + SetupInit.N_BYTES_MAX
                    + " bytes");
            return;
        }
        String strResult;
        try {
            strResult = target.strLoad(new String(arrBody, StandardCharsets.UTF_8),
                    strSourceOf(exchange.getRequestURI().getRawQuery()));
        }
        catch (IllegalArgumentException ex) {
            sendError(exchange, 400, ex.getMessage());
            return;
        }
        ObjectNode nodeOut = MAPPER.createObjectNode();
        nodeOut.put("result", strResult);
        send(exchange, 202, "application/json", nodeOut.toString());
    }


    /**
     * @param strQueryRaw a request's query, not decoded, or null
     * @return its `name`, decoded, without control characters and cut to
     *         {@link #N_SOURCE_MAX}; {@link #STR_SOURCE_DEFAULT} without one
     */
    static String strSourceOf(String strQueryRaw) {
        if (strQueryRaw == null)
            return STR_SOURCE_DEFAULT;
        for (String strPair : strQueryRaw.split("&")) {
            if (!strPair.startsWith("name="))
                continue;
            String strName;
            try {
                strName = URLDecoder.decode(strPair.substring("name=".length()),
                        StandardCharsets.UTF_8);
            }
            catch (IllegalArgumentException ex) {
                continue;
            }
            StringBuilder sb = new StringBuilder();
            for (int idxChar = 0; idxChar < strName.length(); idxChar++) {
                char chHere = strName.charAt(idxChar);
                if (chHere >= 0x20 && chHere != 0x7f)
                    sb.append(chHere);
            }
            String strOut = sb.toString().strip();
            if (strOut.length() > N_SOURCE_MAX)
                strOut = strOut.substring(0, N_SOURCE_MAX);
            if (!strOut.isEmpty())
                return strOut;
        }
        return STR_SOURCE_DEFAULT;
    }


    private ArrayNode nodeSnapshots() {
        ArrayNode nodeOut = MAPPER.createArrayNode();
        for (SnapshotState snapshot : target.lstSnapshot()) {
            ObjectNode nodeSnap = nodeOut.addObject();
            nodeSnap.put("name", snapshot.strName());
            nodeSnap.put("created", snapshot.strCreated());
            nodeSnap.put("usable", snapshot.strWhyNot() == null);
            if (snapshot.strWhyNot() == null)
                nodeSnap.putNull("why");
            else
                nodeSnap.put("why", snapshot.strWhyNot());
        }
        return nodeOut;
    }


    private static boolean isVerb(String strVerb) {
        return STR_VERB_START.equals(strVerb) || STR_VERB_STOP.equals(strVerb)
                || STR_VERB_RESTART.equals(strVerb);
    }


    /**
     * @param strName a name out of a request's path
     * @return that app
     * @throws IllegalArgumentException when the setup has no such app; a
     *         name is never used as a path before it was found here
     */
    private AppState app(String strName) {
        for (AppState app : target.lstApp()) {
            if (app.strName().equals(strName))
                return app;
        }
        throw new IllegalArgumentException("no app is named " + strName);
    }


    /**
     * @param strName a name out of a request's path
     * @return that node
     * @throws IllegalArgumentException when the setup has no such node
     */
    private NodeState node(String strName) {
        for (NodeState node : target.lstNode()) {
            if (node.strName().equals(strName))
                return node;
        }
        throw new IllegalArgumentException("no node is named " + strName);
    }


    private ArrayNode nodeNodes() {
        ArrayNode nodeOut = MAPPER.createArrayNode();
        for (NodeState node : target.lstNode()) {
            nodeOut.add(nodeNode(node));
        }
        return nodeOut;
    }


    private static ObjectNode nodeNode(NodeState node) {
        ObjectNode nodeOut = MAPPER.createObjectNode();
        nodeOut.put("name", node.strName());
        nodeOut.put("kind", node.strKind());
        nodeOut.put("port", node.nPort());
        nodeOut.put("healthy", node.flagHealthy());
        if (node.strUrl() == null)
            nodeOut.putNull("url");
        else
            nodeOut.put("url", node.strUrl());
        nodeOut.put("log", node.fileLog() != null);
        return nodeOut;
    }


    private String strJsonSetup() {
        ObjectNode nodeOut = MAPPER.createObjectNode();
        nodeOut.put("name", target.strName());
        nodeOut.put("splice", target.strSplice());
        ArrayNode nodeParticipants = nodeOut.putArray("participants");
        for (String strParticipant : target.lstParticipant()) {
            nodeParticipants.add(strParticipant);
        }
        if (target.strIssuer() == null)
            nodeOut.putNull("identity");
        else
            nodeOut.putObject("identity").put("issuer", target.strIssuer());
        nodeOut.set("apps", nodeApps());
        nodeOut.set("nodes", nodeNodes());
        ArrayNode nodePages = nodeOut.putArray("pages");
        for (PageLink page : target.lstPage()) {
            nodePages.addObject().put("title", page.strTitle()).put("url", page.strUrl());
        }
        nodeOut.set("snapshots", nodeSnapshots());
        String strBusy = target.strBusy();
        if (strBusy == null)
            nodeOut.putNull("busy");
        else
            nodeOut.put("busy", strBusy);
        String strLast = target.strLastCycle();
        if (strLast == null)
            nodeOut.putNull("last");
        else
            nodeOut.put("last", strLast);
        String strInit = target.strInit();
        if (strInit == null)
            nodeOut.putNull("init");
        else
            nodeOut.put("init", strInit);
        return nodeOut.toString();
    }


    private ArrayNode nodeApps() {
        ArrayNode nodeOut = MAPPER.createArrayNode();
        for (AppState app : target.lstApp()) {
            nodeOut.add(nodeApp(app));
        }
        return nodeOut;
    }


    private static ObjectNode nodeApp(AppState app) {
        ObjectNode nodeOut = MAPPER.createObjectNode();
        nodeOut.put("name", app.strName());
        if (app.strUnit() == null)
            nodeOut.putNull("unit");
        else
            nodeOut.put("unit", app.strUnit());
        nodeOut.put("port", app.nPort());
        nodeOut.put("running", app.flagRunning());
        nodeOut.put("healthy", app.flagHealthy());
        return nodeOut;
    }


    /**
     * @param strQuery a request's query, or null
     * @return its `lines`, between 1 and {@link #N_LINES_MAX}
     */
    static int nLines(String strQuery) {
        if (strQuery != null) {
            for (String strPair : strQuery.split("&")) {
                if (!strPair.startsWith("lines="))
                    continue;
                try {
                    return Math.max(1, Math.min(N_LINES_MAX,
                            Integer.parseInt(strPair.substring("lines=".length()))));
                }
                catch (NumberFormatException ex) {
                    return N_LINES_DEFAULT;
                }
            }
        }
        return N_LINES_DEFAULT;
    }


    /**
     * @param file a log, which may not exist yet
     * @param cntLine how many lines
     * @return its last lines, from at most the last mebibyte of it
     */
    static String strTail(Path file, int cntLine) throws IOException {
        if (file == null || !Files.isRegularFile(file))
            return "";
        byte[] arrTail;
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            long nFrom = Math.max(0L, raf.length() - N_BYTES_TAIL);
            raf.seek(nFrom);
            arrTail = new byte[(int) (raf.length() - nFrom)];
            raf.readFully(arrTail);
        }
        String[] arrLine = new String(arrTail, StandardCharsets.UTF_8).split("\n", -1);
        int cntAll = arrLine.length;
        if (cntAll > 0 && arrLine[cntAll - 1].isEmpty())
            cntAll--;
        StringBuilder sb = new StringBuilder();
        for (int idxLine = Math.max(0, cntAll - cntLine); idxLine < cntAll; idxLine++) {
            sb.append(arrLine[idxLine]).append('\n');
        }
        return sb.toString();
    }


    private static void sendError(HttpExchange exchange, int nStatus, String strWhy)
            throws IOException {
        ObjectNode nodeOut = MAPPER.createObjectNode();
        nodeOut.put("error", strWhy == null ? "" : strWhy);
        send(exchange, nStatus, "application/json", nodeOut.toString());
    }


    private static void send(HttpExchange exchange, int nStatus, String strType, String strBody)
            throws IOException {
        byte[] arrBody = strBody.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", strType);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(nStatus, arrBody.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(arrBody);
        }
    }


    /**
     * THE PAGE IS A CLIENT OF THE API ABOVE and holds nothing of its own: it
     * asks every three seconds and draws what it was told.
     */
    private static final String STR_PAGE = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
            <meta charset="utf-8">
            <title>LabNet</title>
            <link rel="stylesheet" href="/raposza/fonts.css">
            <link rel="stylesheet" href="/raposza/tokens.css">
            <style>
            body { margin: 0 auto; max-width: var(--rz-page-width, 1120px); padding: var(--rz-pad-page); background: var(--rz-bg); color: var(--rz-fg);
              font-family: var(--rz-font-sans); font-size: var(--rz-font-size); }
            header { display: flex; align-items: center; gap: var(--rz-gap); margin-bottom: var(--rz-gap-small); }
            header img { height: var(--rz-row-height); }
            h1 { font-size: var(--rz-font-size-title); margin: 0; }
            h2 { font-size: var(--rz-font-size-large); margin: 0 0 var(--rz-gap-small) 0; }
            #about { color: var(--rz-fg-muted); margin: 0 0 var(--rz-gap) 0; }
            .card { background: var(--rz-surface); border: 1px solid var(--rz-border);
              border-radius: var(--rz-arc-card); padding: var(--rz-pad-card); margin-bottom: var(--rz-gap); }
            table { border-collapse: collapse; }
            th, td { text-align: left; height: var(--rz-row-height); padding: 0 var(--rz-pad-card) 0 0;
              border-bottom: 1px solid var(--rz-border); }
            th { color: var(--rz-fg-muted); font-weight: 600; }
            button { font: inherit; color: var(--rz-fg); background: var(--rz-surface);
              border: 1px solid var(--rz-border); border-radius: var(--rz-arc); padding: 3px 10px;
              margin-right: var(--rz-gap-small); cursor: pointer; }
            button:hover:enabled { border-color: var(--rz-accent); color: var(--rz-accent); }
            button:disabled { color: var(--rz-fg-muted); background: var(--rz-bg); cursor: default; }
            a { color: var(--rz-accent); }
            .chip { display: inline-block; border-radius: 999px; padding: 3px 10px;
              color: var(--rz-surface); font-size: var(--rz-font-size-small); }
            .chip.ok { background: var(--rz-ok); }
            .chip.bad { background: var(--rz-bad); }
            .chip.off { background: var(--rz-stopped); }
            pre { font-family: var(--rz-font-mono); font-size: var(--rz-font-size-small);
              background: var(--rz-code-bg); border-radius: var(--rz-arc); padding: var(--rz-gap);
              max-height: 30rem; overflow: auto; margin: 0; }
            ul { margin: 0; padding-left: var(--rz-pad-card); line-height: var(--rz-row-height-compact); }
            #said { min-height: var(--rz-row-height-compact); color: var(--rz-fg-muted);
              margin: var(--rz-gap-small) 0 0 0; }
            input { font: inherit; color: var(--rz-fg); background: var(--rz-surface);
              border: 1px solid var(--rz-border); border-radius: var(--rz-arc); padding: 3px 10px;
              margin-right: var(--rz-gap-small); }
            #busy { color: var(--rz-accent); font-weight: 600; margin: 0 0 var(--rz-gap) 0; }
            #snapsaid, #last, #initsaid, #initstate { color: var(--rz-fg-muted);
              margin: var(--rz-gap-small) 0 0 0; }
            </style>
            </head>
            <body>
            <header>
            <img src="/raposza/logo/raposza_main.svg" alt="Raposza">
            <h1 id="title">LabNet</h1>
            </header>
            <p id="about"></p>
            <p id="busy" hidden></p>
            <section class="card">
            <h2>Apps</h2>
            <table>
            <thead><tr><th>App</th><th>Unit</th><th>Port</th><th>State</th><th></th></tr></thead>
            <tbody id="apps"></tbody>
            </table>
            <p id="said"></p>
            </section>
            <section class="card">
            <h2>Participants, PQS and identity provider</h2>
            <table>
            <thead><tr><th>Name</th><th>Kind</th><th>Port</th><th>State</th><th></th></tr></thead>
            <tbody id="nodes"></tbody>
            </table>
            </section>
            <section class="card">
            <h2>Snapshots</h2>
            <p><input id="snapname" placeholder="name"><button id="snapsave">Create snapshot</button></p>
            <table>
            <thead><tr><th>Snapshot</th><th>Taken</th><th>State</th><th></th></tr></thead>
            <tbody id="snaps"></tbody>
            </table>
            <p id="snapsaid"></p>
            <p id="last"></p>
            </section>
            <section class="card">
            <h2>Fresh network and init file</h2>
            <p id="initstate"></p>
            <p><button id="fresh">Reset to fresh</button><a href="/api/init" download>Export init file</a></p>
            <p><input id="initfile" type="file" accept=".json,application/json"><button id="load">Load init file</button></p>
            <p id="initsaid"></p>
            </section>
            <section class="card">
            <h2>Pages</h2>
            <ul id="pages"></ul>
            </section>
            <section class="card" id="logcard" hidden>
            <h2 id="logtitle"></h2>
            <pre id="log"></pre>
            </section>
            <script>
            let logOf = null;
            let logKind = 'apps';
            let acting = null;
            function cell(row, text, cls) {
              const td = row.insertCell();
              if (cls) {
                const chip = document.createElement('span');
                chip.className = 'chip ' + cls;
                chip.textContent = text;
                td.appendChild(chip);
              } else {
                td.textContent = text;
              }
              return td;
            }
            function button(td, text, run, off) {
              const b = document.createElement('button');
              b.textContent = text;
              b.onclick = run;
              b.disabled = !!off;
              td.appendChild(b);
            }
            async function act(name, verb) {
              document.getElementById('said').textContent = verb + ' ' + name + ' ...';
              acting = name;
              draw();
              try {
                const res = await fetch('/api/apps/' + encodeURIComponent(name) + '/' + verb, { method: 'POST' });
                const body = await res.json();
                document.getElementById('said').textContent = body.result || body.error;
              } finally {
                acting = null;
              }
              draw();
            }
            async function snap(name, verb) {
              if (!name) return;
              if (verb === 'restore' && !confirm('Reset to the snapshot ' + name
                  + '? The apps and the network stop and start again, and what the ledger holds now is lost.')) return;
              if (verb === 'save' && !confirm('Take the snapshot ' + name
                  + '? The apps and the network stop and start again.')) return;
              if (verb === 'delete' && !confirm('Delete the snapshot ' + name + '?')) return;
              const res = await fetch('/api/snapshots/' + encodeURIComponent(name) + '/' + verb, { method: 'POST' });
              const body = await res.json();
              document.getElementById('snapsaid').textContent = body.result || body.error;
              draw();
            }
            document.getElementById('snapsave').onclick =
                () => snap(document.getElementById('snapname').value.trim(), 'save');
            document.getElementById('fresh').onclick = async () => {
              if (!confirm('Reset to fresh? The apps and the network stop, the ledger is deleted and a new network'
                  + ' is founded on the same units, DARs and users; what the ledger holds now is lost.')) return;
              const res = await fetch('/api/fresh', { method: 'POST' });
              const body = await res.json();
              document.getElementById('initsaid').textContent = body.result || body.error;
              draw();
            };
            document.getElementById('load').onclick = async () => {
              const file = document.getElementById('initfile').files[0];
              if (!file) return;
              const res = await fetch('/api/init?name=' + encodeURIComponent(file.name),
                  { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: await file.text() });
              const body = await res.json();
              document.getElementById('initsaid').textContent = body.result || body.error;
              draw();
            };
            async function showLog() {
              if (!logOf) return;
              const res = await fetch('/api/' + logKind + '/' + encodeURIComponent(logOf) + '/log?lines=300');
              const pre = document.getElementById('log');
              pre.textContent = await res.text();
              document.getElementById('logcard').hidden = false;
              document.getElementById('logtitle').textContent = 'Log of ' + logOf;
            }
            async function draw() {
              const setup = await (await fetch('/api/setup')).json();
              const busyNow = !!setup.busy;
              document.getElementById('snapsave').disabled = busyNow;
              document.getElementById('fresh').disabled = busyNow;
              document.getElementById('load').disabled = busyNow;
              document.getElementById('initstate').textContent = setup.init
                  ? 'Init file: ' + setup.init : 'No init file loaded into this network';
              document.getElementById('title').textContent = 'LabNet - ' + setup.name;
              document.getElementById('about').textContent = 'Splice ' + setup.splice
                  + ' - participants: ' + setup.participants.join(', ')
                  + (setup.identity ? ' - identity provider: ' + setup.identity.issuer : '');
              const body = document.getElementById('apps');
              body.replaceChildren();
              for (const app of setup.apps) {
                const row = body.insertRow();
                cell(row, app.name);
                cell(row, app.unit || 'standalone');
                cell(row, String(app.port));
                if (!app.running) cell(row, 'stopped', 'off');
                else if (app.healthy) cell(row, 'running, healthy', 'ok');
                else cell(row, 'running, NOT healthy', 'bad');
                const td = row.insertCell();
                const off = busyNow || acting === app.name;
                button(td, 'Start', () => act(app.name, 'start'), off || app.running);
                button(td, 'Stop', () => act(app.name, 'stop'), off || !app.running);
                button(td, 'Restart', () => act(app.name, 'restart'), off || !app.running);
                button(td, 'Log', () => { logKind = 'apps'; logOf = app.name; showLog(); });
              }
              const nodes = document.getElementById('nodes');
              nodes.replaceChildren();
              for (const node of setup.nodes) {
                const row = nodes.insertRow();
                cell(row, node.name);
                cell(row, node.kind);
                cell(row, String(node.port));
                cell(row, node.healthy ? 'ready' : 'NOT ready', node.healthy ? 'ok' : 'bad');
                const td = row.insertCell();
                if (node.log) button(td, 'Log', () => { logKind = 'nodes'; logOf = node.name; showLog(); });
              }
              const busy = document.getElementById('busy');
              busy.hidden = !setup.busy;
              busy.textContent = setup.busy ? setup.busy + ' ...' : '';
              document.getElementById('last').textContent = setup.last || '';
              const snaps = document.getElementById('snaps');
              snaps.replaceChildren();
              for (const s of setup.snapshots) {
                const row = snaps.insertRow();
                cell(row, s.name);
                cell(row, s.created);
                if (s.usable) cell(row, 'fits this setup', 'ok');
                else cell(row, s.why, 'off');
                const td = row.insertCell();
                if (s.usable) button(td, 'Reset to it', () => snap(s.name, 'restore'), busyNow);
                button(td, 'Delete', () => snap(s.name, 'delete'), busyNow);
              }
              const pages = document.getElementById('pages');
              pages.replaceChildren();
              for (const page of setup.pages) {
                const li = document.createElement('li');
                const a = document.createElement('a');
                a.href = page.url;
                a.textContent = page.title;
                li.appendChild(a);
                li.appendChild(document.createTextNode(' - ' + page.url));
                pages.appendChild(li);
              }
              showLog();
            }
            draw();
            setInterval(draw, 3000);
            </script>
            </body>
            </html>
            """;
}
