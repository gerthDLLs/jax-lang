package jax;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import engine.Terminal;
import diagnostico.Diagnosticos;

/** jaxc — comando de linha para criar, registrar, vincular e executar projetos JAX. */
public final class Jaxc {

    private final Registry registry = new Registry();
    private static final Pattern NOME = Pattern.compile("[a-z0-9_.-]+");
    private boolean rawXml;
    private String ultimoArquivo;

    public static void main(String[] args) {
        System.exit(new Jaxc().executar(args));
    }

    int executar(String[] args0) {
        List<String> lista = new ArrayList<>();
        for (String a : args0) {
            if (a.equals("--diagnostico=xml") || a.equals("--raw-xml")) rawXml = true;
            else lista.add(a);
        }
        args0 = lista.toArray(new String[0]);
        if (args0.length == 1 && args0[0].equals("--demo-diagnostico")) {
            System.out.println("=== esqueleto xml cru ===");
            System.out.println(Diagnosticos.EXEMPLO_XML);
            System.out.println("=== terminal ansi 256 ===");
            try { System.out.println(Diagnosticos.renderizar(Diagnosticos.EXEMPLO_XML)); }
            catch (Exception e) { System.err.println(e.getMessage()); }
            return 0;
        }
        String[] args = args0;
        if (args.length == 0 || args[0].equals("--help") || args[0].equals("-h")) {
            uso();
            return 0;
        }
        try {
            switch (args[0]) {
                case "--check": exigirArgs(args, 2, "jaxc --check <arquivo.jax>"); checar(args[1]); return 0;
                case "--apply": return aplicar(args);
                case "--add": return adicionar(args);
                case "--remove": exigirArgs(args, 2, "jaxc --remove <nome>"); return remover(args[1]);
                case "--list": listar(); return 0;
                case "--version": System.out.println("jaxc 2.0.1 — motor jax (c-like, minusculas, cache de ast)"); return 0;
                default:
                    String alvo = args[0];
                    if (alvo.endsWith(".jax") || Files.isRegularFile(resolverArquivo(alvo))) {
                        return rodarArquivo(alvo);
                    }
                    return rodarProjeto(alvo);
            }
        } catch (JaxException e) {
            imprimirErro(e);
            return 1;
        } catch (IOException e) {
            System.err.println("erro de I/O: " + e.getMessage());
            return 1;
        }
    }

    // ──────────────── --apply / --add / --remove / --list ────────────────

    private int aplicar(String[] args) throws IOException {
        if (args.length < 2) throw new JaxException("uso: jaxc --apply local://caminho/ganemanifest.yaml [as <nome>]", 0);
        String url = args[1];
        if (!url.startsWith("local://")) {
            throw new JaxException("só URLs local:// são suportadas por enquanto: " + url, 0);
        }
        String nome = null;
        if (args.length >= 4 && args[2].equals("as")) {
            nome = args[3];
            validarNome(nome);
        } else if (args.length > 2) {
            throw new JaxException("uso: jaxc --apply local://caminho/ganemanifest.yaml [as <nome>]", 0);
        }
        Path manifesto = resolverManifesto(url.substring("local://".length()));
        Manifest m = Manifest.carregar(manifesto);
        String nomeFinal = nome != null ? nome : m.nome();
        validarNome(nomeFinal);

        Path dir = manifesto.getParent().toAbsolutePath().normalize();
        registry.put(nomeFinal, dir.toString());
        System.out.println("registrado '" + nomeFinal + "' -> " + dir);

        if (m.pacote()) {
            System.out.println("biblioteca pronta. Para usar em um projeto:");
            System.out.println("    jaxc --add " + nomeFinal + " in <projeto>");
            return 0;
        }
        return rodarProjeto(nomeFinal);
    }

    private int adicionar(String[] args) throws IOException {
        if (args.length < 4 || !args[2].equals("in")) {
            throw new JaxException("uso: jaxc --add <biblioteca> in <projeto>", 0);
        }
        String libNome = args[1];
        String projetoNome = args[3];

        String dirLib = registry.get(libNome);
        if (dirLib == null) {
            throw new JaxException("biblioteca '" + libNome + "' não registrada.\n"
                    + "registre com: jaxc --apply local:///caminho/da/biblioteca/ganemanifest.yaml as " + libNome, 0);
        }
        if (registry.get(projetoNome) == null) {
            throw new JaxException("projeto '" + projetoNome + "' não registrado.\n"
                    + "registre com: jaxc --apply local:///caminho/do/projeto/ganemanifest.yaml as " + projetoNome, 0);
        }
        Manifest lib = Manifest.carregar(Path.of(dirLib).resolve("ganemanifest.yaml"));
        if (!lib.pacote()) {
            throw new JaxException("'" + libNome + "' não é uma biblioteca (falta 'package: true' no manifesto)", 0);
        }
        Path manifestoProj = Path.of(registry.get(projetoNome)).resolve("ganemanifest.yaml");
        Map<String, Object> dados = new LinkedHashMap<>(MiniYaml.parse(Files.readString(manifestoProj), manifestoProj.toString()));

        @SuppressWarnings("unchecked")
        List<String> usos = dados.get("uses") instanceof List<?> l
                ? new ArrayList<>((List<String>) l) : new ArrayList<>();
        if (usos.stream().anyMatch(u -> u.equalsIgnoreCase(libNome))) {
            System.out.println("'" + libNome + "' já está vinculada a '" + projetoNome + "'");
            return 0;
        }
        usos.add(libNome);
        dados.put("uses", usos);
        Files.writeString(manifestoProj, MiniYaml.emitir(dados));
        System.out.println("biblioteca '" + libNome + "' adicionada a '" + projetoNome + "'");
        System.out.println("manifesto atualizado: " + manifestoProj);
        System.out.println("rode com: jaxc " + projetoNome);
        return 0;
    }

    private int remover(String nome) {
        if (registry.remove(nome)) {
            System.out.println("'" + nome + "' removido do registro");
            return 0;
        }
        System.err.println("'" + nome + "' não está registrado");
        return 1;
    }

    private void listar() {
        Map<String, String> todos = registry.todos();
        if (todos.isEmpty()) {
            System.out.println("(nenhum projeto registrado — use jaxc --apply local://... as <nome>)");
            return;
        }
        for (Map.Entry<String, String> e : todos.entrySet()) {
            String tipo = "?";
            try {
                tipo = Manifest.carregar(Path.of(e.getValue()).resolve("ganemanifest.yaml")).pacote() ? "biblioteca" : "jogo";
            } catch (RuntimeException ignored) {
            }
            System.out.printf("%-20s %-11s %s%n", e.getKey(), tipo, e.getValue());
        }
    }

    private void checar(String arquivo) throws IOException {
        Path arq = resolverArquivo(arquivo);
        String fonte = Files.readString(arq);
        try {
            AstCache.carregarOuParsear(arq, fonte);
            System.out.println("OK: " + arquivo + " (sintaxe válida" + (AstCache.ultimoFoiCache() ? ", cache hit" : "") + ")");
        } catch (JaxException e) {
            e.comContexto(arquivo, fonte);
            imprimirErro(e);
            System.exit(1);
        }
    }

    // ──────────────── execução ────────────────

    private record Modulo(Manifest manifesto, Path jaxFile, boolean pacote) {}

    private int rodarArquivo(String arquivo) throws IOException {
        Path arq = resolverArquivo(arquivo);
        if (!Files.exists(arq)) throw new JaxException("arquivo não encontrado: " + arq, 0);
        Ast.Program programa = parseArquivo(arq);
        List<Modulo> modulos = List.of(new Modulo(null, arq, false));
        return executarModulos(modulos, programa, "Executando " + arq, Map.of());
    }

    private int rodarProjeto(String nome) throws IOException {
        String dir = registry.get(nome);
        if (dir == null) {
            throw new JaxException("projeto '" + nome + "' não registrado.\n"
                    + "registre com: jaxc --apply local:///caminho/do/projeto/ganemanifest.yaml as " + nome
                    + "\nou veja o que já existe: jaxc --list", 0);
        }
        List<Modulo> modulos = new ArrayList<>();
        resolver(Path.of(dir).resolve("ganemanifest.yaml"), modulos, new ArrayList<>());

        Ast.Program mesclado = null;
        Map<String, Method> metodos = new HashMap<>();
        for (Modulo m : modulos) {
            Ast.Program p = parseArquivo(m.jaxFile());
            if (mesclado == null) {
                mesclado = p;
            } else {
                mesclar(mesclado, p, m);
            }
            if (m.pacote()) {
                Map<String, Method> doModulo = carregarNativas(m, p);
                for (Map.Entry<String, Method> e : doModulo.entrySet()) {
                    if (metodos.putIfAbsent(e.getKey(), e.getValue()) != null) {
                        throw new JaxException("nativa duplicada '" + e.getKey() + "'", 0);
                    }
                }
            }
        }
        return executarModulos(modulos, mesclado, "Executando projeto '" + nome + "'", metodos);
    }

    private int executarModulos(List<Modulo> modulos, Ast.Program programa, String titulo,
                                Map<String, Method> metodosNativos) {
        System.err.println(titulo);
        boolean interativo = Terminal.interativo();
        if (interativo) {
            Terminal.preparar();
            Runtime.getRuntime().addShutdownHook(new Thread(Terminal::restaurar));
        }
        JaxScreen tela = new JaxScreen();
        int codigo = 0;
        try {
            new Interpreter(programa, tela, metodosNativos).run();
        } catch (JaxException e) {
            tela.fechar();
            if (interativo) Terminal.sairTelaAlternativa();
            imprimirErro(e);
            codigo = 1;
        } catch (RuntimeException e) {
            tela.fechar();
            if (interativo) Terminal.sairTelaAlternativa();
            System.err.println("erro interno do interpretador: " + e);
            codigo = 1;
        } finally {
            tela.fechar();
            if (interativo) Terminal.restaurar();
        }
        return codigo;
    }

    private Ast.Program parseArquivo(Path arquivo) {
        final String fonte;
        try {
            fonte = Files.readString(arquivo);
        } catch (IOException e) {
            throw new JaxException("não foi possível ler " + arquivo + ": " + e.getMessage(), 0);
        }
        ultimoArquivo = arquivo.toString();
        try {
            return AstCache.carregarOuParsear(arquivo, fonte);
        } catch (JaxException e) {
            throw e.comContexto(arquivo.toString(), fonte);
        }
    }

    /** Mescla um módulo de biblioteca no programa do projeto (com verificação de duplicatas). */
    private void mesclar(Ast.Program destino, Ast.Program modulo, Modulo origem) {
        String onde = origem.jaxFile().toString();
        for (Ast.PixelDecl p : modulo.pixels) {
            for (Ast.PixelDecl q : destino.pixels) {
                if (q.nome.equalsIgnoreCase(p.nome)) {
                    throw new JaxException("PIXEL '" + p.nome + "' duplicado (também em " + onde + ")", p.linha);
                }
            }
            destino.pixels.add(p);
        }
        for (Ast.VarDecl v : modulo.globais) {
            for (String nome : v.nomes) {
                for (Ast.VarDecl g : destino.globais) {
                    if (g.nomes.stream().anyMatch(n -> n.equalsIgnoreCase(nome))) {
                        throw new JaxException("variável global '" + nome + "' duplicada (também em " + onde + ")", v.linha);
                    }
                }
            }
            destino.globais.add(v);
        }
        for (Ast.FuncDecl f : modulo.funcoes) {
            for (Ast.FuncDecl g : destino.funcoes) {
                if (g.nome.equalsIgnoreCase(f.nome)) {
                    throw new JaxException("função/procedimento '" + f.nome + "' duplicada (também em " + onde + ")", f.linha);
                }
            }
            if (origem.pacote() && f.nome.equalsIgnoreCase("main")) {
                throw new JaxException("biblioteca " + origem.manifesto().nome() + " não pode declarar PROCEDURE Main", f.linha);
            }
            destino.funcoes.add(f);
        }
        for (Ast.ClassDecl c : modulo.classes) {
            for (Ast.ClassDecl d : destino.classes) {
                if (d.nome.equalsIgnoreCase(c.nome)) {
                    throw new JaxException("classe '" + c.nome + "' duplicada (também em " + onde + ")", c.linha);
                }
            }
            destino.classes.add(c);
        }
    }

    /** Resolução topológica de dependências (o projeto por último), com detecção de ciclos. */
    private void resolver(Path manifesto, List<Modulo> destino, List<String> trilho) {
        Manifest m = Manifest.carregar(manifesto);
        String nome = m.nome();
        int idx = trilho.indexOf(nome.toLowerCase());
        if (idx >= 0) {
            List<String> ciclo = new ArrayList<>(trilho.subList(idx, trilho.size()));
            ciclo.add(nome);
            throw new JaxException("dependência cíclica: " + String.join(" -> ", ciclo), 0);
        }
        if (destino.stream().anyMatch(mod -> mod.manifesto().nome().equalsIgnoreCase(nome))) return;
        List<String> novoTrilho = new ArrayList<>(trilho);
        novoTrilho.add(nome.toLowerCase());
        for (String dep : m.usos()) {
            String dirDep = registry.get(dep);
            if (dirDep == null) {
                throw new JaxException("biblioteca '" + dep + "' não registrada (requisitada por '" + nome
                        + "').\nregistre com: jaxc --apply local:///caminho/da/biblioteca/ganemanifest.yaml as " + dep, 0);
            }
            resolver(Path.of(dirDep).resolve("ganemanifest.yaml"), destino, novoTrilho);
        }
        Path arquivo = manifesto.resolveSibling(m.pacote() ? m.apiObrigatoria() : m.mainObrigatoria());
        destino.add(new Modulo(m, arquivo, m.pacote()));
    }

    // ──────────────── bibliotecas nativas ────────────────

    private static String chaveDe(Ast.FuncDecl f) {
        String n = f.nome.toUpperCase(java.util.Locale.ROOT);
        return f.classe != null ? f.classe.toUpperCase(java.util.Locale.ROOT) + "." + n : n;
    }

    private List<Ast.FuncDecl> nativasDoPrograma(Ast.Program p) {
        List<Ast.FuncDecl> out = new ArrayList<>();
        for (Ast.FuncDecl f : p.funcoes) if (f.nativa) out.add(f);
        for (Ast.ClassDecl c : p.classes) {
            for (Ast.FuncDecl f : c.metodos) if (f.nativa) out.add(f);
        }
        return out;
    }

    private Map<String, Method> carregarNativas(Modulo m, Ast.Program p) {
        Path dirClasses = m.manifesto().dirClasses(m.jaxFile().getParent());
        Class<?> classe;
        try {
            URL[] urls = {dirClasses.toUri().toURL()};
            URLClassLoader loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader());
            classe = Class.forName(m.manifesto().classeNativa(), true, loader);
        } catch (Exception e) {
            throw new JaxException("biblioteca '" + m.manifesto().nome() + "': classe '"
                    + m.manifesto().classeNativa() + "' não encontrada em " + dirClasses
                    + " (" + e.getMessage() + ")", 0);
        }

        Map<String, Method> resultado = new LinkedHashMap<>();
        for (Ast.FuncDecl f : nativasDoPrograma(p)) {
            Method encontrado = null;
            List<String> candidatos = new ArrayList<>();
            for (Method met : classe.getDeclaredMethods()) {
                if (!Modifier.isStatic(met.getModifiers())) continue;
                candidatos.add(met.getName() + "/" + met.getParameterCount());
                if (!met.getName().equalsIgnoreCase(f.nome)) continue;
                if (met.getParameterCount() != f.params.size()) continue;
                if (encontrado != null) {
                    throw new JaxException("nativa ambígua '" + f.nome + "' em " + classe.getName()
                            + ": dois métodos estáticos com esse nome e aridade", f.linha);
                }
                encontrado = met;
            }
            if (encontrado == null) {
                throw new JaxException("nativa '" + f.nome + "' não encontrada como método estático em "
                        + classe.getName() + " (métodos disponíveis: " + String.join(", ", candidatos) + ")", f.linha);
            }
            encontrado.setAccessible(true);
            String chave = chaveDe(f);
            if (resultado.put(chave, encontrado) != null) {
                throw new JaxException("nativa duplicada '" + chave + "'", f.linha);
            }
        }
        return resultado;
    }

    private void imprimirErro(JaxException e) {
        if (e.arquivo == null && ultimoArquivo != null) {
            try {
                e.comContexto(ultimoArquivo, Files.readString(Path.of(ultimoArquivo)));
            } catch (IOException ignored) { }
        }
        String xml = Diagnosticos.paraXml(e);
        if (rawXml) {
            System.err.println(xml);
            return;
        }
        try {
            System.err.print(Diagnosticos.renderizar(xml));
        } catch (Exception ex) {
            System.err.println("erro: " + e.getMessage());
        }
    }

    private void exigirArgs(String[] args, int n, String uso) {
        if (args.length < n) throw new JaxException("uso: " + uso, 0);
    }

    private void validarNome(String nome) {
        if (!NOME.matcher(nome).matches()) {
            throw new JaxException("nome inválido: '" + nome + "' (use letras, números, '-', '_' e '.')", 0);
        }
    }

    private Path resolverManifesto(String caminho) {
        Path p = resolverArquivo(caminho);
        if (Files.isDirectory(p)) p = p.resolve("ganemanifest.yaml");
        if (!Files.exists(p)) throw new JaxException("manifesto não encontrado: " + p, 0);
        return p;
    }

    private Path resolverArquivo(String arquivo) {
        Path p = Path.of(arquivo);
        Path absoluto = p.toAbsolutePath().normalize();
        if (Files.exists(absoluto)) return absoluto;
        String home = System.getProperty("jaxc.home");
        if (home != null && !p.isAbsolute()) {
            Path alternativo = Path.of(home).resolve(p).normalize();
            if (Files.exists(alternativo)) return alternativo;
        }
        return absoluto;
    }

    private void uso() {
        System.out.println("""
                jaxc — comando do ecossistema JAX

                Executar:
                  jaxc <arquivo.jax>                 executa um arquivo solto
                  jaxc <projeto>                     executa um projeto registrado

                Projetos:
                  jaxc --apply local://caminho/ganemanifest.yaml [as <nome>]
                                                        registra (e executa, se for app)
                  jaxc --add <biblioteca> in <projeto>  vincula uma biblioteca ao projeto
                  jaxc --remove <nome>                remove do registro
                  jaxc --list                         lista o que está registrado

                Diagnóstico:
                  --diagnostico=xml                 mostra o esqueleto XML cru do erro
                  --demo-diagnostico                demonstra XML → ANSI 256
                  NO_COLOR=1 jaxc ...               desliga as cores

                Desenvolvimento:
                  jaxc --check <arquivo.jax>          só verifica a sintaxe
                  jaxc --version                      mostra a versão
                  jaxc --help                         esta ajuda

                Biblioteca = pasta com ganemanifest.yaml (package: true),
                um arquivo NADA.api.jax com funções NATIVE e uma classe Java.
                """);
    }

    // ──────────────── manifesto ────────────────

    static final class Manifest {
        final Path arquivo;
        final Map<String, Object> dados;

        private Manifest(Path arquivo, Map<String, Object> dados) {
            this.arquivo = arquivo;
            this.dados = dados;
        }

        static Manifest carregar(Path arquivo) {
            if (!Files.exists(arquivo)) {
                throw new JaxException("manifesto não encontrado: " + arquivo, 0);
            }
            String texto;
            try {
                texto = Files.readString(arquivo);
            } catch (IOException e) {
                throw new JaxException("não foi possível ler " + arquivo + ": " + e.getMessage(), 0);
            }
            Map<String, Object> d = MiniYaml.parse(texto, arquivo.toString());
            Manifest m = new Manifest(arquivo, d);
            String nome = m.nome();
            if (!NOME.matcher(nome).matches()) {
                throw new JaxException("nome inválido no manifesto " + arquivo + ": '" + nome
                        + "' — use apenas letras minúsculas", 0);
            }
            for (String campo : List.of("main", "api", "class", "sources", "classes")) {
                Object v = d.get(campo);
                if (v instanceof String str && !str.equals(str.toLowerCase(java.util.Locale.ROOT))) {
                    throw new JaxException("manifesto " + arquivo + ": campo '" + campo
                            + "' tem maiúsculas — jax é minúscula", 0);
                }
            }
            for (String u : m.usos()) {
                if (!u.equals(u.toLowerCase(java.util.Locale.ROOT))) {
                    throw new JaxException("manifesto " + arquivo + ": biblioteca '" + u + "' tem maiúsculas", 0);
                }
            }
            if (m.pacote()) {
                m.apiObrigatoria();
                m.classeNativa();
            } else {
                m.mainObrigatoria();
            }
            return m;
        }

        String nome() {
            Object v = dados.get("name");
            if (!(v instanceof String s) || s.isBlank()) {
                throw new JaxException("manifesto " + arquivo + " sem campo 'name'", 0);
            }
            return s;
        }

        boolean pacote() {
            return dados.get("package") instanceof Boolean b && b;
        }

        String versao() {
            Object v = dados.get("version");
            return v instanceof String s ? s : "0.0.0";
        }

        String mainObrigatoria() {
            Object v = dados.get("main");
            if (!(v instanceof String s) || s.isBlank()) {
                throw new JaxException("manifesto " + arquivo + " sem campo 'main' (arquivo .jax do jogo)", 0);
            }
            return s;
        }

        String apiObrigatoria() {
            Object v = dados.get("api");
            if (!(v instanceof String s) || s.isBlank()) {
                throw new JaxException("manifesto " + arquivo + " sem campo 'api' (arquivo .jax da biblioteca)", 0);
            }
            return s;
        }

        String classeNativa() {
            Object v = dados.get("class");
            if (!(v instanceof String s) || s.isBlank()) {
                throw new JaxException("manifesto " + arquivo + " sem campo 'class' (classe Java da biblioteca)", 0);
            }
            return s;
        }

        @SuppressWarnings("unchecked")
        List<String> usos() {
            Object v = dados.get("uses");
            if (v instanceof List<?> l) {
                List<String> out = new ArrayList<>();
                for (Object item : l) {
                    if (item instanceof String s) out.add(s);
                }
                return out;
            }
            return List.of();
        }

        private String texto(String chave) {
            Object v = dados.get(chave);
            return v instanceof String s ? s : null;
        }

        /** Diretório com os .class da biblioteca (usa 'classes:' ou compila 'sources:'). */
        Path dirClasses(Path dirModulo) {
            String classes = texto("classes");
            if (classes != null) {
                Path p = dirModulo.resolve(classes).normalize();
                if (Files.isDirectory(p)) return p;
                throw new JaxException("biblioteca '" + nome() + "': 'classes:' aponta para diretório inexistente: " + p, 0);
            }
            String fontes = texto("sources");
            Path fonte = fontes != null ? dirModulo.resolve(fontes).normalize() : dirModulo.resolve("src");
            if (!Files.exists(fonte)) {
                Path fallback = dirModulo.resolve("classes");
                if (Files.isDirectory(fallback)) return fallback;
                throw new JaxException("biblioteca '" + nome() + "': informe 'classes:' (dir com .class) ou 'sources:' (dir com .java) no manifesto", 0);
            }
            Path saida = Path.of(System.getProperty("user.home"), ".jax", "build", nome());
            try {
                Files.createDirectories(saida);
                List<Path> java;
                try (Stream<Path> s = Files.walk(fonte)) {
                    java = s.filter(p -> p.toString().endsWith(".java"))
                            .sorted(Comparator.comparing(Path::toString))
                            .collect(Collectors.toList());
                }
                if (java.isEmpty()) {
                    throw new JaxException("biblioteca '" + nome() + "': nenhum .java encontrado em " + fonte, 0);
                }
                List<String> cmd = new ArrayList<>();
                cmd.add("javac");
                cmd.add("-nowarn");
                cmd.add("-d");
                cmd.add(saida.toString());
                for (Path p : java) cmd.add(p.toString());
                Process proc = new ProcessBuilder(cmd).inheritIO().start();
                if (proc.waitFor() != 0) {
                    throw new JaxException("biblioteca '" + nome() + "': javac falhou ao compilar " + fonte, 0);
                }
                return saida;
            } catch (IOException e) {
                throw new JaxException("biblioteca '" + nome() + "': " + e.getMessage(), 0);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new JaxException("compilação da biblioteca '" + nome() + "' interrompida", 0);
            }
        }
    }
}
