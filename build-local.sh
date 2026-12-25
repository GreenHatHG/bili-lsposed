#!/bin/sh
set -eu
export GRADLE_USER_HOME=/tmp/bili-lsposed-gradle
export GRADLE_OPTS="-Duser.home=/tmp/bili-lsposed-home ${GRADLE_OPTS:-}"
mkdir -p /tmp/bili-lsposed-home
exec gradle "$@"
