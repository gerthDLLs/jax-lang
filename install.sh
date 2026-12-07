#!/bin/sh
# Instala o comando jaxc no PATH (Termux: $PREFIX/bin).
set -e
HOME_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
if [ -n "${PREFIX:-}" ] && [ -d "$PREFIX/bin" ]; then
  ALVO="$PREFIX/bin/jaxc"
else
  ALVO="/usr/local/bin/jaxc"
fi
mkdir -p "$(dirname -- "$ALVO")"
ln -sfn "$HOME_DIR/jaxc" "$ALVO"
chmod +x "$HOME_DIR/jaxc"
echo "jaxc instalado em: $ALVO -> $HOME_DIR/jaxc"
"$ALVO" --version
