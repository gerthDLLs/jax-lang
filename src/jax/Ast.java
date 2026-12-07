package jax;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** Árvore sintática da JAX v2. Todos os nós são serializáveis para o cache. */
public final class Ast {
    private Ast() {}

    public abstract static class Stmt implements Serializable {
        public int linha;
    }
    public abstract static class Expr implements Serializable {
        public int linha;
    }

    public static final class PixelDecl implements Serializable {
        public final String nome, glyph;
        public final int fg, bg, linha;
        public PixelDecl(String nome, String glyph, int fg, int bg, int linha) {
            this.nome = nome; this.glyph = glyph; this.fg = fg; this.bg = bg; this.linha = linha;
        }
    }

    public static final class VarDecl extends Stmt {
        public final List<String> nomes;
        public final String tipo;
        public final Expr valorInicial;
        public final Integer tamanhoArray;
        public VarDecl(List<String> nomes, String tipo, Expr valorInicial, int linha, Integer tamanhoArray) {
            this.nomes = nomes; this.tipo = tipo; this.valorInicial = valorInicial;
            this.tamanhoArray = tamanhoArray; this.linha = linha;
        }
    }

    public record Param(String nome, String tipo) implements Serializable {}

    public static final class FuncDecl implements Serializable {
        public final boolean ehFuncao;
        public final String nome;
        public final List<Param> params;
        public final String tipoRetorno;
        public final List<Stmt> corpo;
        public final int linha;
        public String classe;
        public boolean nativa;
        public FuncDecl(boolean ehFuncao, String nome, List<Param> params, String tipoRetorno,
                        List<Stmt> corpo, int linha) {
            this.ehFuncao = ehFuncao; this.nome = nome; this.params = params;
            this.tipoRetorno = tipoRetorno; this.corpo = corpo; this.linha = linha;
        }
    }

    public static final class ClassDecl implements Serializable {
        public final String nome;
        public final List<VarDecl> campos;
        public final List<FuncDecl> metodos;
        public final int linha;
        public ClassDecl(String nome, List<VarDecl> campos, List<FuncDecl> metodos, int linha) {
            this.nome = nome; this.campos = campos; this.metodos = metodos; this.linha = linha;
        }
    }

    public static final class Program implements Serializable {
        public String nome;
        public final List<PixelDecl> pixels = new ArrayList<>();
        public final List<VarDecl> globais = new ArrayList<>();
        public final List<FuncDecl> funcoes = new ArrayList<>();
        public final List<ClassDecl> classes = new ArrayList<>();
    }

    // ── statements ──

    public static final class BlockStmt extends Stmt {
        public final List<Stmt> corpo;
        public BlockStmt(List<Stmt> corpo, int linha) { this.corpo = corpo; this.linha = linha; }
    }

    public static final class AssignStmt extends Stmt {
        public final Expr alvo, valor;
        public AssignStmt(Expr alvo, Expr valor, int linha) { this.alvo = alvo; this.valor = valor; this.linha = linha; }
    }
    public static final class ExprStmt extends Stmt {
        public final Expr expr;
        public ExprStmt(Expr expr, int linha) { this.expr = expr; this.linha = linha; }
    }
    public static final class PrintStmt extends Stmt {
        public final Expr valor;
        public PrintStmt(Expr valor, int linha) { this.valor = valor; this.linha = linha; }
    }
    public static final class ReturnStmt extends Stmt {
        public final Expr valor;
        public ReturnStmt(Expr valor, int linha) { this.valor = valor; this.linha = linha; }
    }
    public static final class BreakStmt extends Stmt { public BreakStmt(int linha) { this.linha = linha; } }
    public static final class ContinueStmt extends Stmt { public ContinueStmt(int linha) { this.linha = linha; } }
    public static final class ExitStmt extends Stmt { public ExitStmt(int linha) { this.linha = linha; } }

    public record Elsif(Expr cond, List<Stmt> corpo) implements Serializable {}

    public static final class IfStmt extends Stmt {
        public final Expr cond;
        public final List<Stmt> entao;
        public final List<Elsif> senaoSe;
        public final List<Stmt> senao;
        public IfStmt(Expr cond, List<Stmt> entao, List<Elsif> senaoSe, List<Stmt> senao, int linha) {
            this.cond = cond; this.entao = entao; this.senaoSe = senaoSe; this.senao = senao; this.linha = linha;
        }
    }

    public static final class WhileStmt extends Stmt {
        public final Expr cond;
        public final List<Stmt> corpo;
        public WhileStmt(Expr cond, List<Stmt> corpo, int linha) { this.cond = cond; this.corpo = corpo; this.linha = linha; }
    }

    public static final class ForStmt extends Stmt {
        public final Stmt inicial;
        public final Expr cond;
        public final Expr incremento;
        public final List<Stmt> corpo;
        public ForStmt(Stmt inicial, Expr cond, Expr incremento, List<Stmt> corpo, int linha) {
            this.inicial = inicial; this.cond = cond; this.incremento = incremento; this.corpo = corpo; this.linha = linha;
        }
    }

    public static final class DoWhileStmt extends Stmt {
        public final List<Stmt> corpo;
        public final Expr cond;
        public DoWhileStmt(List<Stmt> corpo, Expr cond, int linha) { this.corpo = corpo; this.cond = cond; this.linha = linha; }
    }

    public record CaseArm(Expr valor, boolean senao, List<Stmt> corpo) implements Serializable {}

    public static final class SwitchStmt extends Stmt {
        public final Expr sujeito;
        public final List<CaseArm> bracos;
        public SwitchStmt(Expr sujeito, List<CaseArm> bracos, int linha) {
            this.sujeito = sujeito; this.bracos = bracos; this.linha = linha;
        }
    }

    // ── expressões ──

    public static final class NumLit extends Expr {
        public final long valor;
        public NumLit(long valor, int linha) { this.valor = valor; this.linha = linha; }
    }
    public static final class StrLit extends Expr {
        public final String valor;
        public StrLit(String valor, int linha) { this.valor = valor; this.linha = linha; }
    }
    public static final class BoolLit extends Expr {
        public final boolean valor;
        public BoolLit(boolean valor, int linha) { this.valor = valor; this.linha = linha; }
    }
    public static final class VarExpr extends Expr {
        public final String nome;
        public VarExpr(String nome, int linha) { this.nome = nome; this.linha = linha; }
    }
    public static final class BinaryExpr extends Expr {
        public final String op;
        public final Expr esq, dir;
        public BinaryExpr(String op, Expr esq, Expr dir, int linha) { this.op = op; this.esq = esq; this.dir = dir; this.linha = linha; }
    }
    public static final class UnaryExpr extends Expr {
        public final String op;
        public final Expr expr;
        public UnaryExpr(String op, Expr expr, int linha) { this.op = op; this.expr = expr; this.linha = linha; }
    }
    public static final class CallExpr extends Expr {
        public final String nome;
        public final List<Expr> args;
        public final Expr objeto;
        public CallExpr(String nome, List<Expr> args, int linha, Expr objeto) {
            this.nome = nome; this.args = args; this.objeto = objeto; this.linha = linha;
        }
    }
    public static final class FieldExpr extends Expr {
        public final Expr objeto;
        public final String nome;
        public FieldExpr(Expr objeto, String nome, int linha) { this.objeto = objeto; this.nome = nome; this.linha = linha; }
    }
    public static final class IndexExpr extends Expr {
        public final Expr alvo, indice;
        public IndexExpr(Expr alvo, Expr indice, int linha) { this.alvo = alvo; this.indice = indice; this.linha = linha; }
    }
    public static final class NewExpr extends Expr {
        public final String classe;
        public final List<Expr> args;
        public NewExpr(String classe, List<Expr> args, int linha) { this.classe = classe; this.args = args; this.linha = linha; }
    }
}
