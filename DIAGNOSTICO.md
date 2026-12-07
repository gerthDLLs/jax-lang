# Arquitetura de diagnóstico híbrido (XML → ANSI 256)

O jax não concatena cores diretamente na hora de emitir um erro. O compilador
e a VM geram uma **árvore de diagnóstico em XML**; um renderizador separado
transforma esse XML em texto formatado no terminal com ANSI 256 cores.

```text
[ parser / lexer / VM ]
        │  JaxException(linha, coluna, codigo, hint)
        ▼
[ esqueleto XML ]  ──► --diagnostico=xml / logs / testes / IDE / LSP
        │
        ▼  DOM (javax.xml.parsers + org.w3c.dom)
[ terminal ANSI 256 ]  ──► cores, setas ^^^, alinhamento, notas e ajuda
```

## Por que XML no meio

- **desacoplamento**: a semântica do erro não sabe nada sobre cores.
- **testabilidade**: testes comparam XML, sem escape `\u001b` no meio.
- **adaptabilidade**: o mesmo XML serve para HTML, JSON/LSP e logs.

## Tags semânticas

| Influência | Tag | Papel |
|---|---|---|
| c / baixo nível | `<lowlevel hex signal errno>` | endereços, sinais e errno |
| ada | `<contract type rule>` | contratos de tipo, intervalo e pré/pós-condição |
| c# | `<runtime exception method>` | exceção estruturada e método da VM |
| rust | `<line>`, `<highlight>`, `<note>`, `<hint>` | snippet, setas alinhadas, notas e dica |
| js | `<coercion>`, `<async>` | conversões implícitas, promessas não tratadas |

O renderizador atual lê `lowlevel`, `contract`, `runtime`, `location`, `line`,
`highlight`, `note` (atributo `type` ou `tag`) e `hint`. Tags adicionais podem
ser acrescentadas sem mexer no parser do jax.

## Modos

```sh
jaxc arquivo.jax                                  # erro renderizado com ANSI 256
jaxc --diagnostico=xml arquivo.jax                # esqueleto XML cru
jaxc --check arquivo.jax                          # mesmo renderizador, só sintaxe
jaxc --demo-diagnostico                           # exemplo do documento: cru + ANSI
NO_COLOR=1 jaxc arquivo.jax                       # sem cores, só texto e marcadores
```

`--raw-xml` é sinônimo de `--diagnostico=xml`. `JAX_NO_COLOR=1` também desliga
as cores.

## Exemplo real (erro do parser)

```xml
<diagnostic severity="PARSE_ERROR">
  <header>
    <lowlevel hex="0xJAX0001" signal="SIGJAX" errno="EJAX" />
    <contract type="Case_Convention" rule="jax_uppercase" />
    <runtime exception="JaxException" method="jax.jax_uppercase" />
  </header>
  <location file="errodemo.jax" line="2" column="5" />
  <snippet>
    <line number="2">    IF (true) {</line>
    <highlight start="5" length="11" style="error" label="jax é minúscula: 'I' — escreva 'i'" />
  </snippet>
  <notes><note type="jax">...</note></notes>
  <hint>toda a sintaxe jax é em letras minúsculas; strings são livres</hint>
</diagnostic>
```

renderizado:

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

## Paleta

| Cor ANSI | Uso |
|---|---|
| `196` vermelho vivo | severidade, exceção, marcadores `^` de erro |
| `208` laranja | hex/sinal |
| `214` âmbar | marcadores `~` de aviso / coerção |
| `39` ciano | bordas, números de linha, conectores |
| `141` lilás | contrato e notas |
| `46` verde | ajuda final |
| `250` cinza | texto de runtime |

## Como estender

1. Emita novas tags no `Diagnosticos.paraXml` (ou em outro produtor de XML).
2. No `renderizar`, leia a tag nova e escolha a cor/posição na saída — o
   parser DOM já faz o escape de `&lt;`, `&amp;` etc.
3. Para `NO_COLOR`, use apenas os wrappers `c()/b()/d()/r()`; todos viram
   string vazia quando a variável de ambiente está definida.

O exemplo canônico de `FATAL_PANIC` com `SIGSEGV`, `Constraint_Error` e
`NullReferenceException` está em `Diagnosticos.EXEMPLO_XML` e pode ser visto
com `jaxc --demo-diagnostico`.

## Arquivos

```
src/diagnostico/Ansi.java         paleta 256
src/diagnostico/Diagnosticos.java emissão XML, render DOM, NO_COLOR, exemplo
src/jax/JaxException.java         metadados (linha, coluna, código, dica)
src/jax/Jaxc.java                 flags --diagnostico=xml e --demo-diagnostico
```
