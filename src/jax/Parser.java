package jax;

import java.util.ArrayList;
import java.util.List;

import jax.Lexer.Token;

/** Parser da JAX v2 — blocos com {} ou fechamento nomeado (end ...), ponto e vírgula. */
final class Parser {
    private final List<Token> toks;
    private int pos;

    Parser(Lexer lexer) { this.toks = lexer.tokenizar(); }

    private Token peek() { return toks.get(pos); }
    private Token peek(int n) { return toks.get(Math.min(pos + n, toks.size() - 1)); }
    private Token avancar() { return toks.get(pos++); }
    private boolean atEnd() { return "EOF".equals(peek().tipo()); }

    private boolean checkKw(String kw) { return "IDENT".equals(peek().tipo()) && peek().texto().equals(kw); }
    private boolean acceptKw(String kw) { if (checkKw(kw)) { pos++; return true; } return false; }
    private Token expectKw(String kw) {
        if (!acceptKw(kw)) throw erro("esperado '" + kw + "', encontrei '" + peek().texto() + "'", peek().linha());
        return toks.get(pos - 1);
    }
    private boolean acceptSym(String s) {
        if (peek().isSym(s)) { pos++; return true; }
        return false;
    }
    private Token expectSym(String s) {
        if (!peek().isSym(s)) throw erro("esperado '" + s + "', encontrei '" + peek().texto() + "'", peek().linha());
        return avancar();
    }
    private String ident() {
        if (!"IDENT".equals(peek().tipo())) throw erro("identificador esperado, encontrei '" + peek().texto() + "'", peek().linha());
        return avancar().texto();
    }
    private JaxException erro(String msg, int linha) { return new JaxException(msg, linha); }

    private record Corpo(List<Ast.Stmt> stmts, boolean nomeado) {}

    private Corpo corpo(String tipo, String nome, Long id) {
        if (acceptSym("{")) {
            List<Ast.Stmt> out = new ArrayList<>();
            while (!acceptSym("}")) {
                if (atEnd()) throw erro("bloco sem }", peek().linha());
                out.addAll(stmt());
            }
            return new Corpo(out, false);
        }
        List<Ast.Stmt> out = corpoAte(false);
        fechar(tipo, nome, id);
        return new Corpo(out, true);
    }

    private List<Ast.Stmt> corpoAte(boolean pararElse) {
        List<Ast.Stmt> out = new ArrayList<>();
        while (!checkKw("end") && !(pararElse && checkKw("else"))) {
            if (atEnd()) throw erro("bloco sem fechamento 'end'", peek().linha());
            out.addAll(stmt());
        }
        return out;
    }

    private void fechar(String tipo, String nome, Long id) {
        expectKw("end");
        expectKw(tipo);
        if (nome != null) {
            String encontrado = ident();
            if (!encontrado.equals(nome)) {
                throw erro("fechamento de '" + tipo + " " + nome + "' não corresponde: '" + encontrado + "'", peek().linha());
            }
        }
        if (id != null) {
            expectKw("id");
            Token t = peek();
            if (!"NUM".equals(t.tipo())) throw erro("esperado id numérico no fechamento de '" + tipo + " " + nome + "'", t.linha());
            avancar();
            if (Long.parseLong(t.texto()) != id) {
                throw erro("id não corresponde no fechamento de '" + tipo + " " + nome + "'", t.linha());
            }
        }
        acceptSym(";");
    }

    private long numero() {
        Token t = peek();
        if (!"NUM".equals(t.tipo())) throw erro("número esperado", t.linha());
        avancar();
        return Long.parseLong(t.texto());
    }

    // ── programa ──

    Ast.Program parse() {
        Ast.Program p = new Ast.Program();
        while (!atEnd()) {
            if (acceptKw("pixel")) p.pixels.add(parsePixel());
            else if (checkKw("var")) p.globais.addAll(parseVar());
            else if (checkKw("function") || checkKw("procedure")) {
                boolean func = acceptKw("function");
                if (!func) expectKw("procedure");
                p.funcoes.add(parseFunc(func, false));
            } else if (acceptKw("native")) {
                if (!checkKw("function") && !checkKw("procedure")) {
                    throw erro("após 'native' esperava 'function' ou 'procedure'", peek().linha());
                }
                boolean func = acceptKw("function");
                p.funcoes.add(parseFunc(func, true));
            } else if (acceptKw("class")) {
                p.classes.add(parseClass());
            } else if (acceptKw("main")) {
                expectSym("(");
                expectSym(")");
                p.funcoes.add(new Ast.FuncDecl(false, "main", List.of(), null, corpo("main", null, null).stmts(), 0));
            } else {
                throw erro("declaração inesperada: '" + peek().texto() + "' — use pixel, var, function, procedure, native, class ou main", peek().linha());
            }
        }
        return p;
    }

    private Ast.PixelDecl parsePixel() {
        int linha = toks.get(pos - 1).linha();
        String nome = ident();
        Token glyph = peek();
        if (!"STR".equals(glyph.tipo())) throw erro("pixel espera um caractere entre aspas", glyph.linha());
        avancar();
        if (glyph.texto().codePointCount(0, glyph.texto().length()) != 1) {
            throw erro("pixel '" + nome + "': use exatamente 1 caractere", glyph.linha());
        }
        int fg = cor(), bg = cor();
        expectSym(";");
        return new Ast.PixelDecl(nome, String.valueOf(glyph.texto().charAt(0)), fg, bg, linha);
    }

    private int cor() {
        Token t = peek();
        if (!"NUM".equals(t.tipo())) throw erro("cor esperada (0..255)", t.linha());
        avancar();
        long n = Long.parseLong(t.texto());
        if (n > 255) throw erro("cor fora da faixa 0..255", t.linha());
        return (int) n;
    }

    private List<Ast.VarDecl> parseVar() {
        int linha = expectKw("var").linha();
        List<String> nomes = new ArrayList<>();
        nomes.add(ident());
        while (acceptSym(",")) nomes.add(ident());
        expectSym(":");
        String tipo = tipo();
        Integer tam = null;
        if (acceptSym("[")) {
            Token t = peek();
            if (!"NUM".equals(t.tipo())) throw erro("tamanho do array deve ser número", t.linha());
            long n = Long.parseLong(t.texto());
            avancar();
            if (n < 1 || n > 100000) throw erro("tamanho de array inválido: " + n, t.linha());
            expectSym("]");
            tam = (int) n;
        }
        Ast.Expr init = null;
        if (acceptSym("=")) {
            if (tam != null) throw erro("arrays não aceitam valor inicial, preencha com um laço", linha);
            init = expr();
        }
        expectSym(";");
        List<Ast.VarDecl> out = new ArrayList<>();
        for (String n : nomes) out.add(new Ast.VarDecl(List.of(n), tipo, init, linha, tam));
        return out;
    }

    private String tipo() {
        Token t = peek();
        if (!"IDENT".equals(t.tipo())) throw erro("tipo esperado", t.linha());
        return avancar().texto();
    }

    private List<Ast.Param> params() {
        List<Ast.Param> out = new ArrayList<>();
        if (!acceptSym(")")) {
            do {
                String nome = ident();
                expectSym(":");
                out.add(new Ast.Param(nome, tipo()));
            } while (acceptSym(","));
            expectSym(")");
        }
        return out;
    }

    private Ast.FuncDecl parseFunc(boolean func, boolean nativa) {
        int linha = peek().linha();
        String nome = ident();
        expectSym("(");
        List<Ast.Param> par = params();
        String retorno = null;
        if (acceptSym("->")) retorno = tipo();
        if (func && retorno == null) throw erro("'function " + nome + "' precisa de '-> tipo'", linha);
        if (!func && retorno != null) throw erro("'procedure " + nome + "' não tem '-> tipo'", linha);
        if (nativa) {
            expectSym(";");
            Ast.FuncDecl f = new Ast.FuncDecl(func, nome, par, retorno, List.of(), linha);
            f.nativa = true;
            return f;
        }
        Ast.FuncDecl f = new Ast.FuncDecl(func, nome, par, retorno,
                corpo(func ? "function" : "procedure", nome, null).stmts(), linha);
        return f;
    }

    private Ast.ClassDecl parseClass() {
        int linha = toks.get(pos - 1).linha();
        String nome = ident();
        Long id = null;
        if (acceptKw("id")) id = numero();
        boolean nomeado = !peek().isSym("{");
        if (!nomeado) expectSym("{");
        List<Ast.VarDecl> campos = new ArrayList<>();
        List<Ast.FuncDecl> metodos = new ArrayList<>();
        while (!(nomeado ? checkKw("end") : peek().isSym("}"))) {
            if (atEnd()) throw erro("classe '" + nome + "' sem fechamento", linha);
            if (checkKw("var")) {
                campos.addAll(parseVar());
            } else if (checkKw("function") || checkKw("procedure")) {
                boolean func = acceptKw("function");
                if (!func) expectKw("procedure");
                Ast.FuncDecl m = parseFunc(func, false);
                m.classe = nome;
                metodos.add(m);
            } else if (acceptKw("native")) {
                boolean func = checkKw("function") ? acceptKw("function") : acceptKw("procedure");
                if (!func && !checkKw("function")) expectKw("procedure");
                Ast.FuncDecl m = parseFunc(func, true);
                m.classe = nome;
                metodos.add(m);
            } else {
                throw erro("membro inesperado em classe: '" + peek().texto() + "'", peek().linha());
            }
        }
        if (nomeado) fechar("class", nome, id); else expectSym("}");
        return new Ast.ClassDecl(nome, campos, metodos, linha);
    }

    // ── blocos e statements ──

    private List<Ast.Stmt> bloco() {
        expectSym("{");
        List<Ast.Stmt> out = new ArrayList<>();
        while (!acceptSym("}")) {
            if (atEnd()) throw erro("bloco sem }", peek().linha());
            out.addAll(stmt());
        }
        return out;
    }

    private List<Ast.Stmt> stmt() {
        Token t = peek();
        if (peek().isSym("{")) return List.of(new Ast.BlockStmt(bloco(), t.linha()));
        if (checkKw("var")) return new ArrayList<>(parseVar());
        if (acceptKw("if")) {
            expectSym("(");
            Ast.Expr cond = expr();
            expectSym(")");
            boolean nomeado = !peek().isSym("{");
            List<Ast.Stmt> entao = nomeado ? corpoAte(true) : bloco();
            List<Ast.Elsif> elifs = new ArrayList<>();
            List<Ast.Stmt> senao = null;
            while (acceptKw("else")) {
                if (acceptKw("if")) {
                    expectSym("(");
                    Ast.Expr c = expr();
                    expectSym(")");
                    elifs.add(new Ast.Elsif(c, nomeado ? corpoAte(true) : bloco()));
                } else {
                    senao = nomeado ? corpoAte(true) : bloco();
                    break;
                }
            }
            if (nomeado) fechar("if", null, null);
            return List.of(new Ast.IfStmt(cond, entao, elifs, senao, t.linha()));
        }
        if (acceptKw("while")) {
            expectSym("(");
            Ast.Expr cond = expr();
            expectSym(")");
            return List.of(new Ast.WhileStmt(cond, corpo("while", null, null).stmts(), t.linha()));
        }
        if (acceptKw("for")) {
            expectSym("(");
            Ast.Stmt ini = null;
            if (!acceptSym(";")) {
                if (checkKw("var")) {
                    List<Ast.VarDecl> vs = parseVar();
                    ini = vs.get(0);
                } else {
                    ini = new Ast.ExprStmt(expr(), t.linha());
                    expectSym(";");
                }
            }
            Ast.Expr cond = null;
            if (!peek().isSym(";")) cond = expr();
            expectSym(";");
            Ast.Expr inc = null;
            if (!peek().isSym(")")) inc = expr();
            expectSym(")");
            return List.of(new Ast.ForStmt(ini, cond, inc, corpo("for", null, null).stmts(), t.linha()));
        }
        if (acceptKw("do")) {
            boolean nomeado = !peek().isSym("{");
            List<Ast.Stmt> corpo = nomeado ? corpoAte(false) : bloco();
            if (nomeado) fechar("do", null, null);
            expectKw("while");
            expectSym("(");
            Ast.Expr cond = expr();
            expectSym(")");
            expectSym(";");
            return List.of(new Ast.DoWhileStmt(corpo, cond, t.linha()));
        }
        if (acceptKw("switch")) {
            expectSym("(");
            Ast.Expr sujeito = expr();
            expectSym(")");
            boolean nomeado = !peek().isSym("{");
            if (!nomeado) expectSym("{");
            List<Ast.CaseArm> bracos = new ArrayList<>();
            while (!(nomeado ? checkKw("end") : peek().isSym("}"))) {
                if (atEnd()) throw erro("switch sem fechamento", t.linha());
                boolean senao;
                Ast.Expr valor;
                if (acceptKw("case")) {
                    senao = false;
                    valor = expr();
                } else if (acceptKw("default")) {
                    senao = true;
                    valor = null;
                } else {
                    throw erro("esperado 'case' ou 'default' no switch", peek().linha());
                }
                expectSym(":");
                List<Ast.Stmt> corpo = new ArrayList<>();
                while (!checkKw("case") && !checkKw("default") && !(nomeado ? checkKw("end") : peek().isSym("}"))) {
                    if (atEnd()) throw erro("switch sem fechamento", t.linha());
                    corpo.addAll(stmt());
                }
                bracos.add(new Ast.CaseArm(valor, senao, corpo));
            }
            if (nomeado) fechar("switch", null, null); else expectSym("}");
            return List.of(new Ast.SwitchStmt(sujeito, bracos, t.linha()));
        }
        if (acceptKw("break")) { expectSym(";"); return List.of(new Ast.BreakStmt(t.linha())); }
        if (acceptKw("continue")) { expectSym(";"); return List.of(new Ast.ContinueStmt(t.linha())); }
        if (acceptKw("return")) {
            Ast.Expr v = peek().isSym(";") ? null : expr();
            expectSym(";");
            return List.of(new Ast.ReturnStmt(v, t.linha()));
        }
        if (acceptKw("print")) {
            Ast.Expr v = expr();
            expectSym(";");
            return List.of(new Ast.PrintStmt(v, t.linha()));
        }
        if (acceptKw("exit")) { expectSym(";"); return List.of(new Ast.ExitStmt(t.linha())); }
        Ast.Expr e = expr();
        expectSym(";");
        return List.of(new Ast.ExprStmt(e, t.linha()));
    }

    // ── expressões ──

    Ast.Expr expr() { return atribuicao(); }

    private Ast.Expr atribuicao() {
        Ast.Expr e = or();
        if (acceptSym("=")) {
            return new Ast.BinaryExpr("=", e, atribuicao(), e.linha);
        }
        for (String op : List.of("+=", "-=", "*=", "/=")) {
            if (acceptSym(op)) {
                String base = op.substring(0, 1);
                Ast.Expr rhs = atribuicao();
                return new Ast.BinaryExpr("=", e, new Ast.BinaryExpr(base, e, rhs, e.linha), e.linha);
            }
        }
        return e;
    }

    private Ast.Expr or() {
        Ast.Expr e = and();
        while (acceptSym("||")) e = new Ast.BinaryExpr("||", e, and(), e.linha);
        return e;
    }

    private Ast.Expr and() {
        Ast.Expr e = igualdade();
        while (acceptSym("&&")) e = new Ast.BinaryExpr("&&", e, igualdade(), e.linha);
        return e;
    }

    private Ast.Expr igualdade() {
        Ast.Expr e = comparacao();
        while (peek().isSym("==") || peek().isSym("!=")) {
            String op = avancar().texto();
            e = new Ast.BinaryExpr(op, e, comparacao(), e.linha);
        }
        return e;
    }

    private Ast.Expr comparacao() {
        Ast.Expr e = adicao();
        while (peek().isSym("<") || peek().isSym("<=") || peek().isSym(">") || peek().isSym(">=")) {
            String op = avancar().texto();
            e = new Ast.BinaryExpr(op, e, adicao(), e.linha);
        }
        return e;
    }

    private Ast.Expr adicao() {
        Ast.Expr e = multiplicacao();
        while (peek().isSym("+") || peek().isSym("-")) {
            String op = avancar().texto();
            e = new Ast.BinaryExpr(op, e, multiplicacao(), e.linha);
        }
        return e;
    }

    private Ast.Expr multiplicacao() {
        Ast.Expr e = unario();
        while (peek().isSym("*") || peek().isSym("/") || peek().isSym("%")) {
            String op = avancar().texto();
            e = new Ast.BinaryExpr(op, e, unario(), e.linha);
        }
        return e;
    }

    private Ast.Expr unario() {
        if (peek().isSym("-")) { Token t = avancar(); return new Ast.UnaryExpr("-", unario(), t.linha()); }
        if (peek().isSym("!")) { Token t = avancar(); return new Ast.UnaryExpr("!", unario(), t.linha()); }
        return primario();
    }

    private Ast.Expr primario() {
        Token t = peek();
        int linha = t.linha();
        Ast.Expr base;
        if ("NUM".equals(t.tipo())) {
            avancar();
            try { base = new Ast.NumLit(Long.parseLong(t.texto()), linha); }
            catch (NumberFormatException ex) { throw erro("número grande demais", linha); }
        } else if ("STR".equals(t.tipo())) {
            avancar();
            base = new Ast.StrLit(t.texto(), linha);
        } else if (checkKw("true") || checkKw("false")) {
            avancar();
            base = new Ast.BoolLit(t.texto().equals("true"), linha);
        } else if (checkKw("new")) {
            avancar();
            String classe = ident();
            List<Ast.Expr> args = new ArrayList<>();
            if (acceptSym("(")) {
                if (!acceptSym(")")) {
                    do { args.add(expr()); } while (acceptSym(","));
                    expectSym(")");
                }
            }
            base = new Ast.NewExpr(classe, args, linha);
        } else if ("IDENT".equals(t.tipo())) {
            String nome = avancar().texto();
            if (acceptSym("(")) {
                List<Ast.Expr> args = new ArrayList<>();
                if (!acceptSym(")")) {
                    do { args.add(expr()); } while (acceptSym(","));
                    expectSym(")");
                }
                base = new Ast.CallExpr(nome, args, linha, null);
            } else {
                base = new Ast.VarExpr(nome, linha);
            }
        } else if (peek().isSym("(")) {
            avancar();
            base = expr();
            expectSym(")");
        } else {
            throw erro("expressão inesperada: '" + t.texto() + "'", linha);
        }

        while (true) {
            if (acceptSym("[")) {
                Ast.Expr idx = expr();
                expectSym("]");
                base = new Ast.IndexExpr(base, idx, linha);
            } else if (acceptSym(".")) {
                Token m = peek();
                if (!"IDENT".equals(m.tipo())) throw erro("nome de membro esperado após '.'", m.linha());
                avancar();
                if (acceptSym("(")) {
                    List<Ast.Expr> args = new ArrayList<>();
                    if (!acceptSym(")")) {
                        do { args.add(expr()); } while (acceptSym(","));
                        expectSym(")");
                    }
                    base = new Ast.CallExpr(m.texto(), args, m.linha(), base);
                } else {
                    base = new Ast.FieldExpr(base, m.texto(), m.linha());
                }
            } else if (acceptSym("++") || acceptSym("--")) {
                // pós incremento: azulejo azulejo — transformado em atribuição
                String op = toks.get(pos - 1).texto();
                base = new Ast.BinaryExpr(op, base, new Ast.NumLit(1, linha), linha);
            } else break;
        }
        return base;
    }
}
