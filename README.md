<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-13T17:30:20Z -->
# raposza-labnet

LabNet runs Digital Asset's Splice LocalNet topology natively, without
Docker: one process owns an embedded PostgreSQL, the Canton nodes on the stock
`canton-open-source` jar, the Splice nodes from the Splice bundle, and the
bundle's web UIs, served in process. The participants are the bundle's three -
the SV, the app provider and the app user - or a list of up to 23.

It is for a workstation, or for a demo server on a private network. It is
insecure by design and must never face the Internet: `SECURITY.md`.

## Use

```xml
<dependency>
    <groupId>com.raposza</groupId>
    <artifactId>raposza-labnet</artifactId>
    <version>0.4.0</version>
</dependency>
```

Java 21, on Linux or Windows, amd64. LabNet downloads nothing: a Splice
bundle goes under `~/.splice/<version>/splice-node` (or the directory
`dir.splice` names in `~/.raposza/settings.properties`), and a
`canton-open-source-<version>.jar` in `~/.raposza/canton-image` (or the
directory `RAPOSZA_CANTON_IMAGE` names).

From the command line, with the jar and its dependencies on the classpath:

```
java com.raposza.labnet.LocalNetRunner <splice-version|bundle-path> [rundir] [--fresh] [--once] [--no-ui] [--canton-jar <path>] [--web-domain <domain>] [--web-bind <address>]
```

The stack stays up until Ctrl-C unless `--once` is given. On a server in a
private network, `--web-domain demo.corp.local --web-bind 0.0.0.0` serves the
pages as `app-user.wallet.demo.corp.local` and its siblings on every
interface; a wildcard DNS record `*.demo.corp.local` takes the browsers there.

A program embeds it through `LocalNetRunner.of(...)`, `useWebHosting`, then
`start()` and `stop()`.

## Build

`./test.sh` builds the jar with its sources and javadoc jars, runs SpotBugs
and the tests. It needs JDK 21 and Maven; releases are built with Maven
3.9.16. The tests are unit tests: none starts a stack.

## Security

`SECURITY.md` says what LabNet does, what it exposes, and how to report a
vulnerability.

## Licence

Apache License 2.0 - `LICENSE`.
