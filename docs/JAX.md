# jax v2 — especificação da linguagem

jax é uma linguagem de jogos para terminal, **toda em letras minúsculas**, com
sintaxe **C-like** (estilo C/Java/C#/JavaScript): blocos com `{}`, instruções
com `;`, condições entre parênteses e operadores simbólicos.

> Letras maiúsculas fora de strings são erro de sintaxe. Texto dentro de
> `"strings"` é livre — pertence ao jogo, não à linguagem.

## Rodando

```sh
jaxc game                                          # projeto registrado
jaxc --apply local://dungeon20/game as game        # registra e executa
jaxc examples/olamundo.jax                         # arquivo solto
jaxc --check examples/olamundo.jax                 # só sintaxe (mostra cache hit)
```

## Estrutura do programa

Não existe cabeçalho de programa. Um arquivo é uma sequência de declarações:

```jax
// comentário de linha
/* comentário de bloco */

pixel fundo ' ' 232 232;             // caractere, cor fg, cor bg (xterm-256)
var pontos : int = 0;
var grade : int[20];                 // array fixo, índice começa em 0

function dobro(n : int) -> int { return n * 2; }
procedure avisar() { print("oi"); }

class pessoa {
    var nome : string = "?";
    procedure init(n : string) { nome = n; }
    function ola() -> string { return "ola, " + nome; }
}

native function soma(a : int, b : int) -> int;     // só em bibliotecas

main() {
    // ...
}
```

## Fechamento nomeado (estilo ada)

Todo bloco pode ser fechado com `end <tipo> [nome] [id n]` em vez de `}`.
Em classes, nome e id precisam coincidir com a abertura; nos demais blocos
use `end if`, `end while`, `end for`, `end do`, `end switch`,
`end function <nome>`, `end procedure <nome>` ou `end main`.

```jax
class armadura id 0
    var durabilidade : init = 50;
    procedure init(v : int)
        durabilidade = v;
    end procedure init
    function vivo() -> bool
        return durabilidade > 0;
    end function vivo
end class armadura id 0

main()
    var a : armadura = new armadura(30);
    if (a.vivo())
        print("viva");
    else
        print("morta");
    end if
end main
```

Os dois estilos (`{}` e `end ...`) podem ser misturados no mesmo programa.

## Tipos e declarações

| Tipo | Valor padrão | Observação |
|---|---|---|
| `int` | `0` | inteiro de 64 bits |
| `string` | `""` | aspas duplas ou simples |
| `bool` | `false` | `true` / `false` |
| `int[10]`, `string[4]`, `bool[8]` | array preenchido | tamanho literal |
| nome de classe | `null` | use `new classe(...)` |

`var a, b : int = 0;` declara várias variáveis com o mesmo valor.
Toda variável precisa ser declarada antes do uso (erro claro se não).

## Blocos e statements

```jax
if (x > 0) {
    print("positivo");
} else if (x < 0) {
    print("negativo");
} else {
    print("zero");
}

while (vidas > 0) {
    vidas--;
}

for (var i : int = 0; i < 10; i++) {
    if (i == 3) { continue; }
    if (i == 8) { break; }
    total += i;
}

do {
    tecla = key();
} while (tecla == key_none);

switch (tecla) {
    case key_up: { dy = -1; break; }
    case key_down: { dy = 1; break; }
    default: { dy = 0; break; }
}
```

Também existem `return [expr];`, `print expr;`, `exit;` e blocos isolados
`{ ... }` com escopo próprio. Cada bloco cria um escopo; um `var` dentro de um
laço é recriado a cada iteração.

## Expressões

Precedência (da maior para a menor):

```
- ! ++ --         unário e pós-incremento
* / %             multiplicativo
+ -               aditivo (ou concatenação, se um lado é string)
< <= > >=         comparação
== !=             igualdade
&&                e lógico (curto-circuito)
||                ou lógico (curto-circuito)
=                 atribuição (associativa à direita)
```

Compound: `+=`, `-=`, `*=`, `/=`.

## Classes e objetos

```jax
class slime {
    var vida : int = 10;          // campo
    var nome : string = "slime";
    var historico : int[10];

    procedure init(n : string, hp : int) {   // construtor
        nome = n;
        vida = hp;
    }
    function vivo() -> bool { return vida > 0; }
    procedure danificar(d : int) {
        this.vida -= d;           // this/self opcionais dentro de métodos
    }
}

main() {
    var s : slime = new slime("morcego", 30);
    print(s.nome + ": " + s.vida);
    s.danificar(25);
    print(s.vivo());
}
```

- `new classe(args)` inicializa campos e chama `procedure init(...)` se houver.
- Fora dos métodos: `obj.campo` e `obj.metodo(args)`.
- Objetos e arrays são passados por referência.

## Funções nativas

Bibliotecas declaram funções sem corpo:

```jax
native function soma(a : int, b : int) -> int;
native procedure limpar();
```

O `jaxc` liga cada `native` a um método **estático** de uma classe Java pelo
nome (case-insensitive) e aridade, via reflexão. Tipos mapeados: `int` ↔
`long/int/short/byte`, `string` ↔ `String`, `bool` ↔ `boolean`.
Veja [MANIFEST.md](MANIFEST.md).

## Builtins do motor

A tela tem 20x20 pixels; cada pixel ocupa 2 colunas no terminal. A HUD tem
3 linhas abaixo da grade.

| Builtin | Uso |
|---|---|
| `cls([pixel])` | limpa a grade (fundo preto se sem argumento) |
| `set(x, y, pixel)` | pinta o pixel (fora da grade é ignorado) |
| `draw()` | desenha grade + overlays + HUD |
| `text(x, y, "txt" [, cor])` | texto sobre a grade |
| `hud(0..2, "txt")` | define uma linha da HUD |
| `key()` | tecla atual ou `0`; não bloqueia |
| `wait(ms)` | espera (até 60000 ms) |
| `random(n)` / `random(a, b)` | inteiro em `[0,n)` / `[a,b)` |
| `len(s)` | comprimento de string ou tamanho de array |
| `abs`, `min`, `max` | matemática |
| `webterm([porta])` | (secreto) abre o terminal no navegador — ver [WEBTERM.md](WEBTERM.md) |

Constantes de tecla: `key_none`, `key_up`, `key_down`, `key_left`, `key_right`,
`key_enter`, `key_space`. Letras chegam como código ASCII (`q` = 113, `Q` = 81).

## Cache e runtime

O `jaxc` guarda o AST serializado de cada `.jax` em `~/.jax/cache`, identificado
por SHA-256 do fonte. `jaxc --check` mostra `cache hit` quando reaproveita.
O motor e as bibliotecas são classes JVM — chamadas `native` rodam em bytecode
normal da JVM, não por interpretação linha a linha.

Para desligar o cache: `JAX_CACHE=false jaxc jogo`.

## De onde veio cada coisa

| Elemento | Origem |
|---|---|
| `{}`, `;`, `if (...)`, `for`, `switch`, `&&`, `||`, `!`, `->` | C / C++ / Java / C# / JS |
| `var nome : tipo = valor`, arrays tipados, rigor de declaração | Ada |
| Ideia de módulos declarados e `native`, sem caixa alta | reação ao COBOL |
| `print`, `read` embutidos, bytecode JVM | Java / C# |

## Limitações

- Sem herança, structs, ponto flutuante ou funções de primeira classe
- `native` só existe em bibliotecas (`package: true`)
- Uma tela 20x20 por programa

## Exemplos

| Arquivo | Descrição |
|---|---|
| `game/main.jax` | Snake com arrays, HUD e recorde |
| `examples/olamundo.jax` | tour da sintaxe v2 |
| `examples/tesouro.jax` | cole tesouros desviando do slime |
| `examples/nativedemo/main.jax` | biblioteca nativa em ação |
