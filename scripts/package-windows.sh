#!/usr/bin/env bash
# Builds a portable Windows app, Morphe.exe with its own Java runtime, and zips it.
set -euo pipefail

project_dir=$(cd "$(dirname "$0")/.." && pwd)

case $(uname -s) in
    MINGW*|MSYS*|CYGWIN*) ;;
    *) echo "Error: Windows packaging is only supported on Windows (run it in Git Bash)." >&2; exit 1 ;;
esac

if [[ $# -ne 2 ]]; then
    echo "Usage: $0 <version> <all.jar>" >&2
    exit 1
fi
version="$1"
jar="$2"

if [[ ! "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.-]+)?$ || ! -f "$jar" ]]; then
    echo "Error: Expected a valid version (e.g. 2.3.2) and an existing runnable JAR ($jar)." >&2
    exit 1
fi

if [[ ! -f "${JAVA_HOME:-}/bin/jpackage.exe" ]]; then
    echo "Error: Set JAVA_HOME to a JDK 21 or higher." >&2
    exit 1
fi

# The JAR may be relative to the caller. Java only gets relative paths, which Git Bash leaves alone
jar=$(cd "$(dirname "$jar")" && pwd)/$(basename "$jar")
cd "$project_dir"
output_dir="build/windows"
mkdir -p "$output_dir"
staging=$(mktemp -d "$output_dir/staging.XXXXXX")
trap 'rm -rf "$staging"' EXIT
mkdir -p "$staging/input"
cp "$jar" "$staging/input/"

# Morphe.exe opens without a console, so a second launcher serves the command line
echo "win-console=true" > "$staging/cli.properties"

# Keep runtime/bin/java: MorpheLauncher starts a second JVM, see package-macos.sh
"$JAVA_HOME/bin/jpackage" \
    --type app-image \
    --name Morphe \
    --app-version "${version%%-*}" \
    --vendor MorpheApp \
    --description "Morphe Desktop" \
    --icon src/main/resources/morphe_logo.ico \
    --input "$staging/input" \
    --main-jar "$(basename "$jar")" \
    --main-class app.morphe.MorpheLauncherKt \
    --add-launcher "morphe-cli=$staging/cli.properties" \
    --add-modules ALL-MODULE-PATH \
    --jlink-options "--strip-debug --no-man-pages --no-header-files" \
    --java-options "--enable-native-access=ALL-UNNAMED" \
    --dest "$staging/image"

app="$staging/image/Morphe"
test -f "$app/runtime/bin/java.exe"

# Exercise the actual launcher and its bundled runtime before publishing
echo "==> Verifying packaged Windows application launcher..."
MORPHE_DATA_DIR="$staging/test-data" "$app/morphe-cli.exe" --version \
    | grep -F "Morphe Desktop v$version"

# Git Bash has no zip command, the JDK's jar tool writes a plain zip
archive="$output_dir/morphe-desktop-$version-windows-x64.zip"
rm -f "$archive"
"$JAVA_HOME/bin/jar" --create --no-manifest --file "$archive" -C "$staging/image" Morphe

echo ""
echo "==> Packaging successful!"
echo "    Archive: $project_dir/$archive"
