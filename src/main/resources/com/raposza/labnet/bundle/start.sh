#!/usr/bin/env bash
# Copyright (c) 2026 bentzn
# SPDX-License-Identifier: Apache-2.0
#
# Author Claude/bentzn
# Generated 2026-12-16T14:05:55Z, the install's settings file 2026-12-16T14:23:52Z,
# a temporary directory of its own 2026-12-24T08:32:55Z, the bundle's own jars
# 2026-12-24T08:45:10Z, its own Canton 2026-12-24T08:59:47Z
#
# Starts the setup of this LabNet server bundle, and stays in the foreground
# until Ctrl-C or SIGTERM. Everything it reads and writes is in the directory
# this script's bin/ is in: nothing is installed, and no root is needed.
#
#   bin/start.sh [--fresh] [--once]
#
# WHAT IS THIS INSTALL'S OWN is in labnet.properties, beside bin/: the web
# domain, the address the pages listen on, and the ports. When it is not
# there it is written with the defaults at the start, and the start says
# where. No bundle carries that file, so the same bundle is unpacked several
# times for different purposes, and a newer bundle unpacked over this
# directory leaves it. Two installs with different ports run on one machine
# at the same time.
#
# The setup's secrets are this install's too: SECRETS.txt says where.
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=/dev/null
. "$DIR/bin/bundle.env"

if [ -x "$DIR/java/bin/java" ]; then
    export JAVA_HOME="$DIR/java"
    export PATH="$DIR/java/bin:$PATH"
fi
if ! command -v java > /dev/null 2>&1; then
    echo "no Java: this bundle carries none and none is on the PATH; Java 21 is required" >&2
    exit 2
fi

# THE RAPOSZA HOME, THE SPLICE BUNDLES AND SCRIBE ARE IN THIS DIRECTORY. The
# file is LabNet's own and is written at every start, so the directory can be
# moved; it is not the install's settings file.
mkdir -p "$DIR/run"
SETTINGS="$DIR/run/raposza-settings.properties"
{
    echo "dir.home=$DIR/home"
    echo "dir.splice=$DIR/splice"
    echo "dir.dpm=$DIR/dpm"
    if [ -n "$SCRIBE_JAR" ]; then
        echo "file.pqs=$DIR/scribe/$SCRIBE_JAR"
    fi
} > "$SETTINGS"
export RAPOSZA_CANTON_IMAGE="$DIR/canton-image"

# THE CANTON OF THIS BUNDLE: an older bundle's is still in canton-image/, and
# without a name LabNet takes the highest there.
ARGS=("$DIR/setups/$SETUP.labnet.json" "$DIR/run/setup-$SETUP"
    --install "$DIR/labnet.properties"
    --canton-jar "$DIR/canton-image/$CANTON_JAR")
if [ -n "$OIDC_JAR" ]; then
    ARGS+=(--oidc-jar "$DIR/oidc/$OIDC_JAR")
fi

# POSTGRESQL'S PROGRAMS ARE UNPACKED INTO THE JVM'S TEMPORARY DIRECTORY and run
# from there. In /tmp a server cleans away what is old, also under a running
# server, and the library makes its directory writable to every account. So the
# directory is this install's, and closed to the others.
mkdir -p "$DIR/run/tmp"
chmod 700 "$DIR/run/tmp"

# THE JARS OF THIS BUNDLE AND NO OTHER, in the order it states them: those of an
# older bundle this one was unpacked over are still in lib/.
CLASSPATH_BUNDLE=""
while IFS= read -r JAR; do
    CLASSPATH_BUNDLE="${CLASSPATH_BUNDLE:+$CLASSPATH_BUNDLE:}$DIR/lib/$JAR"
done < "$DIR/bin/classpath.txt"

cd "$DIR"
# LABNET'S OWN HEAP: it serves the pages and starts the rest. The limits of the
# rest are memory.* in labnet.properties.
exec java -Xmx256m "-Djava.io.tmpdir=$DIR/run/tmp" \
    "-Draposza.settings=$SETTINGS" -cp "$CLASSPATH_BUNDLE" \
    com.raposza.labnet.SetupRunner "${ARGS[@]}" "$@"
