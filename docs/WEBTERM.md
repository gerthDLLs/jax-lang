# webterm — o terminal jax no navegador

`webterm` é um builtin secreto e experimental: ele liga um servidor HTTP
local embutido no motor e espelha tudo o que o programa desenha no terminal
para uma página preta minimalista usando [xterm.js](https://xtermjs.org).

Sem dependências além do JDK (`com.sun.net.httpserver`) e do xterm.js,
carregado via CDN na página. Nenhuma gordura de CSS além de `margin: 0` e um
bloco preto em tela cheia.

## Uso

```jax
main() {
    webterm(8123);          // sem argumento, usa a porta 8123 mesmo
    cls(fundo);
    text(2, 4, "ola do navegador", 226);
    draw();
    // ... resto do jogo igual ...
}
```

Abra `http://localhost:<porta>/`. O que você vê no navegador é o mesmo buffer
que o programa escreve no terminal: grade 20x20, HUD, overlays, cores 256.

## Teclas

As teclas digitadas na página são entregues ao `key()` do jax:

| tecla no xterm | `key()` no jax |
|---|---|
| setas | `key_up` / `key_down` / `key_left` / `key_right` |
| Enter | `key_enter` (13) |
| letras/números | código ASCII (`q` = 113, `Q` = 81) |

## Como funciona

- O motor detecta `WebTerm.ativo()` e desvia tudo que iria para o stdout
  (grade, HUD, códigos ANSI, alt-screen) para um buffer em memória.
- `/` serve a página com o xterm.js; `/out?from=N` devolve o trecho do buffer
  a partir do índice `N` (a página faz polling a cada 80 ms); `/key` recebe os
  códigos de tecla (POST) e os enfileira para `key()`.
- O buffer guarda no máximo 512 KB; o excesso é descartado do início.

## Limitações / notas

- Se a porta estiver ocupada, `webterm` lança erro com a mensagem do sistema.
- O servidor escuta em todas as interfaces (`:porta`). Para uso local, acesse
  `http://localhost:<porta>/`. Não exponha em redes não confiáveis.
- Uma página por processo; múltiplos clientes leem o mesmo buffer.
- Sem terminal local ativo (ex.: execução em background), o modo web é o único
  lugar onde a saída aparece.
- Êxito do `wait()` continua funcionando normalmente; o jogo roda no mesmo
  loop, só o cano mudou.

## Combinando com o resto

- `NO_COLOR=1` não afeta o modo web (cores são ANSI 256 de propósito).
- `--check` e diagnostics funcionam igual; só a execução muda de destino.
