package org.openmodelica.crml.compiler.externals;

import java.util.List;

/**
 * Writes an {@link ExternalsManifest} as the externals file
 * {@code <model>_externals.json}, schema {@code crml-externals/0.1}.
 *
 * <p>The text is the same, byte for byte, as that of PR #99, which the
 * bindings editor of OMEdit reads: same keys, same order, same layout. Change
 * it only with a new schema version.
 */
public final class ExternalsJson {

    /** The value of the {@code schema} key. */
    public static final String SCHEMA = "crml-externals/0.1";

    /** The suffix of the externals file after the name of the CRML file without extension. */
    public static final String FILE_SUFFIX = "_externals.json";

    private ExternalsJson() {
    }

    /** The JSON text of {@code manifest}, ending with a newline. */
    public static String write(ExternalsManifest manifest) {
        StringBuilder b = new StringBuilder();
        b.append("{\n");
        b.append("  \"schema\": ").append(quote(SCHEMA)).append(",\n");
        b.append("  \"model\": ").append(quote(manifest.model())).append(",\n");
        b.append("  \"source\": ").append(quote(manifest.source())).append(",\n");
        b.append("  \"classes\": [");
        List<ExternalsManifest.ClassEntry> classes = manifest.classes();
        for (int i = 0; i < classes.size(); i++) {
            ExternalsManifest.ClassEntry c = classes.get(i);
            b.append(i == 0 ? "\n" : ",\n");
            b.append("    {\"name\": ").append(quote(c.name())).append(", \"line\": ").append(c.line()).append(",\n");
            b.append("     \"externals\": ").append(entries(c.externals(), "     ", false)).append(",\n");
            b.append("     \"requirements\": ").append(entries(c.requirements(), "     ", false)).append("}");
        }
        b.append(classes.isEmpty() ? "],\n" : "\n  ],\n");
        b.append("  \"externals\": ").append(entries(manifest.externals(), "  ", false)).append(",\n");
        b.append("  \"sets\": ").append(entries(manifest.sets(), "  ", true)).append(",\n");
        b.append("  \"instances\": ").append(entries(manifest.instances(), "  ", false)).append(",\n");
        b.append("  \"requirements\": ").append(entries(manifest.requirements(), "  ", false)).append("\n");
        b.append("}\n");
        return b.toString();
    }

    private static String entries(List<ExternalsManifest.Entry> entries, String indent, boolean withSize) {
        if (entries.isEmpty()) {
            return "[]";
        }
        StringBuilder b = new StringBuilder("[\n");
        for (int i = 0; i < entries.size(); i++) {
            ExternalsManifest.Entry e = entries.get(i);
            b.append(indent).append("  {\"name\": ").append(quote(e.name()))
                .append(", \"type\": ").append(quote(e.type()));
            if (withSize) {
                b.append(", \"sizeParameter\": ").append(quote(e.sizeParameter()));
            }
            b.append(", \"line\": ").append(e.line()).append("}");
            b.append(i + 1 < entries.size() ? ",\n" : "\n");
        }
        return b.append(indent).append("]").toString();
    }

    /** A JSON string literal. No String.format: the web build (TeaVM) runs this too. */
    static String quote(String s) {
        String text = s == null ? "" : s;
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            switch (ch) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (ch < 0x20) {
                        String hex = Integer.toHexString(ch);
                        b.append("\\u");
                        for (int pad = hex.length(); pad < 4; pad++) {
                            b.append('0');
                        }
                        b.append(hex);
                    } else {
                        b.append(ch);
                    }
            }
        }
        return b.append('"').toString();
    }
}
