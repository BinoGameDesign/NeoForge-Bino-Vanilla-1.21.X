package com.bino.binoschristmas.client.snowstorm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

// Molang pequeno (a "linguagem" das contas do Snowstorm/Bedrock). Aceita:
//   numeros, + - * / %, parenteses, comparacoes (< > <= >= == !=), && || !, a ? b : c
//   variaveis: v.x / variable.x (ex.: v.particle_age, v.particle_lifetime, v.particle_random_1..4, v.emitter_age,
//   v.emitter_random_1..4 e as que o arquivo criar com "v.nome = conta;"), t.x / temp.x
//   math.sin/cos (em graus, como no Bedrock), random, random_integer, lerp, clamp, abs, floor, ceil, round, trunc,
//   sqrt, pow, min, max, exp, ln, mod, pi, die_roll
//   varias contas separadas por ";" (a ultima, ou "return x", e o resultado)
// O que nao entender vale 0 (e avisa uma vez no log).
public final class Molang {
    public interface Expr { double eval(Scope s); }

    public static final class Scope {
        public final Map<String, Double> vars = new HashMap<>();
        public final Random random;
        public final Scope parent;   // particula -> emissor (le as variaveis do emissor tambem)
        public Scope(Random r, Scope parent) { random = r; this.parent = parent; }
        public double get(String k) { Double d = vars.get(k); return d != null ? d : parent != null ? parent.get(k) : 0; }
        public void set(String k, double v) { vars.put(k, v); }
    }

    public static final Expr ZERO = s -> 0;
    public static Expr constant(double d) { return s -> d; }

    private static final Map<String, Expr> CACHE = new HashMap<>();

    public static Expr parse(String src) {
        if (src == null) return ZERO;
        return CACHE.computeIfAbsent(src, k -> {
            try {
                return new Parser(k).program();
            } catch (Exception ex) {
                com.mojang.logging.LogUtils.getLogger().warn("[Christmas+] Molang que eu nao entendi: '{}' ({})", k, ex.getMessage());
                return ZERO;
            }
        });
    }

    // numero ou texto (conta) do json
    public static Expr of(com.google.gson.JsonElement e, double def) {
        if (e == null || e.isJsonNull()) return constant(def);
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return constant(e.getAsDouble());
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) return constant(e.getAsBoolean() ? 1 : 0);
        if (e.isJsonPrimitive()) return parse(e.getAsString());
        return constant(def);
    }

    static String var(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.startsWith("variable.")) n = "v." + n.substring(9);
        else if (n.startsWith("temp.")) n = "t." + n.substring(5);
        else if (n.startsWith("query.")) n = "q." + n.substring(6);
        return n;
    }

    private static final class Parser {
        final String s; int i;
        Parser(String s) { this.s = s; }

        Expr program() {
            List<Expr> stmts = new ArrayList<>();
            while (true) {
                ws();
                if (i >= s.length()) break;
                stmts.add(statement());
                ws();
                if (i < s.length() && s.charAt(i) == ';') i++;
                else break;
            }
            if (stmts.isEmpty()) return ZERO;
            if (stmts.size() == 1) return stmts.get(0);
            Expr[] a = stmts.toArray(new Expr[0]);
            return sc -> { double r = 0; for (Expr e : a) r = e.eval(sc); return r; };
        }

        Expr statement() {
            ws();
            if (s.startsWith("return", i) && (i + 6 >= s.length() || !Character.isLetterOrDigit(s.charAt(i + 6)))) { i += 6; return ternary(); }
            int save = i;
            if (Character.isLetter(peek())) {
                String id = ident();
                ws();
                if (peek() == '=' && (i + 1 >= s.length() || s.charAt(i + 1) != '=')) {
                    i++;
                    Expr v = ternary();
                    String k = var(id);
                    return sc -> { double r = v.eval(sc); sc.set(k, r); return r; };
                }
            }
            i = save;
            return ternary();
        }

        Expr ternary() {
            Expr c = or();
            ws();
            if (peek() == '?') {
                i++;
                Expr a = ternary();
                ws();
                if (peek() == ':') { i++; Expr b = ternary(); return sc -> c.eval(sc) != 0 ? a.eval(sc) : b.eval(sc); }
                return sc -> c.eval(sc) != 0 ? a.eval(sc) : 0;
            }
            return c;
        }

        Expr or() {
            Expr a = and();
            while (true) { ws(); if (s.startsWith("||", i)) { i += 2; Expr l = a, r = and(); a = sc -> (l.eval(sc) != 0 || r.eval(sc) != 0) ? 1 : 0; } else return a; }
        }

        Expr and() {
            Expr a = cmp();
            while (true) { ws(); if (s.startsWith("&&", i)) { i += 2; Expr l = a, r = cmp(); a = sc -> (l.eval(sc) != 0 && r.eval(sc) != 0) ? 1 : 0; } else return a; }
        }

        Expr cmp() {
            Expr a = add();
            while (true) {
                ws();
                String op = null;
                for (String o : new String[]{"<=", ">=", "==", "!=", "<", ">"}) if (s.startsWith(o, i)) { op = o; break; }
                if (op == null) return a;
                i += op.length();
                Expr l = a, r = add();
                String o = op;
                a = sc -> {
                    double x = l.eval(sc), y = r.eval(sc);
                    boolean b = switch (o) { case "<=" -> x <= y; case ">=" -> x >= y; case "==" -> x == y; case "!=" -> x != y; case "<" -> x < y; default -> x > y; };
                    return b ? 1 : 0;
                };
            }
        }

        Expr add() {
            Expr a = mul();
            while (true) {
                ws();
                char c = peek();
                if (c == '+' || c == '-') { i++; Expr l = a, r = mul(); a = c == '+' ? sc -> l.eval(sc) + r.eval(sc) : sc -> l.eval(sc) - r.eval(sc); }
                else return a;
            }
        }

        Expr mul() {
            Expr a = unary();
            while (true) {
                ws();
                char c = peek();
                if (c == '*' || c == '/' || c == '%') {
                    i++;
                    Expr l = a, r = unary();
                    a = c == '*' ? sc -> l.eval(sc) * r.eval(sc) : c == '/' ? sc -> { double d = r.eval(sc); return d == 0 ? 0 : l.eval(sc) / d; } : sc -> l.eval(sc) % r.eval(sc);
                } else return a;
            }
        }

        Expr unary() {
            ws();
            if (peek() == '-') { i++; Expr e = unary(); return sc -> -e.eval(sc); }
            if (peek() == '+') { i++; return unary(); }
            if (peek() == '!') { i++; Expr e = unary(); return sc -> e.eval(sc) == 0 ? 1 : 0; }
            return atom();
        }

        Expr atom() {
            ws();
            char c = peek();
            if (c == '(') { i++; Expr e = ternary(); ws(); expect(')'); return e; }
            if (Character.isDigit(c) || c == '.') {
                int st = i;
                while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
                double d = Double.parseDouble(s.substring(st, i));
                if (i < s.length() && (s.charAt(i) == 'f' || s.charAt(i) == 'F')) i++;
                return constant(d);
            }
            if (Character.isLetter(c) || c == '_') {
                String id = ident().toLowerCase(Locale.ROOT);
                ws();
                if (id.equals("true")) return constant(1);
                if (id.equals("false")) return constant(0);
                if (id.startsWith("math.")) return math(id.substring(5));
                String k = var(id);
                return sc -> sc.get(k);
            }
            throw new IllegalStateException("caractere inesperado '" + c + "' na posicao " + i);
        }

        Expr math(String f) {
            if (f.equals("pi")) return constant(Math.PI);
            List<Expr> a = new ArrayList<>();
            ws();
            if (peek() == '(') {
                i++;
                ws();
                if (peek() != ')') {
                    while (true) { a.add(ternary()); ws(); if (peek() == ',') { i++; continue; } break; }
                }
                expect(')');
            }
            Expr x = a.size() > 0 ? a.get(0) : ZERO, y = a.size() > 1 ? a.get(1) : ZERO, z = a.size() > 2 ? a.get(2) : ZERO;
            return switch (f) {
                case "sin" -> sc -> Math.sin(Math.toRadians(x.eval(sc)));
                case "cos" -> sc -> Math.cos(Math.toRadians(x.eval(sc)));
                case "asin" -> sc -> Math.toDegrees(Math.asin(x.eval(sc)));
                case "acos" -> sc -> Math.toDegrees(Math.acos(x.eval(sc)));
                case "atan" -> sc -> Math.toDegrees(Math.atan(x.eval(sc)));
                case "atan2" -> sc -> Math.toDegrees(Math.atan2(x.eval(sc), y.eval(sc)));
                case "abs" -> sc -> Math.abs(x.eval(sc));
                case "floor" -> sc -> Math.floor(x.eval(sc));
                case "ceil" -> sc -> Math.ceil(x.eval(sc));
                case "round" -> sc -> Math.round(x.eval(sc));
                case "trunc" -> sc -> (double) (long) x.eval(sc);
                case "sqrt" -> sc -> Math.sqrt(Math.max(0, x.eval(sc)));
                case "exp" -> sc -> Math.exp(x.eval(sc));
                case "ln" -> sc -> Math.log(x.eval(sc));
                case "pow" -> sc -> Math.pow(x.eval(sc), y.eval(sc));
                case "min" -> sc -> Math.min(x.eval(sc), y.eval(sc));
                case "max" -> sc -> Math.max(x.eval(sc), y.eval(sc));
                case "mod" -> sc -> x.eval(sc) % y.eval(sc);
                case "clamp" -> sc -> Math.max(y.eval(sc), Math.min(z.eval(sc), x.eval(sc)));
                case "lerp" -> sc -> { double t = z.eval(sc); return x.eval(sc) + (y.eval(sc) - x.eval(sc)) * t; };
                case "random" -> sc -> { double lo = x.eval(sc), hi = y.eval(sc); return lo + sc.random.nextDouble() * (hi - lo); };
                case "random_integer" -> sc -> { long lo = Math.round(x.eval(sc)), hi = Math.round(y.eval(sc)); return lo + (long) (sc.random.nextDouble() * (hi - lo + 1)); };
                case "die_roll" -> sc -> { double sum = 0; int n = (int) x.eval(sc); double lo = y.eval(sc), hi = z.eval(sc); for (int k = 0; k < n; k++) sum += lo + sc.random.nextDouble() * (hi - lo); return sum; };
                default -> throw new IllegalStateException("funcao desconhecida math." + f);
            };
        }

        String ident() {
            int st = i;
            while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_' || s.charAt(i) == '.')) i++;
            return s.substring(st, i);
        }

        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        char peek() { return i < s.length() ? s.charAt(i) : '\0'; }
        void expect(char c) { ws(); if (peek() != c) throw new IllegalStateException("faltou '" + c + "'"); i++; }
    }
}
