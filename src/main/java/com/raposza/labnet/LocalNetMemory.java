// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * WHAT THE STACK MAY TAKE OF THE MACHINE'S MEMORY - ticket labnet-24: a heap
 * limit per JVM and the size of a node's database pool.
 *
 * WITHOUT A LIMIT A JVM TAKES A QUARTER OF THE MACHINE'S MEMORY, whatever it
 * needs, so the same setup took more on a larger machine. Canton runs every
 * participant in one JVM and Splice every validator app in another, so the two
 * defaults grow with the number of participants. A heap limit is stated
 * absolutely and in MiB.
 *
 * WHAT A HEAP LIMIT DOES NOT REACH is what a JVM holds beside its heap: its
 * classes, which nothing makes smaller, and its threads, the network's buffers
 * and the C library's pools, which follow the number of PROCESSORS. On 64 of
 * them Canton held 2.3 GiB beside a heap of 2 GiB after ten minutes of load,
 * and more each minute. So both JVMs are told of {@link #N_PROCESSOR} at the
 * most, the number Splice's own charts give Canton, and the C library of
 * {@link #N_ARENA} pools: 0.5 GiB, and level. The figures are then the same on
 * every machine with as many processors or more.
 *
 * EVERY NODE OPENS A POOL OF ITS OWN, and the Splice bundle asks for 32
 * connections in each, of which a workstation's ledger uses a few. Each one is
 * a PostgreSQL process. The bundle's key is `_storage.parameters.max-connections`,
 * in `conf/canton/app.conf` and `conf/splice/app.conf`, read off Splice
 * 0.11.0; a participant's Ledger API has connections beside it. The server's
 * own ceiling follows the pools, {@link #nConnectionMax}: at the bundle's 32 a
 * network of nine participants asked for more than the 1000 it was started
 * with and did not come up, measured 2026-12-23.
 *
 * THE DEFAULTS ARE TAKEN FROM A LOADED NETWORK, Splice 0.11.0 with Canton 3.8.1,
 * 2026-12-23. After a full collection Canton held 578 MiB with four
 * participants and 1117 with nine, Splice 175 and 186, a PQS 93, Raposza OIDC
 * 16. At 1280 MiB with four participants Canton's heap was full before the
 * network was up, at 2048 it was not. The defaults stand well above that: the
 * load was light and lasted minutes, a ledger in use holds more, and Canton
 * ends when its heap is full.
 *
 * Each value is {@link #N_AUTO} for LabNet's own default, or 0 for no limit of
 * LabNet's: the JVM's own, the machine's processors, and the bundle's own pool.
 *
 * Author Claude/bentzn
 * Generated 2026-12-23T10:31:30Z, the ceiling and the measured defaults
 * 2026-12-23T11:08:48Z, the processors 2026-12-23T12:47:33Z, the room above
 * the measured 2026-12-23T13:51:32Z
 *
 * @param nHeapCantonMb Canton's heap limit in MiB
 * @param nHeapSpliceMb Splice's heap limit in MiB
 * @param nHeapPqsMb the heap limit of each unit's PQS in MiB
 * @param nHeapOidcMb Raposza OIDC's heap limit in MiB
 * @param cntConnection the connections in the pool of each node
 * @param cntProcessor the processors Canton, Splice, PQS and Raposza OIDC are
 *        told of at the most
 */
public record LocalNetMemory(int nHeapCantonMb, int nHeapSpliceMb, int nHeapPqsMb,
        int nHeapOidcMb, int cntConnection, int cntProcessor) {

    /** LabNet's own default. */
    public static final int N_AUTO = -1;

    /** No limit of LabNet's. */
    public static final int N_NONE = 0;

    /** The smallest heap limit taken, in MiB: less starts none of them. */
    public static final int N_HEAP_MIN_MB = 64;

    /** The smallest pool taken: Canton splits it between reads and writes. */
    public static final int N_CONNECTION_MIN = 4;

    /** Canton's default: this, and {@link #N_HEAP_CANTON_ROLE_MB} per participant. */
    static final int N_HEAP_CANTON_BASE_MB = 2048;

    static final int N_HEAP_CANTON_ROLE_MB = 256;

    /** Splice's default: this, and {@link #N_HEAP_SPLICE_ROLE_MB} per participant. */
    static final int N_HEAP_SPLICE_BASE_MB = 1024;

    static final int N_HEAP_SPLICE_ROLE_MB = 64;

    static final int N_HEAP_PQS_MB = 512;

    static final int N_HEAP_OIDC_MB = 128;

    static final int N_CONNECTION = 8;

    /** What Splice's own charts tell Canton of. */
    static final int N_PROCESSOR = 12;

    /** The C library's pools; its own default is eight per processor. */
    static final int N_ARENA = 4;

    /** glibc's variable; nothing reads it on Windows. */
    static final String STR_ENV_ARENA = "MALLOC_ARENA_MAX";

    private static final String STR_OPT_PROCESSOR = "-XX:ActiveProcessorCount=";

    /** What the Splice bundle's configuration states, for a pool of its own. */
    private static final int N_CONNECTION_BUNDLE = 32;

    /** What a participant's Ledger API opens beside its pool and half of it. */
    private static final int N_CONNECTION_LEDGER = 24;

    /** What a unit's PQS and its readers open. */
    private static final int N_CONNECTION_PQS = 24;

    /** The pools that are no participant's: two sequencers, each with two, two
     *  mediators, scan and the SV app. */
    private static final int N_POOL_SHARED = 8;

    /** What is left for a setup's apps and for a person who looks. */
    private static final int N_CONNECTION_SPARE = 100;

    /** The ceiling is never below the bundle's own. */
    static final int N_CONNECTION_MAX_LEAST = 1000;

    /** The pool of every node that substitutes `_storage`, in either namespace. */
    static final String STR_KEY_POOL = "_storage.parameters.max-connections";

    private static final String STR_OPT_HEAP = "-Xmx";

    private static final String STR_OPT_RAM = "-XX:MaxRAM";

    private static final String STR_OPT_HEAP_LONG = "-XX:MaxHeapSize";

    /**
     * A CANTON OUT OF HEAP ENDS, as Splice's own launcher has it: the runner
     * sees a process that ended, and not one that hangs.
     */
    private static final String STR_OPT_EXIT = "-XX:+ExitOnOutOfMemoryError";


    public LocalNetMemory {
        requireHeap(nHeapCantonMb, "Canton's heap");
        requireHeap(nHeapSpliceMb, "Splice's heap");
        requireHeap(nHeapPqsMb, "PQS's heap");
        requireHeap(nHeapOidcMb, "Raposza OIDC's heap");
        if (cntConnection < N_AUTO || cntConnection > N_NONE && cntConnection < N_CONNECTION_MIN)
            throw new IllegalArgumentException("a node's pool is at least " + N_CONNECTION_MIN
                    + " connections, or 0 for the Splice bundle's own, not " + cntConnection);
        if (cntProcessor < N_AUTO)
            throw new IllegalArgumentException("the processors are a number, or 0 for the"
                    + " machine's own, not " + cntProcessor);
    }


    private static void requireHeap(int nMb, String strWhat) {
        if (nMb < N_AUTO || nMb > N_NONE && nMb < N_HEAP_MIN_MB)
            throw new IllegalArgumentException(strWhat + " is at least " + N_HEAP_MIN_MB
                    + " MiB, or 0 for no limit, not " + nMb);
    }


    /**
     * @return LabNet's own default for each
     */
    public static LocalNetMemory ofDefaults() {
        return new LocalNetMemory(N_AUTO, N_AUTO, N_AUTO, N_AUTO, N_AUTO, N_AUTO);
    }


    /**
     * @return no limit of LabNet's: each JVM's own, and the bundle's pools
     */
    public static LocalNetMemory ofUnlimited() {
        return new LocalNetMemory(N_NONE, N_NONE, N_NONE, N_NONE, N_NONE, N_NONE);
    }


    /**
     * @param strNamespace canton or splice
     * @param cntRole how many participants the stack runs, the SV included
     * @return that namespace's heap limit in MiB, or 0 for none
     */
    public int nHeapMb(String strNamespace, int cntRole) {
        if (LocalNetRunner.STR_NS_CANTON.equals(strNamespace))
            return nHeapCantonMb != N_AUTO ? nHeapCantonMb
                    : N_HEAP_CANTON_BASE_MB + cntRole * N_HEAP_CANTON_ROLE_MB;
        return nHeapSpliceMb != N_AUTO ? nHeapSpliceMb
                : N_HEAP_SPLICE_BASE_MB + cntRole * N_HEAP_SPLICE_ROLE_MB;
    }


    /**
     * @return the heap limit of each unit's PQS in MiB, or 0 for none
     */
    public int nHeapPqs() {
        return nHeapPqsMb != N_AUTO ? nHeapPqsMb : N_HEAP_PQS_MB;
    }


    /**
     * @return Raposza OIDC's heap limit in MiB, or 0 for none
     */
    public int nHeapOidc() {
        return nHeapOidcMb != N_AUTO ? nHeapOidcMb : N_HEAP_OIDC_MB;
    }


    /**
     * @return the connections in each node's pool, or 0 for the bundle's own
     */
    public int cntPool() {
        return cntConnection != N_AUTO ? cntConnection : N_CONNECTION;
    }


    /**
     * @return the processors each JVM is told of, or 0 when the machine has no
     *         more than that, or no limit is asked for
     */
    public int nProcessor() {
        return nProcessor(Runtime.getRuntime().availableProcessors());
    }


    int nProcessor(int cntMachine) {
        int nLimit = cntProcessor != N_AUTO ? cntProcessor : N_PROCESSOR;
        return nLimit < cntMachine ? nLimit : N_NONE;
    }


    /**
     * THE C LIBRARY'S POOLS, for Canton and Splice. One that is already stated
     * is the operator's.
     *
     * @param mapEnv the environment a JVM is started with
     */
    public void putEnv(Map<String, String> mapEnv) {
        if (cntProcessor != N_NONE)
            mapEnv.putIfAbsent(STR_ENV_ARENA, String.valueOf(N_ARENA));
    }


    /**
     * @param strExisting what `JAVA_TOOL_OPTIONS` carries, or null
     * @return the same with the processors, unless it states them already
     */
    public String strToolOptions(String strExisting) {
        return strWithProcessors(strExisting == null ? "" : strExisting.trim(), nProcessor());
    }


    private static String strWithProcessors(String strHere, int nProcessor) {
        if (nProcessor == N_NONE || strHere.contains(STR_OPT_PROCESSOR))
            return strHere;
        return strJoin(strHere, STR_OPT_PROCESSOR + nProcessor);
    }


    private static String strJoin(String strHere, String strAdd) {
        return strHere.isEmpty() ? strAdd : strHere + " " + strAdd;
    }


    /**
     * WHAT POSTGRESQL IS STARTED WITH as `max_connections`. It cannot be raised
     * once the server is up, and a node that is refused a connection takes the
     * start down with it.
     *
     * @param cntRole how many participants the stack runs, the SV included
     * @return the ceiling, above what the pools of that many open
     */
    public int nConnectionMax(int cntRole) {
        int nPool = cntPool() == N_NONE ? N_CONNECTION_BUNDLE : cntPool();
        int nRole = nPool + nPool / 2 + N_CONNECTION_LEDGER + nPool + N_CONNECTION_PQS;
        return Math.max(N_CONNECTION_MAX_LEAST,
                cntRole * nRole + N_POOL_SHARED * nPool + N_CONNECTION_SPARE);
    }


    /**
     * THE LIMIT REACHES BOTH JVMS THROUGH `JAVA_TOOL_OPTIONS`: on Linux the
     * bundle's script starts Splice and takes no option of its own. A limit
     * that is already stated there is the operator's and is left as it is.
     *
     * @param strExisting what the variable carries, or null
     * @param strNamespace canton or splice
     * @param cntRole how many participants the stack runs
     * @return the value to start that namespace with
     */
    public String strToolOptions(String strExisting, String strNamespace, int cntRole) {
        return strToolOptions(strExisting, strNamespace, cntRole, nProcessor());
    }


    String strToolOptions(String strExisting, String strNamespace, int cntRole,
            int nProcessor) {
        String strHere = strWithProcessors(strExisting == null ? "" : strExisting.trim(),
                nProcessor);
        int nMb = nHeapMb(strNamespace, cntRole);
        if (nMb == N_NONE || strHere.contains(STR_OPT_HEAP) || strHere.contains(STR_OPT_RAM)
                || strHere.contains(STR_OPT_HEAP_LONG))
            return strHere;
        String strAdd = STR_OPT_HEAP + nMb + "m";
        if (LocalNetRunner.STR_NS_CANTON.equals(strNamespace))
            strAdd = strAdd + " " + STR_OPT_EXIT;
        return strJoin(strHere, strAdd);
    }


    /**
     * @return the -C key and value that size the pools of either namespace;
     *         empty for the bundle's own
     */
    public Map<String, String> mapOverride() {
        Map<String, String> mapOut = new LinkedHashMap<>();
        if (cntPool() != N_NONE)
            mapOut.put(STR_KEY_POOL, String.valueOf(cntPool()));
        return mapOut;
    }


    /**
     * @param cntRole how many participants the stack runs
     * @return one line that says what is in force
     */
    public String strSummary(int cntRole) {
        return "Memory: Canton " + strHeap(nHeapMb(LocalNetRunner.STR_NS_CANTON, cntRole))
                + ", Splice " + strHeap(nHeapMb(LocalNetRunner.STR_NS_SPLICE, cntRole))
                + ", connections per node "
                + (cntPool() == N_NONE ? "as the bundle states" : String.valueOf(cntPool()))
                + ", processors "
                + (nProcessor() == N_NONE ? "all" : String.valueOf(nProcessor()));
    }


    private static String strHeap(int nMb) {
        return nMb == N_NONE ? "no heap limit" : "heap " + nMb + " MiB";
    }
}
