# Proposta — nova sintaxe JAX (substitui a C-like)

> Status: **proposta para aprovação**. Nada foi implementado ainda.

## Princípios

1. **Tudo em minúsculas** (inalterado). Strings são livres.
2. **Uma instrução por linha**. `;` é **opcional** (aceito para compatibilidade).
3. **Blocos abrem com a palavra-chave e fecham com `end.<palavra>`** — aceito também `<palavra>.end`.
4. **Toda classe tem um ID**: um **núdomero inteiro que identifica o escopo da classe**.
   Ele **não é variável nem dado** — serve apenas para casar a abertura
   `class <nome> id.init <id>` com o fechamento `end.class <nome> id <id>`.
   O `jaxc` exige que o ID seja **único**: se duas classes usarem o mesmo ID, é erro.
5. **`init` é o tipo inteiro** (substitui `int`). Os tipos são: `init`, `texto`, `sim` —
   ou mantemos `int/string/bool`? Ver pergunta aberta no fim.
6. O **AST não muda**: só Lexer e Parser são reescritos. Interpretador, VM, cache e
   diagnósticos continuam idênticos.

## Exemplo do anexo (traduzido para a proposta)

```jax
class armadura id.init 0
 var durabilidade : init 0
end.class armadura id 0

if var vida += 100
 cls()
if.end
```

Leitura proposta:
- `class armadura id.init 0` — abre a classe `armadura` com **ID 0**. O ID é só um
  rótulo de escopo (não é variável); `id.init` indica que o rótulo é do tipo inteiro.
- `var durabilidade : init 0` — campo `durabilidade`, tipo `init`, valor inicial `0`.
- `end.class armadura id 0` — fecha a classe `armadura`, **conferindo o ID 0**.
  Se o ID não casar com a abertura, ou se outro `class` já usou o ID 0, o `jaxc` erra.
- `if var vida += 100` — condição: incrementa `vida` em 100 e usa o resultado como condição.
- `if.end` — fecha o `if`.

## Declarações

### Pixel (formato compacto, sem `;` obrigatório)
```
pixel fundo ' ' 232 232
pixel heroi '@' 16 226
```

### Variáveis
```
var pontos : init 0
var nome : texto "?"
var vivo : sim true
var grade : init[20]
var a, b : init 0
```
- `:` separa nome e tipo.
- valor inicial vem **depois do tipo**, sem `=`.
- arrays: `tipo[tamanho]`.

### Função / procedimento
```
function dobro(n : init) -> init
 return n * 2
function.end

procedure avisar()
 print("oi")
procedure.end
```
- Aceito também `end.function` / `end.procedure`.

### Nativa (em bibliotecas, sem corpo)
```
native function soma(a : init, b : init) -> init
native procedure limpar()
```

### Classe (com ID)
```
class slime id.init 0
 var vida : init 10
 procedure init(hp : init)
  vida = hp
 procedure.end
 function vivo() -> sim
  return vida > 0
 function.end
end.class slime id 0
```
- O ID é obrigatório: `id.init <n>` na abertura e `id <n>` no fechamento.
- O ID **não é variável nem dado**: é apenas o rótulo que casa abertura e fechamento.
- Regras de validação:
  - o número no `end.class` deve ser **igual** ao da abertura;
  - o ID deve ser **único no arquivo** — IDs repetidos geram erro;
  - qualquer outro número é aceito (`0`, `1`, `42`, ...), o `0` do exemplo é arbitrário.

### Main
```
main
 cls(fundo)
 set(10, 10, heroi)
 draw()
main.end
```

## Blocos de controle

```
if (x > 0)
 print("positivo")
else
 print("zero")
if.end
```
- `else` e `else if` continuam existindo, sem `{}{}`.
- Parênteses na condição são **opcionais**.

```
while vidas > 0
 vidas--
while.end

for var i : init = 0; i < 10; i++
 print(i)
for.end

do
 tecla = key()
do.end while tecla == key_none

switch tecla
 case key_up
  dy = -1
 case key_down
  dy = 1
 default
  dy = 0
switch.end
```

## Expressões (inalteradas)

Operadores e precedência continuam os mesmos: `= == != < <= > >= + - * / % && || ! += -= *= /= ++ -- ->`.
Concatenação com `+`, `new classe(...)`, `this`, `obj.campo`, `obj.metodo(...)`.

## Builtins (inalterados)

`cls set draw hud text key wait random len abs min max print read`, constantes `key_*`, `true false null`.

## Perguntas em aberto (preciso da sua decisão)

1. **Tipos**: você confirmou que `init` substitui `int`. E `string` e `bool` — virou
   `texto` e `sim`, ou continuam `string`/`bool`?
2. **`if var vida += 100`**: a condição é o valor de `vida` **depois** do incremento,
   ou é uma forma abreviada de declarar uma variável dentro do `if`?
3. **`end.class` vs `class.end`**: aceito as duas, ou só `end.class`?

## Já decidido

- Substituir a sintaxe atual (não manter C-like).
- Converter `game/`, `examples/` e `my_modules/` para a nova sintaxe.
- ID da classe: número inteiro, único no arquivo, usado só para casar abertura e fechamento.
- `init` é o tipo inteiro.
- Blocos fechados com `end.<palavra>` (aceito `<palavra>.end`).
- Uma instrução por linha; `;` opcional.

Depois que você responder às 3 perguntas acima, eu implemento e converto os projetos.
