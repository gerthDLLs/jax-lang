# JAX — release kit

Distribui o `jaxc` via GitHub Releases com um único push de tag.

## O que está aqui

- `.github/workflows/release.yml` — no push de uma tag `v*`, faz build no
  ubuntu-latest e publica a release com todos os artefatos.
- `packaging/build-release.sh` — gera todos os artefatos localmente.
- `packaging/debian/` — metadados do `.deb` (control, copyright).
- `packaging/msi/jaxc.wxs` — fonte do instalador Windows (wixl).

## Uso

`.github/workflows/release.yml` e `packaging/` já estão na raiz deste
repositório. Para publicar:

1. Crie a tag e faça push:

   ```sh
   git tag v2.0.1
   git push origin v2.0.1
   ```

2. O workflow compila e anexa à release:
   - `genéric.jar` (jar universal, Java 17+)
   - `win_64.jar` / `deb_ubuntu_64.jar` / `zst_arch.jar` (mesmo jar + marcador `platform.txt`)
   - `debian.deb` (Debian/Ubuntu, instala `/usr/bin/jaxc` + `/usr/share/jaxc/jaxc.jar`)
   - `arch.tar.zst` (pacote Arch `jaxc`, `arch = any`)
   - `win.msi` (instalador 64 bits para Windows, instala em `C:\Program Files\jaxc\`)

## Testar localmente

```sh
sudo apt-get install -y wixl zstd dpkg-dev
bash packaging/build-release.sh 2.0.1
ls dist/
```
