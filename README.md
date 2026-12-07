# jax — linguagem + motor de jogos para terminal

**jax** é uma linguagem interpretada para jogos 2D no terminal (grade 20x20,
pixels com caractere, cor do caractere e cor de fundo). Toda a sintaxe é
**minúscula** e segue o estilo **C**: `{}` para blocos, `;` para instruções,
`if (...)`, `while`, `for`, `switch`, `&&`, `||`, `!`.

Você escreve o jogo em `.jax` e roda com **um comando**: `jaxc` (instalado no
PATH). O projeto contém só o **engine** (Java) e os **jogos em jax**.

## Início rápido

```sh
jaxc --apply local://dungeon20/game as game   # registra e roda o jogo
jaxc game                                     # rodadas seguintes
jaxc examples/olamundo.jax                    # arquivo solto
jaxc --check game/main.jax                   # só sintaxe
```

Controles do Snake: setas/WASD movem (sem ré), ENTER recomeça, Q sai.
Colete `*` para crescer; parede ou rabo = fim de jogo.

## Sintaxe em 30 segundos

```jax
// tudo minúsculo; blocos com chaves
pixel fundo   ' ' 232 232;
pixel heroi   '@' 16 226;

class slime {
    var vida : int = 10;
    procedure init(hp : int) { vida = hp; }
    function vivo() -> bool { return vida > 0; }
}

var pontos : int = 0;

function dobro(n : int) -> int {
    return n * 2;
}

main() {
    var s : slime = new slime(30);
    cls(fundo);
    set(5, 5, heroi);
    hud(0, "pontos: " + pontos + " · " + s.vivo());
    draw();

    for (var i : int = 0; i < 3; i++) {
        pontos += dobro(i);
    }
    if (s.vivo() && pontos > 0) {
        print("ok!");
    } else {
        print("repare...");
    }
    exit;
}
```

- `int`, `string`, `bool` e nomes de classe; arrays: `int[20]`
- `if/else`, `while`, `for`, `do...while`, `switch { case ...: default: }`,
  `break`, `continue`, `return`, `print`, `exit`
- operadores: `=`, `==`, `!=`, `<`, `<=`, `>`, `>=`, `+ - * / %`, `&& || !`,
  `+= -= *= /=`, `++ --`
- herança cultural: C#/Java dão `{}`, `;` e `->`; Ada dá `var nome : tipo`,
  arrays tipados e rigor; COBOL deixa só a ideia de "programa declarado" —
  sem palavras em caixa alta

Especificação completa: [docs/JAX.md](docs/JAX.md).

## Diagnósticos (XML → ANSI 256)

Erros do parser e da VM viram uma árvore XML semântica; o renderizador a
transforma em terminal com 256 cores, setas `^^^`, notas e dicas:

```sh
jaxc arquivo-com-erro.jax                            # ANSI 256
jaxc --diagnostico=xml arquivo-com-erro.jax          # XML cru
jaxc --demo-diagnostico                              # exemplo FATAL_PANIC
NO_COLOR=1 jaxc arquivo-com-erro.jax                 # sem cores
```

Detalhes em [docs/DIAGNOSTICO.md](docs/DIAGNOSTICO.md).

## Performance e cache

O engine é compilado uma vez. Cada `.jax` é transformado em AST e **guardado
em cache** em `~/.jax/cache`, com hash SHA-256 do fonte (`jaxc --check` mostra
`cache hit`). Na execução seguinte a árvore volta direto para a JVM sem
re-lexar/re-parsear; funções nativas rodam como métodos Java normais.
Use `jaxc --check arquivo.jax` para ver o cache em ação.

## Bibliotecas nativas

Pasta `my_modules/` com `ganemanifest.yaml` (`package: true`), `nada.api.jax`
e `src/nada.java`:

```jax
// nada.api.jax
native function soma(a : int, b : int) -> int;
native function maiusculas(texto : string) -> string;
```

```java
// src/nada.java
public final class nada {
    public static long soma(long a, long b) { return a + b; }
    public static String maiusculas(String s) { return s.toUpperCase(); }
}
```

```sh
jaxc --apply local://dungeon20/my_modules as my_modules  # registra
jaxc --add my_modules in game                            # vincula ao projeto
jaxc game                                                # roda com a lib
```

Sem JNI e sem dependências externas: `javac` + reflexão Java. Exemplo pronto
em `examples/nativedemo/` (`jaxc --apply local://dungeon20/examples/nativedemo
as demo` e `jaxc demo`). Detalhes: [docs/MANIFEST.md](docs/MANIFEST.md).

## Estrutura

```
jaxc                  comando no PATH (compila o motor se necessário)
install.sh            reinstala o jaxc no PATH
game/                 jogo Snake em jax + ganemanifest.yaml
my_modules/           biblioteca de exemplo (nada.api.jax, src/nada.java)
examples/             olamundo.jax, tesouro.jax, nativedemo/
src/engine/           Terminal, Tela 20x20, Pixel, WebTerm
src/jax/              Lexer, Parser, Ast, AstCache, Interpreter, MiniYaml, Registry, Jaxc
docs/                 JAX.md, MANIFEST.md, DIAGNOSTICO.md, WEBTERM.md
```

## Terminal no navegador (função secreta)

Existe um builtin secreto: `webterm([porta])`. Ele sobe um servidor HTTP
local embutido (nenhuma dependência além do JDK) e espelha o terminal do
jogo numa página preta com [xterm.js](https://xtermjs.org):

```jax
main() {
    webterm(8123);          // abre http://localhost:8123/
    // ... resto do jogo igual ...
}
```

Detalhes em [docs/WEBTERM.md](docs/WEBTERM.md).

## Requisitos

Java 17+ (testado em OpenJDK 21), terminal UTF-8 ~40x24.
Cache/registro: `~/.jax/cache`, `~/.jax/build`, `~/.jax/registry`.

`install.sh` reinstala o comando após extrair o zip em outro lugar.
