#!/usr/bin/env bash
# Copyright (c) 2026 bentzn
# SPDX-License-Identifier: Apache-2.0
#
# Author Claude/bentzn
# Generated 2026-12-16T14:05:55Z, the install's settings file 2026-12-16T14:23:52Z
#
# Prints a systemd unit that runs this install's setup as a service, as the
# account that runs this script, from where the install is now. It changes
# nothing: installing the unit is root's, and only when the setup is to run
# as a service.
#
#   bin/unit.sh [name] > labnet-NAME.service
#
# name   the unit's name after `labnet-`; default the setup's. Two installs
#        of one bundle on one machine need two names.
#
# Where the pages are served and on which ports is in labnet.properties
# beside bin/, which bin/start.sh reads at every start.
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=/dev/null
. "$DIR/bin/bundle.env"
NAME="${1:-$SETUP}"

cat << EOF
# LabNet setup $SETUP, the install at $DIR - printed by $DIR/bin/unit.sh
#
# As root:
#   cp labnet-$NAME.service /etc/systemd/system/labnet-$NAME.service
#   systemctl daemon-reload
#   systemctl enable --now labnet-$NAME.service
[Unit]
Description=LabNet setup $SETUP ($DIR)
After=network.target

[Service]
Type=simple
User=$(id -un)
WorkingDirectory=$DIR
ExecStart=$DIR/bin/start.sh
# THE STOP IS LABNET'S OWN: the signal goes to it alone, and it stops the
# apps, PQS, the network and PostgreSQL in their order.
KillMode=mixed
KillSignal=SIGTERM
TimeoutStopSec=180
SuccessExitStatus=130 143
Restart=no

[Install]
WantedBy=multi-user.target
EOF
