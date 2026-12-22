#!/usr/bin/env bash
# Runs a test class on an installed ART: run.sh <prefix> <class> [args]
# <prefix> is the ____PREFIX of "make install". The script compiles tests/<class>.java against its libcore.
# JAVA_HOME selects a JDK that supports "-source 8". QEMU is a command in front of dalvikvm, for example "qemu-arm -r 3.16.0 -cpu cortex-a15 -L <sysroot>".
# JARS is another installed prefix with the jars, for a <prefix> of another architecture. DALVIK_FLAGS gives flags to dalvikvm. WORK is the folder for build results.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
prefix=$(realpath "$1"); class=$2; shift 2
work=${WORK:-${XDG_CACHE_HOME:-$HOME/.cache}/art-standalone-tests}
jars=${JARS:-$prefix}/lib/java
java=${JAVA_HOME:+$JAVA_HOME/bin/}
mkdir -p "$work/data/dalvik-cache"
cd "$work"
if [ ! -e "$class.jar" ] || [ "$here/$class.java" -nt "$class.jar" ]; then
  rm -rf "classes/$class"; mkdir -p "classes/$class"
  "${java}javac" -nowarn -source 8 -target 8 -bootclasspath "$jars/core-all_classes.jar" -d "classes/$class" "$here/$class.java"
  "${java}java" -jar "$jars/dx.jar" --dex --min-sdk-version=26 --output="$class.jar" "classes/$class"
fi
if [ ! -e server.p12 ]; then
  openssl req -x509 -newkey rsa:2048 -nodes -keyout key.pem -out cert.pem -days 3650 -subj /CN=localhost 2> /dev/null
  openssl pkcs12 -export -inkey key.pem -in cert.pem -out server.p12 -passout pass:password
fi
export PATH=$prefix/bin:$PATH ANDROID_DATA=$work/data
lib=$prefix/lib/art:$prefix/lib/java/dex/art/natives${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}
if [ -n "${QEMU:-}" ]; then
  # The emulated program gets the path from qemu, because the host program must not use ARM libraries.
  exec $QEMU -E LD_LIBRARY_PATH="$lib" "$prefix/bin/dalvikvm" ${DALVIK_FLAGS:-} -cp "$class.jar" "$class" "$@"
fi
LD_LIBRARY_PATH=$lib exec "$prefix/bin/dalvikvm" ${DALVIK_FLAGS:-} -cp "$class.jar" "$class" "$@"
