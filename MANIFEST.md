# ganemanifest.yaml e o comando jaxc

Todo projeto JAX é uma pasta com um `ganemanifest.yaml`. O `jaxc` lê esse
manifesto para saber qual arquivo `.jax` rodar, quais bibliotecas carregar e
como vincular funções `native` a classes Java.

## Formato do manifesto

Subconjunto bem pequeno de YAML: `chave: valor`, listas com `- item` e
comentários `#`. Sem dependências externas (o parser está em `src/jax/MiniYaml.java`).

### Aplicação (jogo)

```yaml
name: game             # obrigatório — identificador no registro local
version: 1.0.0         # opcional
package: false         # false/ausente = aplicação
main: main.jax         # obrigatório — .jax de entrada (PROCEDURE Main)
uses:                  # opcional — bibliotecas vinculadas (preenchido por --add)
  - nada
```

### Biblioteca (`package: true`)

```yaml
name: nada
version: 1.0.0
package: true          # marca a pasta como biblioteca
api: nada.api.jax      # obrigatório — módulo JAX com as funções `native`
class: nada            # obrigatório — classe Java que as implementa
sources: src           # .java compilados pelo jaxc (alternativa: classes: out)
uses: []
```

`classes: out` aponta para um diretório com `.class` prontos. Se nem `classes`
nem `sources` existirem, o jaxc tenta `<pasta>/classes` e depois `<pasta>/src`.

## Comandos

| Comando | O que faz |
|---|---|
| `jaxc --apply local://caminho/ganemanifest.yaml as nome` | registra o projeto no `~/.jax/registry` e, se for aplicação, já executa |
| `jaxc nome` | executa um projeto/livraria registrado |
| `jaxc arquivo.jax` | executa um arquivo solto, sem manifesto |
| `jaxc --add bib in projeto` | acrescenta `bib` à lista `uses:` do manifesto do projeto |
| `jaxc --list` | mostra nome, tipo e caminho dos registrados |
| `jaxc --remove nome` | remove a entrada do registro (não apaga arquivos) |
| `jaxc --check arquivo.jax` | valida a sintaxe sem executar |
| `jaxc --help`, `jaxc --version` | ajuda e versão |

`local://` aceita caminho absoluto ou relativo ao diretório atual, apontando
para a pasta do projeto ou diretamente para o arquivo `ganemanifest.yaml`.
O `as nome` é opcional; sem ele, usa-se o campo `name` do manifesto.

## Criando uma biblioteca nativa (exemplo completo)

1. Crie a pasta `my_modules/` com `ganemanifest.yaml` (`package: true`),
   `nada.api.jax` e `src/nada.java` (modelos prontos na pasta do projeto).
2. Declare a API em JAX:

   ```jax
   native function soma(a : int, b : int) -> int;
   native function maiusculas(texto : string) -> string;
   ```

3. Implemente em Java (métodos **estáticos**, mesmo nome, mesma aridade):

   ```java
   public final class nada {
       public static long soma(long a, long b) { return a + b; }
       public static String maiusculas(String s) { return s.toUpperCase(); }
   }
   ```

4. Registre e vincule:

   ```sh
   jaxc --apply local://my_modules as my_modules   # registra a biblioteca
   jaxc --add my_modules in game                   # vincula ao jogo
   jaxc game                                       # executa com a lib carregada
   ```

5. No código do jogo, chame `soma(2, 3)` ou `maiusculas("jax")` como
   funções normais da linguagem.

Não há JNI, carregamento de `.so` ou bibliotecas de terceiros: o `jaxc`
compila os `.java` com `javac`, cria um `URLClassLoader` para o diretório das
classes e usa reflexão para casar cada `native` com seu método. Os `.class`
ficam em `~/.jax/build/<nome-da-biblioteca>/`.

Erros comuns e significado:

- `biblioteca 'x' não registrada` → rode `jaxc --apply local://pasta as x`
- `'x' não é uma biblioteca` → o manifesto dela está sem `package: true`
- `nativa 'F' não encontrada como método estático` → confira nome/aridade em `.java`
- `função desconhecida: 'F'` → esqueceu `jaxc --add x in projeto`
- `dependência cíclica: a -> b -> a` → remova um `uses:` do ciclo

## Estado local

- `~/.jax/registry`: `nome → diretório` de cada projeto registrado
- `~/.jax/build/<nome>/`: `.class` das bibliotecas compiladas
- `build/` dentro do projeto: classes do Engine/JAX (o `jaxc` recompila se os
  fontes mudarem)
