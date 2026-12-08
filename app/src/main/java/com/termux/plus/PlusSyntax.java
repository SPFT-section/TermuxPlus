package com.termux.plus;

import android.text.Editable;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small regex based syntax highlighter for the TermuxPlus code editor. */
public final class PlusSyntax {

    public static final int C_KEYWORD = 0xFFC792EA;
    public static final int C_STRING = 0xFFC3E88D;
    public static final int C_COMMENT = 0xFF697098;
    public static final int C_NUMBER = 0xFFF78C6C;
    public static final int C_TYPE = 0xFF82AAFF;
    private static final int[] COLORS = { C_COMMENT, C_STRING, C_NUMBER, C_KEYWORD, C_TYPE };

    /** Highlighting is skipped above this size so typing stays smooth. */
    public static final int MAX_CHARS = 200_000;

    private static final String NEVER = "(?!x)x";
    private static final String DQ = "\"(?:\\\\.|[^\"\\\\\\n])*\"";
    private static final String SQ = "'(?:\\\\.|[^'\\\\\\n])*'";
    private static final String BT = "`(?:\\\\.|[^`\\\\])*`";
    private static final String NUM = "\\b0[xX][0-9a-fA-F]+\\b|\\b\\d+(?:\\.\\d+)?\\b";
    private static final String CSLASH = "//[^\\n]*|/\\*[\\s\\S]*?\\*/";
    private static final String HASH = "#[^\\n]*";
    private static final String UPPER = "\\b[A-Z][A-Za-z0-9_]*\\b";

    /** Marker subclass so only our own spans are removed on re-highlight. */
    private static final class Tok extends ForegroundColorSpan {
        Tok(int c) { super(c); }
    }

    private static final class Lang {
        final String name;
        final Pattern pattern;
        Lang(String name, String comment, String string, String number, String keywords, String extra, int flags) {
            this.name = name;
            String kw = keywords == null || keywords.isEmpty() ? NEVER : "\\b(?:" + keywords.trim().replace(' ', '|') + ")\\b";
            this.pattern = Pattern.compile("(" + comment + ")|(" + string + ")|(" + number + ")|(" + kw + ")|(" + extra + ")", flags);
        }
    }

    private static final Map<String, Lang> BY_EXT = new HashMap<>();
    private static final Lang PLAIN = new Lang("text", NEVER, NEVER, NEVER, "", NEVER, 0);

    private static void reg(Lang l, String... exts) { for (String e : exts) BY_EXT.put(e, l); }

    static {
        String javaKw = "abstract assert boolean break byte case catch char class const continue default do double else enum extends "
            + "final finally float for goto if implements import instanceof int interface long native new package private protected "
            + "public return short static strictfp super switch synchronized this throw throws transient try void volatile while var record true false null";
        reg(new Lang("java", CSLASH, DQ + "|" + SQ, NUM, javaKw, "@\\w+|" + UPPER, 0), "java");

        String ktKw = "as break class continue do else false for fun if in interface is null object package return super this throw true try "
            + "typealias val var when while by catch constructor finally import init abstract companion const data enum inline inner internal "
            + "lateinit open operator override private protected public sealed suspend vararg";
        reg(new Lang("kotlin", CSLASH, "\"\"\"[\\s\\S]*?\"\"\"|" + DQ + "|" + SQ, NUM, ktKw, "@\\w+|" + UPPER, 0), "kt", "kts", "gradle");

        String jsKw = "break case catch class const continue debugger default delete do else enum export extends false finally for function if "
            + "import in instanceof let new null return super switch this throw true try typeof undefined var void while with yield async await "
            + "of static get set interface type implements private public protected readonly namespace declare abstract as from";
        reg(new Lang("javascript", CSLASH, DQ + "|" + SQ + "|" + BT, NUM, jsKw, UPPER, 0), "js", "jsx", "mjs", "cjs", "ts", "tsx");

        String pyKw = "and as assert async await break class continue def del elif else except False finally for from global if import in is "
            + "lambda None nonlocal not or pass raise return True try while with yield self";
        reg(new Lang("python", HASH, "\"\"\"[\\s\\S]*?\"\"\"|'''[\\s\\S]*?'''|" + DQ + "|" + SQ, NUM, pyKw, UPPER, 0), "py");

        String shKw = "if then else elif fi for while until do done case esac in function select time return exit break continue export local "
            + "readonly declare unset echo cd source alias";
        reg(new Lang("shell", HASH, DQ + "|" + SQ, NUM, shKw, "\\$\\{?\\w+\\}?", 0), "sh", "bash", "zsh", "tpgh");

        String cKw = "auto break case char const continue default do double else enum extern float for goto if inline int long register return "
            + "short signed sizeof static struct switch typedef union unsigned void volatile while class namespace template typename public "
            + "private protected virtual new delete this nullptr true false bool using try catch throw";
        reg(new Lang("c/c++", CSLASH, DQ + "|" + SQ, NUM, cKw, "^[ \\t]*#\\s*\\w+|" + UPPER, Pattern.MULTILINE), "c", "h", "cpp", "cc", "hpp", "cs");

        String rsKw = "as async await break const continue crate dyn else enum extern false fn for if impl in let loop match mod move mut pub "
            + "ref return self Self static struct super trait true type unsafe use where while";
        reg(new Lang("rust", CSLASH, DQ + "|" + SQ, NUM, rsKw, UPPER, 0), "rs");

        String goKw = "break case chan const continue default defer else fallthrough for func go goto if import interface map package range "
            + "return select struct switch type var true false nil";
        reg(new Lang("go", CSLASH, DQ + "|" + SQ + "|" + BT, NUM, goKw, UPPER, 0), "go");

        reg(new Lang("json", NEVER, DQ, "-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b", "true false null", NEVER, 0), "json");

        reg(new Lang("yaml", HASH, DQ + "|" + SQ, NUM, "true false null yes no", "^[ \\t-]*[\\w.-]+(?=\\s*:)", Pattern.MULTILINE), "yml", "yaml", "toml", "properties", "ini");

        reg(new Lang("xml/html", "<!--[\\s\\S]*?-->", DQ + "|" + SQ, NEVER, "", "</?[\\w:.-]+|/?>", 0), "xml", "html", "htm", "svg");

        reg(new Lang("css", "/\\*[\\s\\S]*?\\*/", DQ + "|" + SQ, "#[0-9a-fA-F]{3,8}\\b|-?\\d*\\.?\\d+(?:px|em|rem|%|vh|vw|s|ms)?\\b", "", "[\\w-]+(?=\\s*:)", 0), "css", "scss");

        reg(new Lang("markdown", NEVER, "`[^`\\n]+`", NEVER, "", "^#{1,6}[^\\n]*", Pattern.MULTILINE), "md", "markdown");
    }

    private PlusSyntax() { }

    private static String ext(String filename) {
        if (filename == null) return "";
        String n = filename.toLowerCase(Locale.ROOT);
        int slash = n.lastIndexOf('/');
        if (slash >= 0) n = n.substring(slash + 1);
        int dot = n.lastIndexOf('.');
        return dot < 0 ? n : n.substring(dot + 1);
    }

    private static Lang lang(String filename) {
        Lang l = BY_EXT.get(ext(filename));
        return l == null ? PLAIN : l;
    }

    public static String languageName(String filename) { return lang(filename).name; }

    /** Re-colour the whole text. Cheap enough for files below MAX_CHARS. */
    public static void apply(Editable e, String filename) {
        Tok[] old = e.getSpans(0, e.length(), Tok.class);
        for (Tok t : old) e.removeSpan(t);
        Lang l = lang(filename);
        if (l == PLAIN || e.length() > MAX_CHARS) return;
        Matcher m = l.pattern.matcher(e);
        while (m.find()) {
            if (m.end() <= m.start()) continue;
            for (int g = 1; g <= COLORS.length; g++) {
                if (m.start(g) >= 0) {
                    e.setSpan(new Tok(COLORS[g - 1]), m.start(g), m.end(g), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                }
            }
        }
    }
}
