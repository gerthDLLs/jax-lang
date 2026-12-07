#!/bin/bash
set -euo pipefail

VERSION="${1:-2.0.0}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/.release"
DIST="$ROOT/dist"
SRC="$ROOT/src"
UPGRADE_GUID="${JAX_UPGRADE_GUID:-20F183C8-3027-4775-A44F-1B0CAE66761B}"
COMPONENT_GUID="${JAX_COMPONENT_GUID:-46080473-5AFC-4C37-9676-BFD58C78853}"

command -v javac >/dev/null || { echo "javac nao encontrado"; exit 1; }
command -v jar  >/dev/null || { echo "jar nao encontrado"; exit 1; }
command -v dpkg-deb >/dev/null || { echo "dpkg-deb nao encontrado"; exit 1; }
command -v zstd >/dev/null || { echo "zstd nao encontrado"; exit 1; }
command -v wixl >/dev/null || { echo "wixl nao encontrado (apt install wixl)"; exit 1; }

rm -rf "$WORK" "$DIST"
mkdir -p "$WORK/classes" "$WORK/meta" "$DIST"

find "$SRC" -name '*.java' -print | sort | xargs javac --release 17 -encoding UTF-8 -d "$WORK/classes"

printf 'Manifest-Version: 1.0\nMain-Class: jax.Jaxc\nImplementation-Title: jaxc\nImplementation-Version: %s\n' "$VERSION" > "$WORK/meta/MANIFEST.MF"
(cd "$WORK/classes" && jar cfm "$DIST/genéric.jar" "$WORK/meta/MANIFEST.MF" .)

mkdir -p "$WORK/pmeta"
cd "$WORK/pmeta"
for spec in "win_64.jar:windows-x86_64" "deb_ubuntu_64.jar:debian-ubuntu-amd64" "zst_arch.jar:arch-linux-any"; do
    f="${spec%%:*}"; plat="${spec##*:}"
    cp "$DIST/genéric.jar" "$DIST/$f"
    printf 'jaxc %s\nplatform: %s\nengine: pure-java\n' "$VERSION" "$plat" > platform.txt
    jar uf "$DIST/$f" platform.txt
    rm platform.txt
done
cd "$ROOT"

launcher='#!/bin/sh
exec java -jar /usr/share/jaxc/jaxc.jar "$@"
'

DEB_ROOT="$WORK/deb"
mkdir -p "$DEB_ROOT/DEBIAN" "$DEB_ROOT/usr/bin" "$DEB_ROOT/usr/share/jaxc" "$DEB_ROOT/usr/share/doc/jaxc"
cp "$DIST/genéric.jar" "$DEB_ROOT/usr/share/jaxc/jaxc.jar"
printf '%s' "$launcher" > "$DEB_ROOT/usr/bin/jaxc"
chmod 755 "$DEB_ROOT/usr/bin/jaxc"
[ -f "$ROOT/README.md" ] && cp "$ROOT/README.md" "$DEB_ROOT/usr/share/doc/jaxc/README.md"
cp "$ROOT/packaging/debian/copyright" "$DEB_ROOT/usr/share/doc/jaxc/copyright"
sed "s/@VERSION@/$VERSION/" "$ROOT/packaging/debian/control" > "$DEB_ROOT/DEBIAN/control"
find "$DEB_ROOT" -type d -exec chmod 755 {} \;
find "$DEB_ROOT" -type f -exec chmod 644 {} \;
chmod 755 "$DEB_ROOT/usr/bin/jaxc"
dpkg-deb --root-owner-group --build "$DEB_ROOT" "$DIST/debian.deb"

ARCH_ROOT="$WORK/arch"
mkdir -p "$ARCH_ROOT/usr/bin" "$ARCH_ROOT/usr/share/jaxc" "$ARCH_ROOT/usr/share/doc/jaxc" "$ARCH_ROOT/usr/share/licenses/jaxc"
cp "$DIST/genéric.jar" "$ARCH_ROOT/usr/share/jaxc/jaxc.jar"
printf '%s' "$launcher" > "$ARCH_ROOT/usr/bin/jaxc"
chmod 755 "$ARCH_ROOT/usr/bin/jaxc"
[ -f "$ROOT/README.md" ] && cp "$ROOT/README.md" "$ARCH_ROOT/usr/share/doc/jaxc/README.md"
cp "$ROOT/packaging/debian/copyright" "$ARCH_ROOT/usr/share/licenses/jaxc/copyright"
find "$ARCH_ROOT" -type d -exec chmod 755 {} \;
find "$ARCH_ROOT" -type f -exec chmod 644 {} \;
chmod 755 "$ARCH_ROOT/usr/bin/jaxc"
SIZE=$(du -sb "$ARCH_ROOT" | cut -f1)
cat > "$ARCH_ROOT/.PKGINFO" <<EOF
pkgname = jaxc
pkgbase = jaxc
pkgver = ${VERSION}-1
pkgdesc = JAX - linguagem interpretada para jogos 2D no terminal (compilador/interpretador)
url = https://example.invalid/jax
builddate = $(date +%s)
packager = cl0udly <cl0udly@localhost>
size = $SIZE
arch = any
license = custom
depend = java-runtime
EOF
chmod 644 "$ARCH_ROOT/.PKGINFO"
tar --zstd --owner=0 --group=0 -C "$ARCH_ROOT" -cf "$DIST/arch.tar.zst" .

MSI_ROOT="$WORK/msi"
mkdir -p "$MSI_ROOT"
cp "$DIST/genéric.jar" "$MSI_ROOT/jaxc.jar"
printf '@echo off\r\njava -jar "%%~dp0jaxc.jar" %%*\r\n' > "$MSI_ROOT/jaxc.cmd"
sed -e "s/@VERSION@/$VERSION/g" -e "s/@UPGRADE_GUID@/$UPGRADE_GUID/" -e "s/@COMPONENT_GUID@/$COMPONENT_GUID/" \
    "$ROOT/packaging/msi/jaxc.wxs" > "$MSI_ROOT/jaxc.wxs"
(cd "$MSI_ROOT" && wixl -o "$DIST/win.msi" jaxc.wxs)
chmod 644 "$DIST/win.msi"

rm -rf "$WORK"
echo "== artefatos em $DIST =="
ls -la "$DIST"
