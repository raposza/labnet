// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * An init file loaded into a running setup, and a running setup's parties and
 * users written out as one - {@link SetupInit}.
 *
 * INTO A FRESH LABNET ONLY - his decision 15 of `labnet-app-platform.md`.
 * What this checks is what it can: no init file was loaded into this
 * cluster before ({@link SetupInit#STR_FILE_LOADED}, written when a load
 * begins, so a load that failed half-way is not tried again over itself),
 * and no unit hosts a party of a hint the file allocates. What the apps did
 * on the ledger since the founding is not looked for.
 *
 * THE ORDER: every unit's participant joined, the hints checked, the marker
 * written, the parties allocated, the users created with their rights and
 * registered at the identity provider, then the steps in file order. A
 * failure stops the load where it is; the cluster is then reset to fresh
 * before a second try.
 *
 * WRITTEN OUT ({@link #strExport}): per unit, its users with their rights,
 * and the parties its participant hosts that those users act or read as, as
 * an init file without steps. Left out: the users the description file
 * makes and their parties, which the file names as `unit/user`; every user
 * with an admin right or a right over any party, and the parties those act
 * or read as; a user whose primary party is one of those - Splice's own; a
 * party no user written out reaches. MEASURED on his run of 2026-12-17
 * 08:00 (supp s6xpt4k2, Pontes setup, Splice 0.11.0, Canton 3.8.1): every
 * unit hosts a party `participant::<namespace>` and has a user named as the
 * unit, both Splice's; writing every hosted party out refused the export on
 * the second unit. A contract is not written out: a running ledger's
 * contracts are not steps.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:43:39Z
 */
public final class SetupInitLoader {

    /** How long a unit's participant gets to connect to the synchronizer. */
    private static final Duration TIMEOUT_JOIN = Duration.ofMinutes(3);

    /** What the marker records of the load. */
    static final String STR_KEY_SOURCE = "source";

    static final String STR_KEY_STATE = "state";

    static final String STR_KEY_STARTED = "started";

    static final String STR_KEY_ENDED = "ended";

    static final String STR_STATE_LOADING = "loading";

    static final String STR_STATE_LOADED = "loaded";

    static final String STR_STATE_FAILED = "failed";

    /** The rights that make a user an admin, or let it act or read as anyone. */
    private static final Set<String> SET_RIGHT_ADMIN = Set.of("ParticipantAdmin",
            "IdentityProviderAdmin", "CanActAsAnyParty", "CanReadAsAnyParty",
            "CanExecuteAsAnyParty");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SetupDescription setup;
    private final ToIntFunction<String> fnPortJson;
    private final Consumer<String> sinkLine;


    /**
     * @param setup the setup that runs
     * @param fnPortJson a unit's name to its participant's JSON Ledger API port
     * @param sinkLine where a line per party, user and step goes
     */
    public SetupInitLoader(SetupDescription setup, ToIntFunction<String> fnPortJson,
            Consumer<String> sinkLine) {
        this.setup = setup;
        this.fnPortJson = fnPortJson;
        this.sinkLine = sinkLine;
    }


    /**
     * @param fileMarker the marker in the cluster's directory
     * @return what it records, one line; null when there is none
     */
    public static String strMarker(Path fileMarker) {
        if (!Files.isRegularFile(fileMarker))
            return null;
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(fileMarker)) {
            props.load(in);
        }
        catch (IOException ex) {
            return "an init file was loaded; its record cannot be read: " + ex.getMessage();
        }
        return props.getProperty(STR_KEY_SOURCE, "an init file") + " "
                + props.getProperty(STR_KEY_STATE, "") + " "
                + props.getProperty(STR_KEY_ENDED, props.getProperty(STR_KEY_STARTED, ""));
    }


    /**
     * Loads the file. Blocks until the last step is done.
     *
     * @param init the file, checked against the setup
     * @param identity the identity provider, or null when the setup runs none
     * @param fileMarker the marker in the cluster's directory
     * @param strSource what the file is called, for the marker and the lines
     * @return what was loaded, one line
     * @throws IOException when the marker is there, a participant refuses or
     *         a step's result is not what the file names
     * @throws InterruptedException when interrupted
     */
    public String load(SetupInit init, SetupIdentity identity, Path fileMarker,
            String strSource) throws IOException, InterruptedException {
        if (Files.exists(fileMarker))
            throw new IOException("an init file was loaded into this network already ("
                    + strMarker(fileMarker) + "); reset to fresh first");
        Map<String, SetupLedger> mapLedger = new LinkedHashMap<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            SetupLedger ledger = SetupLedger.ofBundle(fnPortJson.applyAsInt(unit.strName()));
            ledger.awaitJoined(TIMEOUT_JOIN);
            mapLedger.put(unit.strName(), ledger);
        }
        // EVERY HINT BEFORE ANYTHING IS WRITTEN.
        Map<String, List<String>> mapLocal = new LinkedHashMap<>();
        for (SetupInit.Party party : init.lstParty()) {
            List<String> lstLocal = mapLocal.get(party.strUnit());
            if (lstLocal == null) {
                lstLocal = mapLedger.get(party.strUnit()).lstPartyLocal();
                mapLocal.put(party.strUnit(), lstLocal);
            }
            for (String strParty : lstLocal) {
                if (strParty.startsWith(party.strHint() + "::"))
                    throw new IOException(party.strUnit() + " hosts the party " + strParty
                            + " already; an init file loads into a fresh LabNet only: reset to"
                            + " fresh first, or take " + party.strHint() + " out of the file");
            }
        }

        Properties props = new Properties();
        props.setProperty(STR_KEY_SOURCE, strSource);
        props.setProperty(STR_KEY_STATE, STR_STATE_LOADING);
        props.setProperty(STR_KEY_STARTED, strNow());
        writeMarker(fileMarker, props);
        try {
            String strOut = strLoad(init, identity, mapLedger);
            props.setProperty(STR_KEY_STATE, STR_STATE_LOADED);
            props.setProperty(STR_KEY_ENDED, strNow());
            writeMarker(fileMarker, props);
            return strOut;
        }
        catch (IOException | InterruptedException | RuntimeException ex) {
            props.setProperty(STR_KEY_STATE, STR_STATE_FAILED);
            props.setProperty(STR_KEY_ENDED, strNow());
            writeMarker(fileMarker, props);
            throw ex;
        }
    }


    private String strLoad(SetupInit init, SetupIdentity identity,
            Map<String, SetupLedger> mapLedger) throws IOException, InterruptedException {
        Map<String, String> mapParty = new LinkedHashMap<>();
        for (SetupInit.Party party : init.lstParty()) {
            String strParty = mapLedger.get(party.strUnit()).strAllocateParty(party.strHint());
            mapParty.put(party.strHint(), strParty);
            sinkLine.accept("  party  " + party.strUnit() + "  " + party.strHint()
                    + "  allocated, " + strParty);
        }
        // THE DESCRIPTION'S USERS' PARTIES, as `unit/user`.
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            for (String strUser : unit.lstUser()) {
                String strParty = mapLedger.get(unit.strName()).strPartyOf(strUser);
                if (strParty != null)
                    mapParty.put(unit.strName() + SetupInit.CH_UNIT + strUser, strParty);
            }
        }
        for (SetupInit.User user : init.lstUser()) {
            mapLedger.get(user.strUnit()).createUser(user.strId(),
                    strParty(mapParty, user.strParty()), lstParty(mapParty, user.lstActAs()),
                    lstParty(mapParty, user.lstReadAs()));
            sinkLine.accept("  user   " + user.strUnit() + "  " + user.strId()
                    + "  on the ledger: created, party " + mapParty.get(user.strParty()));
            if (identity != null) {
                identity.putUser(user.strId());
                sinkLine.accept("  user   " + user.strUnit() + "  " + user.strId()
                        + "  at Raposza OIDC: registered, password " + SetupIdentity.STR_PASSWORD);
            }
        }

        Map<String, String> mapContract = new LinkedHashMap<>();
        Map<String, String> mapTemplate = new LinkedHashMap<>();
        for (SetupInit.Step step : init.lstStep()) {
            String strWhere = "steps[" + step.nIndex() + "]";
            int nPort = fnPortJson.applyAsInt(step.strUnit());
            List<String> lstActAs;
            if (step.lstActAs().isEmpty()) {
                String strPrimary = mapLedger.get(step.strUnit()).strPartyOf(step.strUser());
                if (strPrimary == null)
                    throw new IOException(strWhere + ": the user " + step.strUser() + " of "
                            + step.strUnit() + " has no primary party");
                lstActAs = List.of(strPrimary);
            }
            else {
                lstActAs = lstParty(mapParty, step.lstActAs());
            }
            JsonNode nodeArgs;
            try {
                nodeArgs = SetupInit.nodeResolved(step.nodeArgs(), mapParty, mapContract);
            }
            catch (IllegalArgumentException ex) {
                throw new IOException(strWhere + ": " + ex.getMessage(), ex);
            }
            JsonNode nodeCommand;
            if (step.isCreate()) {
                nodeCommand = SetupLedger.nodeCreate(step.strCreate(), nodeArgs);
            }
            else {
                String strTemplate = step.strTemplate() != null ? step.strTemplate()
                        : mapTemplate.get(step.strExercise());
                nodeCommand = SetupLedger.nodeExercise(strTemplate,
                        mapContract.get(step.strExercise()), step.strChoice(), nodeArgs);
            }
            List<SetupLedger.Created> lstCreated = SetupLedger.ofBundleAs(nPort,
                    step.strUser()).lstSubmit(step.strUser(), lstActAs, nodeCommand);
            Map<String, String> mapWanted = new LinkedHashMap<>(step.mapCreated());
            if (step.isCreate() && step.strLabel() != null)
                mapWanted.put(step.strLabel(), SetupInit.strEntityOf(step.strCreate()));
            for (Map.Entry<String, String> entry : mapWanted.entrySet()) {
                SetupLedger.Created created = createdOf(lstCreated, entry.getValue());
                if (created == null)
                    throw new IOException(strWhere + ": the transaction created no "
                            + entry.getValue() + " for the label " + entry.getKey()
                            + "; it created " + lstCreated.size() + " contract(s)");
                mapContract.put(entry.getKey(), created.strContractId());
                mapTemplate.put(entry.getKey(), created.strTemplateId());
            }
            sinkLine.accept("  step   " + step.nIndex() + "  " + step.strUnit() + "  "
                    + step.strUser() + "  " + (step.isCreate() ? "create " + step.strCreate()
                            : "exercise " + step.strChoice() + " on " + step.strExercise())
                    + "  done, " + lstCreated.size() + " created"
                    + (mapWanted.isEmpty() ? "" : ", labelled " + String.join(", ",
                            mapWanted.keySet())));
        }
        return init.lstParty().size() + " parties, " + init.lstUser().size() + " users and "
                + init.lstStep().size() + " steps loaded";
    }


    /**
     * @param lstCreated what a transaction created
     * @param strEntity `Module:Entity`
     * @return the first of that template, or null
     */
    static SetupLedger.Created createdOf(List<SetupLedger.Created> lstCreated,
            String strEntity) {
        for (SetupLedger.Created created : lstCreated) {
            if (SetupInit.strEntityOf(created.strTemplateId()).equals(strEntity))
                return created;
        }
        return null;
    }


    /**
     * The running setup's parties and users as an init file without steps -
     * the class comment.
     *
     * @return the file's text
     * @throws IOException when a participant refuses, or two units host a
     *         party of one hint
     * @throws InterruptedException when interrupted
     */
    public String strExport() throws IOException, InterruptedException {
        ObjectNode nodeRoot = MAPPER.createObjectNode();
        nodeRoot.put("format", SetupInit.N_FORMAT);
        ArrayNode nodeParties = nodeRoot.putArray("parties");
        ArrayNode nodeUsers = nodeRoot.putArray("users");
        nodeRoot.putArray("steps");
        Set<String> setHint = new LinkedHashSet<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            SetupLedger ledger = SetupLedger.ofBundle(fnPortJson.applyAsInt(unit.strName()));
            // A PARTY'S ID TO HOW THE FILE NAMES IT.
            Map<String, String> mapRef = new LinkedHashMap<>();
            for (String strUser : unit.lstUser()) {
                String strParty = ledger.strPartyOf(strUser);
                if (strParty != null)
                    mapRef.put(strParty, unit.strName() + SetupInit.CH_UNIT + strUser);
            }
            Set<String> setUserMade = SetupInit.setUserMade(unit);
            Set<String> setPartySkip = new LinkedHashSet<>();
            List<JsonNode> lstUserKept = new ArrayList<>();
            Map<String, List<JsonNode>> mapRight = new LinkedHashMap<>();
            for (JsonNode nodeUser : ledger.lstUserAll()) {
                String strId = nodeUser.path("id").asText("");
                List<JsonNode> lstRight = ledger.lstRight(strId);
                boolean flagSkip = setUserMade.contains(strId)
                        || LocalNetToken.STR_SUBJECT_LEDGER.equals(strId);
                for (JsonNode nodeRight : lstRight) {
                    if (SET_RIGHT_ADMIN.contains(strKindOf(nodeRight)))
                        flagSkip = true;
                }
                if (flagSkip) {
                    String strPrimary = nodeUser.path("primaryParty").asText("");
                    if (!strPrimary.isEmpty())
                        setPartySkip.add(strPrimary);
                    for (JsonNode nodeRight : lstRight) {
                        String strParty = strPartyOfRight(nodeRight);
                        if (strParty != null)
                            setPartySkip.add(strParty);
                    }
                    continue;
                }
                lstUserKept.add(nodeUser);
                mapRight.put(strId, lstRight);
            }
            Set<String> setReach = new LinkedHashSet<>();
            for (JsonNode nodeUser : lstUserKept) {
                String strPrimary = nodeUser.path("primaryParty").asText("");
                if (strPrimary.isEmpty() || setPartySkip.contains(strPrimary))
                    continue;
                setReach.add(strPrimary);
                for (JsonNode nodeRight : mapRight.get(nodeUser.path("id").asText(""))) {
                    String strParty = strPartyOfRight(nodeRight);
                    if (strParty != null)
                        setReach.add(strParty);
                }
            }
            for (String strParty : lstPartyExported(ledger.lstPartyLocal(), setReach,
                    setPartySkip, mapRef.keySet())) {
                int idxSep = strParty.indexOf("::");
                String strHint = idxSep < 0 ? strParty : strParty.substring(0, idxSep);
                if (!setHint.add(strHint))
                    throw new IOException("two units host a party of the hint " + strHint
                            + "; an init file names a party by its hint, once");
                mapRef.put(strParty, strHint);
                nodeParties.addObject().put("unit", unit.strName()).put("hint", strHint);
            }
            for (JsonNode nodeUser : lstUserKept) {
                String strId = nodeUser.path("id").asText("");
                String strPrimary = mapRef.get(nodeUser.path("primaryParty").asText(""));
                if (strPrimary == null) {
                    sinkLine.accept("  export " + unit.strName() + "  " + strId
                            + "  left out: its primary party is not one the file names");
                    continue;
                }
                ObjectNode nodeOut = nodeUsers.addObject();
                nodeOut.put("unit", unit.strName());
                nodeOut.put("id", strId);
                nodeOut.put("party", strPrimary);
                ArrayNode nodeActAs = nodeOut.putArray("actAs");
                ArrayNode nodeReadAs = nodeOut.putArray("readAs");
                for (JsonNode nodeRight : mapRight.get(strId)) {
                    String strRef = mapRef.get(strPartyOfRight(nodeRight));
                    if (strRef == null)
                        continue;
                    if (SetupLedger.STR_RIGHT_ACT.equals(strKindOf(nodeRight)))
                        nodeActAs.add(strRef);
                    else if (SetupLedger.STR_RIGHT_READ.equals(strKindOf(nodeRight)))
                        nodeReadAs.add(strRef);
                }
            }
        }
        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(nodeRoot);
    }


    /**
     * @param lstLocal the parties a participant hosts, in its order
     * @param setReach the parties the users written out act or read as
     * @param setSkip Splice's: what its users act or read as
     * @param setNamed the parties the file names as `unit/user`
     * @return the parties written out, in the participant's order
     */
    static List<String> lstPartyExported(List<String> lstLocal, Set<String> setReach,
            Set<String> setSkip, Set<String> setNamed) {
        List<String> lstOut = new ArrayList<>();
        for (String strParty : lstLocal) {
            if (setReach.contains(strParty) && !setSkip.contains(strParty)
                    && !setNamed.contains(strParty))
                lstOut.add(strParty);
        }
        return lstOut;
    }


    /**
     * @param nodeRight `{"kind": {"CanActAs": {...}}}`
     * @return the kind's name, or "" for none
     */
    static String strKindOf(JsonNode nodeRight) {
        Iterator<String> iter = nodeRight.path("kind").fieldNames();
        return iter.hasNext() ? iter.next() : "";
    }


    /**
     * @param nodeRight a right
     * @return the party it is over, or null for a right over none
     */
    static String strPartyOfRight(JsonNode nodeRight) {
        String strKind = strKindOf(nodeRight);
        if (strKind.isEmpty())
            return null;
        String strParty = nodeRight.path("kind").path(strKind).path("value").path("party")
                .asText("");
        return strParty.isEmpty() ? null : strParty;
    }


    private static String strParty(Map<String, String> mapParty, String strRef)
            throws IOException {
        String strParty = mapParty.get(strRef);
        if (strParty == null)
            throw new IOException("no party " + strRef + " on the ledger");
        return strParty;
    }


    private static List<String> lstParty(Map<String, String> mapParty, List<String> lstRef)
            throws IOException {
        List<String> lstOut = new ArrayList<>();
        for (String strRef : lstRef) {
            lstOut.add(strParty(mapParty, strRef));
        }
        return lstOut;
    }


    private static void writeMarker(Path fileMarker, Properties props) throws IOException {
        try (OutputStream out = Files.newOutputStream(fileMarker)) {
            props.store(out, "labnet init file");
        }
    }


    private static String strNow() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
    }
}
