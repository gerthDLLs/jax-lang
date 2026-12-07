# JAX

**JAX** é uma linguagem de programação e motor 2D para jogos de terminal rodando sobre a **JVM**, projetada com sintaxe **100% em letras minúsculas**, renderização em paleta **ANSI 256 cores** e uma arquitetura de **diagnósticos híbridos (XML → ANSI 256)**.

---

## Principais Recursos

* **Sintaxe 100% em minúsculas**: Toda a estrutura da linguagem exige caixa baixa (letras maiúsculas fora de `"strings"` geram erro de sintaxe com dica automática).
* **Motor Gráfico de Terminal (20×20)**: Grade nativa de 20×20 pixels (cada pixel ocupa 2 colunas no terminal) com paleta xterm-256 e HUD dedicada de 3 linhas.
* **Diagnóstico Híbrido (XML → ANSI)**: O compilador e a VM emitem árvores de erro estruturadas em XML (inspiradas em Rust, Ada, C# e baixo nível), desacopladas da renderização visual no terminal.
* **Interoperabilidade Java sem JNI**: Bibliotecas externas vinculam funções `native` do JAX diretamente a métodos estáticos Java via reflexão.
* **Cache de AST por SHA-256**: O `jaxc` armazena a árvore sintática serializada em `~/.jax/cache` para execuções instantâneas.

---

## Instalação e Uso (`jaxc`)

### Executando projetos e arquivos

```sh
# Registrar e executar um projeto a partir do manifesto
jaxc --apply local://dungeon20/game as game

# Executar um projeto já registrado
jaxc game

# Executar um arquivo .jax avulso
jaxc examples/olamundo.jax

# Validar apenas a sintaxe (exibe cache hit quando aplicável)
jaxc --check examples/olamundo.jax
```

### Gerenciamento de projetos e bibliotecas

| Comando | Descrição |
| :--- | :--- |
| `jaxc --apply local://<caminho> as <nome>` | Registra um projeto ou biblioteca em `~/.jax/registry`. |
| `jaxc --add <bib> in <projeto>` | Adiciona uma biblioteca à lista `uses:` do manifesto do jogo. |
| `jaxc --list` | Lista todos os projetos e bibliotecas registrados. |
| `jaxc --remove <nome>` | Remove uma entrada do registro local. |
| `jaxc --diagnostico=xml <arquivo.jax>` | Exibe a saída crua da árvore de erros em XML. |
| `jaxc --demo-diagnostico` | Demonstra o pipeline de erro (XML bruto + renderização ANSI). |

> **Variáveis de ambiente:** Use `NO_COLOR=1` ou `JAX_NO_COLOR=1` para desativar cores ANSI, e `JAX_CACHE=false` para ignorar o cache de AST.

---

## Visão Geral da Linguagem

```jax
// definição de pixels: caractere, cor de frente (fg), cor de fundo (bg)
pixel fundo ' ' 232 232;
pixel heroi '@' 16 226;

var pontos : int = 0;

class jogador {
    var x : int = 10;
    var y : int = 10;

    procedure mover(dx : int, dy : int) {
        x += dx;
        y += dy;
    }
}

main() {
    var p : jogador = new jogador();
    
    while (true) {
        var tecla : int = key();
        if (tecla == 113) { exit; } // 'q' para sair
        if (tecla == key_right) { p.mover(1, 0); }

        cls(fundo);
        set(p.x, p.y, heroi);
        hud(0, "pontos: " + pontos);
        draw();
        wait(50);
    }
}
```

### Builtins do Motor

* **Renderização:** `cls([pixel])`, `set(x, y, pixel)`, `text(x, y, "txt" [, cor])`, `hud(0..2, "txt")`, `draw()`
* **Entrada e Tempo:** `key()` (não-bloqueante, com constantes `key_up`, `key_down`, `key_left`, `key_right`, `key_enter`, `key_space`), `wait(ms)`
* **Utilitários:** `random(n)`, `random(a, b)`, `len(s)`, `abs()`, `min()`, `max()`, `print()`, `read()`

---

## Projetos e Bibliotecas (`ganemanifest.yaml`)

Todo projeto estruturado utiliza um arquivo `ganemanifest.yaml` na raiz (interpretado sem dependências externas pelo `MiniYaml`).

### Exemplo de Jogo (`package: false`)
```yaml
name: game
version: 1.0.0
package: false
main: main.jax
uses:
  - minha_lib
```

### Exemplo de Biblioteca Nativa (`package: true`)
```yaml
name: minha_lib
version: 1.0.0
package: true
api: minha_lib.api.jax
class: MinhaLibJava
sources: src
```

As funções declaradas com `native function` ou `native procedure` no arquivo `.api.jax` são compiladas automaticamente via `javac` e vinculadas aos métodos `public static` correspondentes da classe Java.

---

## Arquitetura de Diagnósticos (XML → ANSI 256)

Em vez de concatenar códigos de escape diretamente no parser ou na VM, o JAX gera uma árvore semântica em XML antes da exibição:

```text
[ Parser / Lexer / VM ]
          │  JaxException(linha, coluna, código, hint)
          ▼
   [ Árvore XML ]  ──► --diagnostico=xml / Testes / IDE / LSP
          │
          ▼  DOM (javax.xml.parsers)
[ Terminal ANSI 256 ] ──► Cores, marcadores ^^^, notas e dicas
```

### Exemplo de Saída Renderizada
```text
PARSE_ERROR [0xJAX0001 | SIGJAX]: Case_Convention -> JaxException
  em jax.jax_uppercase
  --> errodemo.jax:2:5
   │
 2 │     IF (true) {
   │     ^^^^^^^^^^^
   │     └─ jax é minúscula: 'I' — escreva 'i'
   │
   ├─ nota [jax]: jax é minúscula: 'I' — escreva 'i'
   ╰─ ajuda [rust]: toda a sintaxe jax é em letras minúsculas; strings são livres
```

---

## Estrutura do Repositório

```text
src/
├── diagnostico/
│   ├── Ansi.java          # Paleta ANSI 256 cores e wrappers NO_COLOR
│   └── Diagnosticos.java  # Geração XML e renderização DOM no terminal
└── jax/
    ├── Jaxc.java          # CLI, cache SHA-256 e gerenciador de pacotes
    ├── JaxException.java  # Metadados estruturados de erro
    └── MiniYaml.java      # Parser leve para ganemanifest.yaml
examples/                  # Jogos e exemplos (olamundo, tesouro, nativedemo)
game/                      # Jogo Snake completo com HUD e recordes
```
