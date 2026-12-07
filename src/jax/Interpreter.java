package jax;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import engine.Pixel;
import engine.Terminal;
import engine.WebTerm;

/** Interpretador da JAX v2. Árvore em cache +.execução na JVM. */
final class Interpreter {

    record PixelVal(String nome, char glyph, int fg, int bg) {
        Pixel toPixel() { return new Pixel(glyph, fg, bg); }
        @Override public String toString() { return "pixel:" + nome; }
    }

    static final class ArrayVal {
        final Object[] itens;
        ArrayVal(int tamanho, Object preenchimento) {
            itens = new Object[tamanho];
            java.util.Arrays.fill(itens, preenchimento);
        }
        @Override public String toString() { return "array[" + itens.length + "]"; }
    }

    static final class ObjVal {
        final String classe;
        final LinkedHashMap<String, Object> campos = new LinkedHashMap<>();
        ObjVal(String classe) { this.classe = classe; }
        @Override public String toString() {
            StringBuilder sb = new StringBuilder(classe).append('{');
            boolean primeiro = true;
            for (var e : campos.entrySet()) {
                if (!primeiro) sb.append(", ");
                primeiro = false;
                sb.append(e.getKey()).append('=').append(asString(e.getValue()));
            }
            return sb.append('}').toString();
        }
    }

    private final Ast.Program programa;
    private final JaxScreen tela;
    private final Map<String, Ast.FuncDecl> funcs = new HashMap<>();
    private final Map<String, Ast.ClassDecl> classes = new LinkedHashMap<>();
    private final Map<String, Method> nativas;
    private final ArrayDeque<Map<String, Object>> escopos = new ArrayDeque<>();
    private final ArrayDeque<Map<String, Object>> camposAtuais = new ArrayDeque<>();
    private int profundidade = 0;

    private static final int MAX_PROFUNDIDADE = 200;

    private static final Set<String> BUILTINS = Set.of(
            "cls", "set", "draw", "text", "hud", "key", "wait",
            "random", "len", "abs", "min", "max", "webterm");

    private static final class SinalRetorno extends RuntimeException {
        final Object valor;
        SinalRetorno(Object v) { super(null, null, false, false); this.valor = v; }
    }
    private static final class SinalExit extends RuntimeException {
        SinalExit() { super(null, null, false, false); }
    }
    private static final class SinalBreak extends RuntimeException {
        SinalBreak() { super(null, null, false, false); }
    }
    private static final class SinalContinue extends RuntimeException {
        SinalContinue() { super(null, null, false, false); }
    }

    Interpreter(Ast.Program programa, JaxScreen tela) { this(programa, tela, Map.of()); }

    Interpreter(Ast.Program programa, JaxScreen tela, Map<String, Method> nativas) {
        this.programa = programa;
        this.tela = tela;
        this.nativas = nativas != null ? nativas : Map.of();
    }

    void run() {
        Map<String, Object> globais = new HashMap<>();
        for (Ast.PixelDecl pd : programa.pixels) {
            if (globais.putIfAbsent(chave(pd.nome), new PixelVal(pd.nome, pd.glyph.charAt(0), pd.fg, pd.bg)) != null) {
                throw new JaxException("pixel duplicado: " + pd.nome, pd.linha);
            }
        }
        globais.put(chave("key_none"), 0L);
        globais.put(chave("key_up"), (long) Terminal.KEY_UP);
        globais.put(chave("key_down"), (long) Terminal.KEY_DOWN);
        globais.put(chave("key_left"), (long) Terminal.KEY_LEFT);
        globais.put(chave("key_right"), (long) Terminal.KEY_RIGHT);
        globais.put(chave("key_enter"), (long) Terminal.KEY_ENTER);
        globais.put(chave("key_space"), (long) Terminal.KEY_SPACE);

        for (Ast.ClassDecl c : programa.classes) {
            if (classes.putIfAbsent(c.nome, c) != null) throw new JaxException("classe duplicada: " + c.nome, c.linha);
        }
        for (Ast.FuncDecl f : programa.funcoes) {
            if (BUILTINS.contains(f.nome)) throw new JaxException("'" + f.nome + "' é reservado do motor", f.linha);
            if (funcs.putIfAbsent(f.nome, f) != null) {
                throw new JaxException("função/procedimento duplicado: " + f.nome, f.linha);
            }
        }
        escopos.push(globais);
        for (Ast.VarDecl v : programa.globais) declaraVar(v);

        Ast.FuncDecl main = funcs.get("main");
        if (main == null) throw new JaxException("programa sem 'main()' — ponto de entrada obrigatório", 1);
        try {
            chamar(main, List.of(), 0, null);
        } catch (SinalExit | SinalRetorno fim) {
            // fim normal
        } catch (SinalBreak | SinalContinue s) {
            throw new JaxException("break/continue fora de um laço", 1);
        }
    }

    // ── escopo ──

    private static String chave(String nome) { return nome.toUpperCase(java.util.Locale.ROOT); }

    private void escopoPush(Map<String, Object> m) { escopos.push(m); }
    private void escopoPop() { escopos.pop(); }
    private void camposPush(Map<String, Object> m) { camposAtuais.push(m); }
    private void camposPop() { camposAtuais.pop(); }

    private void declaraVar(Ast.VarDecl decl) {
        Map<String, Object> topo = escopos.peek();
        for (String nome : decl.nomes) {
            String k = chave(nome);
            if (topo.containsKey(k)) throw new JaxException("variável já declarada: " + nome, decl.linha);
            if (decl.tamanhoArray != null) topo.put(k, new ArrayVal(decl.tamanhoArray, valorPadrao(decl.tipo)));
            else topo.put(k, decl.valorInicial != null ? eval(decl.valorInicial) : valorPadrao(decl.tipo));
        }
    }

    private Object valorPadrao(String tipo) {
        return switch (tipo) {
            case "int" -> 0L;
            case "string" -> "";
            case "bool" -> false;
            default -> null; // classes: use new
        };
    }

    private Object buscarVar(String nome, int linha) {
        String k = chave(nome);
        int i = 0, ultimo = escopos.size() - 1;
        for (Map<String, Object> e : escopos) {
            if (i++ == ultimo) break;
            if (e.containsKey(k)) return e.get(k);
        }
        for (Map<String, Object> c : camposAtuais) if (c.containsKey(k)) return c.get(k);
        Map<String, Object> globais = escopos.peekLast();
        if (globais.containsKey(k)) return globais.get(k);
        throw new JaxException("variável não declarada: '" + nome + "' (declare com var)", linha);
    }

    private void atribuirVar(String nome, Object valor, int linha) {
        String k = chave(nome);
        int i = 0, ultimo = escopos.size() - 1;
        for (Map<String, Object> e : escopos) {
            if (i++ == ultimo) break;
            if (e.containsKey(k)) { e.put(k, valor); return; }
        }
        for (Map<String, Object> c : camposAtuais) if (c.containsKey(k)) { c.put(k, valor); return; }
        Map<String, Object> globais = escopos.peekLast();
        if (globais.containsKey(k)) { globais.put(k, valor); return; }
        throw new JaxException("variável não declarada: '" + nome + "'", linha);
    }

    private void atribuirAlvo(Ast.Expr alvo, Object valor, int linha) {
        if (alvo instanceof Ast.VarExpr v) { atribuirVar(v.nome, valor, linha); return; }
        if (alvo instanceof Ast.IndexExpr ix) {
            Object base = eval(ix.alvo);
            if (!(base instanceof ArrayVal arr)) throw new JaxException("só arrays podem ser indexados", linha);
            long idx = asLong(eval(ix.indice), linha);
            if (idx < 0 || idx >= arr.itens.length) {
                throw new JaxException("índice " + idx + " fora dos limites (0.." + (arr.itens.length - 1) + ")", linha);
            }
            arr.itens[(int) idx] = valor;
            return;
        }
        if (alvo instanceof Ast.FieldExpr f) {
            ObjVal obj = asObj(eval(f.objeto), linha);
            String k = chave(f.nome);
            if (!obj.campos.containsKey(k)) {
                throw new JaxException("objeto " + obj.classe + " não tem campo '" + f.nome + "'", linha);
            }
            obj.campos.put(k, valor);
            return;
        }
        throw new JaxException("lado esquerdo inválido para atribuição", linha);
    }

    private static ObjVal asObj(Object v, int linha) {
        if (v instanceof ObjVal o) return o;
        throw new JaxException("esperado objeto, encontrei " + descreve(v), linha);
    }

    // ── objetos ──

    private ObjVal novoObjeto(Ast.NewExpr novo, int linha) {
        Ast.ClassDecl cd = classes.get(novo.classe);
        if (cd == null) throw new JaxException("classe desconhecida: '" + novo.classe + "'", linha);
        ObjVal obj = new ObjVal(cd.nome);
        for (Ast.VarDecl campo : cd.campos) {
            for (String nome : campo.nomes) {
                String k = chave(nome);
                obj.campos.put(k, campo.tamanhoArray != null
                        ? new ArrayVal(campo.tamanhoArray, valorPadrao(campo.tipo)) : valorPadrao(campo.tipo));
            }
        }
        camposPush(obj.campos);
        try {
            for (Ast.VarDecl campo : cd.campos) {
                if (campo.valorInicial != null && campo.tamanhoArray == null) {
                    Object v = eval(campo.valorInicial);
                    for (String nome : campo.nomes) obj.campos.put(chave(nome), v);
                }
            }
        } finally { camposPop(); }

        Ast.FuncDecl init = null;
        for (Ast.FuncDecl m : cd.metodos) if (m.nome.equals("init")) { init = m; break; }
        if (init != null) {
            List<Object> args = avaliarArgs(novo.args, linha);
            chamar(init, args, linha, obj);
        } else if (!novo.args.isEmpty()) {
            throw new JaxException("classe '" + cd.nome + "' não tem 'procedure init(...)'", linha);
        }
        return obj;
    }

    // ── funções, métodos e nativas ──

    private List<Object> avaliarArgs(List<Ast.Expr> args, int linha) {
        List<Object> out = new ArrayList<>(args.size());
        for (Ast.Expr a : args) out.add(eval(a));
        return out;
    }

    private Object chamar(Ast.FuncDecl f, List<Object> args, int linha, ObjVal receiver) {
        if (++profundidade > MAX_PROFUNDIDADE) {
            throw new JaxException("recursão profunda demais (limite " + MAX_PROFUNDIDADE + ")", linha);
        }
        if (args.size() != f.params.size()) {
            throw new JaxException("'" + f.nome + "' espera " + f.params.size()
                    + " argumento(s), recebeu " + args.size(), linha);
        }
        if (f.nativa) {
            try { return chamarNativa(f, args, linha); }
            finally { profundidade--; }
        }
        Map<String, Object> escopo = new HashMap<>();
        for (int i = 0; i < f.params.size(); i++) escopo.put(chave(f.params.get(i).nome()), args.get(i));
        if (receiver != null) { escopo.put(chave("self"), receiver); escopo.put(chave("this"), receiver); }
        escopoPush(escopo);
        if (receiver != null) camposPush(receiver.campos);
        try {
            executarBloco(f.corpo);
            if (f.ehFuncao) throw new JaxException("function '" + f.nome + "' terminou sem return", f.linha);
            return null;
        } catch (SinalRetorno s) {
            if (f.ehFuncao) {
                if (s.valor == null) throw new JaxException("return sem valor em function '" + f.nome + "'", f.linha);
                return s.valor;
            }
            return null;
        } finally {
            if (receiver != null) camposPop();
            escopoPop();
            profundidade--;
        }
    }

    static String chaveNativa(Ast.FuncDecl f) {
        return f.classe != null ? chave(f.classe) + "." + chave(f.nome) : chave(f.nome);
    }

    private Object chamarNativa(Ast.FuncDecl f, List<Object> args, int linha) {
        String k = chaveNativa(f);
        Method m = nativas.get(k);
        if (m == null) {
            throw new JaxException("nativa '" + k + "' sem biblioteca vinculada (jaxc --add <bib> in <projeto>)", linha);
        }
        Class<?>[] params = m.getParameterTypes();
        Object[] chamada = new Object[params.length];
        for (int i = 0; i < params.length; i++) chamada[i] = paraJava(args.get(i), params[i], linha);
        try {
            Object r = m.invoke(null, chamada);
            Class<?> ret = m.getReturnType();
            if (ret == void.class) return null;
            if (ret == boolean.class || ret == Boolean.class) return (Boolean) r;
            if (Number.class.isAssignableFrom(ret) || ret.isPrimitive()) return ((Number) r).longValue();
            if (ret == String.class) return (String) r;
            throw new JaxException("retorno não suportado na nativa '" + k + "': " + ret.getName(), linha);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable c = e.getCause();
            throw new JaxException("erro na nativa '" + k + "': " + (c != null ? c.getMessage() : e.getMessage()), linha);
        } catch (ReflectiveOperationException e) {
            throw new JaxException("chamada nativa '" + k + "' falhou: " + e.getMessage(), linha);
        }
    }

    private static Object paraJava(Object v, Class<?> alvo, int linha) {
        if (alvo == long.class || alvo == Long.class) return asLong(v, linha);
        if (alvo == int.class || alvo == Integer.class) return (int) asLong(v, linha);
        if (alvo == short.class || alvo == Short.class) return (short) asLong(v, linha);
        if (alvo == byte.class || alvo == Byte.class) return (byte) asLong(v, linha);
        if (alvo == boolean.class || alvo == Boolean.class) {
            return v instanceof Boolean b ? b : asLong(v, linha) != 0;
        }
        if (alvo == String.class) return asString(v);
        throw new JaxException("parâmetro não suportado em nativa: " + alvo.getSimpleName(), linha);
    }

    // ── statements ──

    private void executarBloco(List<Ast.Stmt> stmts) {
        escopoPush(new HashMap<>());
        try {
            for (Ast.Stmt s : stmts) executar(s);
        } finally { escopoPop(); }
    }

    private void executar(Ast.Stmt s) {
        int linha = s.linha;
        if (s instanceof Ast.VarDecl v) declaraVar(v);
        else if (s instanceof Ast.BlockStmt b) executarBloco(b.corpo);
        else if (s instanceof Ast.ExprStmt e) eval(e.expr);
        else if (s instanceof Ast.PrintStmt p) { System.out.println(valorString(eval(p.valor))); System.out.flush(); }
        else if (s instanceof Ast.ReturnStmt r) {
            if (r.valor == null) throw new SinalRetorno(null);
            throw new SinalRetorno(eval(r.valor));
        }
        else if (s instanceof Ast.BreakStmt) throw new SinalBreak();
        else if (s instanceof Ast.ContinueStmt) throw new SinalContinue();
        else if (s instanceof Ast.ExitStmt) throw new SinalExit();
        else if (s instanceof Ast.IfStmt i) executarIf(i);
        else if (s instanceof Ast.WhileStmt w) {
            while (verdadeiro(eval(w.cond), linha)) {
                try { executarBloco(w.corpo); }
                catch (SinalBreak b) { break; }
                catch (SinalContinue c) { /* próxima iteração */ }
            }
        }
        else if (s instanceof Ast.DoWhileStmt d) {
            do {
                try { executarBloco(d.corpo); }
                catch (SinalBreak b) { break; }
                catch (SinalContinue c) { /* verifica condição */ }
            } while (verdadeiro(eval(d.cond), linha));
        }
        else if (s instanceof Ast.ForStmt f) {
            escopoPush(new HashMap<>());
            try {
                if (f.inicial != null) executar(f.inicial);
                while (f.cond == null || verdadeiro(eval(f.cond), linha)) {
                    try { executarBloco(f.corpo); }
                    catch (SinalBreak b) { break; }
                    catch (SinalContinue c) { /* incremento abaixo */ }
                    if (f.incremento != null) eval(f.incremento);
                }
            } finally { escopoPop(); }
        }
        else if (s instanceof Ast.SwitchStmt sw) {
            Object alvo = eval(sw.sujeito);
            boolean achou = false;
            for (Ast.CaseArm arm : sw.bracos) {
                if (!arm.senao()) {
                    if (achou || !igual(alvo, eval(arm.valor()))) continue;
                    achou = true;
                } else if (achou) {
                    continue; // default só roda se nenhum case casou
                }
                try { executarBloco(arm.corpo()); }
                catch (SinalBreak b) { }
                if (arm.senao() || achou) break;
            }
        }
        else throw new JaxException("statement desconhecido", linha);
    }

    private void executarIf(Ast.IfStmt i) {
        if (verdadeiro(eval(i.cond), i.linha)) { executarBloco(i.entao); return; }
        for (Ast.Elsif e : i.senaoSe) {
            if (verdadeiro(e.cond(), i.linha)) { executarBloco(e.corpo()); return; }
        }
        if (i.senao != null) executarBloco(i.senao);
    }

    // ── expressões ──

    private Object eval(Ast.Expr e) {
        if (e instanceof Ast.NumLit n) return n.valor;
        if (e instanceof Ast.StrLit s) return s.valor;
        if (e instanceof Ast.BoolLit b) return b.valor;
        if (e instanceof Ast.VarExpr v) return buscarVar(v.nome, e.linha);
        if (e instanceof Ast.FieldExpr f) {
            ObjVal obj = asObj(eval(f.objeto), e.linha);
            String k = chave(f.nome);
            if (!obj.campos.containsKey(k)) throw new JaxException("objeto " + obj.classe + " não tem campo '" + f.nome + "'", e.linha);
            return obj.campos.get(k);
        }
        if (e instanceof Ast.NewExpr n) return novoObjeto(n, e.linha);
        if (e instanceof Ast.IndexExpr ix) {
            Object base = eval(ix.alvo);
            if (!(base instanceof ArrayVal arr)) throw new JaxException("só arrays podem ser indexados", e.linha);
            long idx = asLong(eval(ix.indice), e.linha);
            if (idx < 0 || idx >= arr.itens.length) {
                throw new JaxException("índice " + idx + " fora dos limites (0.." + (arr.itens.length - 1) + ")", e.linha);
            }
            return arr.itens[(int) idx];
        }
        if (e instanceof Ast.UnaryExpr u) {
            Object v = eval(u.expr);
            return switch (u.op) {
                case "-" -> -asLong(v, e.linha);
                case "!" -> !verdadeiro(v, e.linha);
                default -> throw new JaxException("operador desconhecido: " + u.op, e.linha);
            };
        }
        if (e instanceof Ast.BinaryExpr b) return binary(b);
        if (e instanceof Ast.CallExpr c) return chamarFuncao(c);
        throw new JaxException("expressão desconhecida", e.linha);
    }

    private Object binary(Ast.BinaryExpr b) {
        String op = b.op;
        if (op.equals("=")) {
            Object valor = eval(b.dir);
            atribuirAlvo(b.esq, valor, b.linha);
            return valor;
        }
        if (op.equals("++") || op.equals("--")) {
            long v = asLong(eval(b.esq), b.linha) + (op.equals("++") ? 1 : -1);
            atribuirAlvo(b.esq, v, b.linha);
            return v;
        }
        if (op.equals("&&")) {
            if (!verdadeiro(eval(b.esq), b.linha)) return false;
            return verdadeiro(eval(b.dir), b.linha);
        }
        if (op.equals("||")) {
            if (verdadeiro(eval(b.esq), b.linha)) return true;
            return verdadeiro(eval(b.dir), b.linha);
        }
        Object l = eval(b.esq);
        Object r = eval(b.dir);
        switch (op) {
            case "+" -> {
                if (l instanceof String || r instanceof String) return asString(l) + asString(r);
                return asLong(l, b.linha) + asLong(r, b.linha);
            }
            case "-" -> { return asLong(l, b.linha) - asLong(r, b.linha); }
            case "*" -> { return asLong(l, b.linha) * asLong(r, b.linha); }
            case "/" -> {
                long d = asLong(r, b.linha);
                if (d == 0) throw new JaxException("divisão por zero", b.linha);
                return asLong(l, b.linha) / d;
            }
            case "%" -> {
                long d = asLong(r, b.linha);
                if (d == 0) throw new JaxException("resto da divisão por zero", b.linha);
                return asLong(l, b.linha) % d;
            }
            case "==" -> { return igual(l, r); }
            case "!=" -> { return !igual(l, r); }
            case "<" -> { return comparar(l, r, b.linha) < 0; }
            case "<=" -> { return comparar(l, r, b.linha) <= 0; }
            case ">" -> { return comparar(l, r, b.linha) > 0; }
            case ">=" -> { return comparar(l, r, b.linha) >= 0; }
            default -> throw new JaxException("operador desconhecido: " + op, b.linha);
        }
    }

    private Object chamarFuncao(Ast.CallExpr c) {
        List<Object> args = avaliarArgs(c.args, c.linha);
        if (c.objeto != null) {
            ObjVal obj = asObj(eval(c.objeto), c.linha);
            Ast.ClassDecl cd = classes.get(obj.classe);
            if (cd != null) {
                for (Ast.FuncDecl m : cd.metodos) {
                    if (m.nome.equals(c.nome)) {
                        Object r = chamar(m, args, c.linha, obj);
                        return r == null ? Boolean.FALSE : r;
                    }
                }
            }
            throw new JaxException("objeto " + obj.classe + " não tem método '" + c.nome + "'", c.linha);
        }
        if (BUILTINS.contains(c.nome)) return builtin(c.nome, args, c.linha);
        Ast.FuncDecl f = funcs.get(c.nome);
        if (f == null) throw new JaxException("função desconhecida: '" + c.nome + "'", c.linha);
        Object r = chamar(f, args, c.linha, null);
        return r == null ? Boolean.FALSE : r;
    }

    // ── builtins do motor (minúsculos) ──

    private Object builtin(String nome, List<Object> args, int linha) {
        switch (nome) {
            case "cls" -> {
                Pixel p = null;
                if (args.size() == 1) p = pixelDe(args.get(0), linha).toPixel();
                else if (!args.isEmpty()) throw new JaxException("cls([pixel])", linha);
                tela.cls(p);
            }
            case "set" -> {
                aridade(args, 3, "set(x, y, pixel)", linha);
                tela.setPixel(asLong(args.get(0), linha), asLong(args.get(1), linha), pixelDe(args.get(2), linha).toPixel());
            }
            case "draw" -> { aridade(args, 0, "draw()", linha); tela.draw(); }
            case "text" -> {
                if (args.size() < 3 || args.size() > 4) throw new JaxException("text(x, y, texto [, cor])", linha);
                long fg = args.size() == 4 ? asLong(args.get(3), linha) : 252;
                tela.texto(asLong(args.get(0), linha), asLong(args.get(1), linha), asString(args.get(2)), fg);
            }
            case "hud" -> {
                aridade(args, 2, "hud(linha, texto)", linha);
                tela.hud(asLong(args.get(0), linha), asString(args.get(1)));
            }
            case "key" -> {
                aridade(args, 0, "key()", linha);
                Integer k = Terminal.lerTeclaAgora();
                return k == null ? 0L : k.longValue();
            }
            case "wait" -> {
                aridade(args, 1, "wait(ms)", linha);
                long ms = Math.max(0, Math.min(60000, asLong(args.get(0), linha)));
                try { Thread.sleep(ms); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            case "random" -> {
                if (args.size() == 1) {
                    long n = asLong(args.get(0), linha);
                    if (n <= 0) throw new JaxException("random(n) exige n > 0", linha);
                    return Math.floorMod(java.util.concurrent.ThreadLocalRandom.current().nextLong(), n);
                } else if (args.size() == 2) {
                    long a = asLong(args.get(0), linha), b = asLong(args.get(1), linha);
                    if (b <= a) throw new JaxException("random(a, b) exige b > a", linha);
                    return a + Math.floorMod(java.util.concurrent.ThreadLocalRandom.current().nextLong(), b - a);
                }
                throw new JaxException("random(n) ou random(a, b)", linha);
            }
            case "len" -> {
                aridade(args, 1, "len(texto ou array)", linha);
                if (args.get(0) instanceof ArrayVal a) return (long) a.itens.length;
                return (long) asString(args.get(0)).length();
            }
            case "abs" -> { aridade(args, 1, "abs(n)", linha); return Math.abs(asLong(args.get(0), linha)); }
            case "min" -> { aridade(args, 2, "min(a, b)", linha); return Math.min(asLong(args.get(0), linha), asLong(args.get(1), linha)); }
            case "max" -> { aridade(args, 2, "max(a, b)", linha); return Math.max(asLong(args.get(0), linha), asLong(args.get(1), linha)); }
            case "webterm" -> {
                if (args.size() > 1) throw new JaxException("webterm([porta])", linha);
                int porta = args.isEmpty() ? 8123 : (int) asLong(args.get(0), linha);
                if (porta < 1 || porta > 65535) throw new JaxException("webterm: porta inválida: " + porta, linha);
                try { WebTerm.iniciar(porta); }
                catch (java.io.IOException e) { throw new JaxException("webterm: " + e.getMessage(), linha); }
                return (long) WebTerm.porta();
            }
            default -> throw new JaxException("builtin desconhecido: " + nome, linha);
        }
        return null;
    }

    private void aridade(List<Object> args, int n, String assinatura, int linha) {
        if (args.size() != n) throw new JaxException("uso: " + assinatura, linha);
    }

    // ── coerções ──

    private static long asLong(Object v, int linha) {
        if (v instanceof Long l) return l;
        if (v instanceof Boolean b) return b ? 1 : 0;
        if (v instanceof String s) {
            try { return Long.parseLong(s.trim()); }
            catch (NumberFormatException e) { throw new JaxException("'" + s + "' não é número", linha); }
        }
        throw new JaxException("esperado número, encontrei " + descreve(v), linha);
    }

    private static String asString(Object v) {
        if (v == null) return "null";
        if (v instanceof Boolean b) return b ? "true" : "false";
        if (v instanceof ArrayVal a) return "<array[" + a.itens.length + "]>";
        return v.toString();
    }

    private static boolean verdadeiro(Object v, int linha) {
        if (v instanceof Boolean b) return b;
        if (v instanceof Long l) return l != 0;
        if (v instanceof String s) return !s.isEmpty();
        if (v instanceof PixelVal || v instanceof ObjVal || v instanceof ArrayVal) return true;
        throw new JaxException("condição booleana esperada", linha);
    }

    private static int comparar(Object a, Object b, int linha) {
        if (a instanceof Long la && b instanceof Long lb) return Long.compare(la, lb);
        if (a instanceof String sa && b instanceof String sb) return sa.compareTo(sb);
        throw new JaxException("não é possível comparar " + descreve(a) + " e " + descreve(b), linha);
    }

    private static boolean igual(Object a, Object b) {
        if (a instanceof Number && b instanceof Number) return ((Number) a).longValue() == ((Number) b).longValue();
        return java.util.Objects.equals(a, b);
    }

    private static PixelVal pixelDe(Object v, int linha) {
        if (v instanceof PixelVal p) return p;
        throw new JaxException("esperado pixel, encontrei " + descreve(v), linha);
    }

    private static String valorString(Object v) { return asString(v); }

    private static String descreve(Object v) {
        if (v == null) return "nada";
        if (v instanceof String) return "texto";
        if (v instanceof Long) return "número";
        if (v instanceof Boolean) return "booleano";
        if (v instanceof PixelVal) return "pixel";
        if (v instanceof ArrayVal) return "array";
        if (v instanceof ObjVal o) return "objeto " + o.classe;
        return v.getClass().getSimpleName();
    }
}
