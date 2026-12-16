package org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.reference;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.signal.Binding;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.signal.Encoding;

/**
 * Names, in a reference, the counterpart of a signal the compiler generates.
 *
 * <p>The compiled model is not searched: what it generates is fixed (see
 * {@code Contract}). The reference is a hand-written model, built on another
 * library, so its names vary. The counterpart is the signal the reference's
 * alias file gives, if it has an entry, otherwise the signal of the same name.
 * Neither is looked up here: the comparison script checks that the reference
 * records it.
 *
 * <p>The alias file says where the reference records a generated signal that no
 * name ties to it. One line per signal, {@code #} starts a comment:
 * <pre>
 * # generated signal   reference signal                                  encoding
 * c1.out               _Clocks.BaseClock_0.SubClock_1.activationCount    COUNTER
 * </pre>
 * The generated signal is the name in the compiled model's result, as the
 * "compared as" column of the case's summary.txt shows it; the encoding is one
 * of {@link Encoding}, and must have the same form as the generated one's.
 *
 * <p>A wrong alias file throws an {@link IllegalArgumentException} naming the
 * file and line: a line that does not parse, an unknown encoding, a second alias
 * for a signal, a reference signal the reference does not record, an encoding not
 * comparable with the generated one, and an alias for a signal the compiled model
 * does not generate.
 */
public final class Aliases {

    private static final class Alias {
        final String target;
        final Encoding encoding;
        final int line;

        Alias(String target, Encoding encoding, int line) {
            this.target = target;
            this.encoding = encoding;
            this.line = line;
        }
    }

    private final Path file;
    private final Map<String, Alias> aliases = new LinkedHashMap<>();
    private final Set<String> used = new LinkedHashSet<>();

    private Aliases(Path file) {
        this.file = file;
    }

    /**
     * The aliases in {@code file}, none if there is no such file (where it is
     * expected is the {@link org.openmodelica.crml.testresources.VerificationCase#aliasFile()
     * alias file} of the case). Throws {@link IllegalArgumentException} if the file is wrong.
     */
    public static Aliases load(Path file) {
        Aliases aliases = new Aliases(file);
        if (!Files.exists(file)) {
            return aliases;
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
        for (int i = 0; i < lines.size(); i++) {
            aliases.parse(lines.get(i), i + 1);
        }
        return aliases;
    }

    private void parse(String text, int line) {
        int comment = text.indexOf('#');
        String content = (comment < 0 ? text : text.substring(0, comment)).trim();
        if (content.isEmpty()) {
            return;
        }
        String[] fields = content.split("\\s+");
        if (fields.length != 3) {
            throw wrong(line, "expected '<generated signal> <reference signal> <encoding>', got '" + content + "'");
        }
        Encoding encoding;
        try {
            encoding = Encoding.valueOf(fields[2]);
        } catch (IllegalArgumentException e) {
            throw wrong(line, "unknown encoding " + fields[2] + ", expected one of " + Arrays.toString(Encoding.values()));
        }
        if (aliases.containsKey(fields[0])) {
            throw wrong(line, "a second alias for " + fields[0]);
        }
        aliases.put(fields[0], new Alias(fields[1], encoding, line));
    }

    /** The reference's counterpart of {@code generated}. Throws {@link IllegalArgumentException} if its alias is wrong. */
    public Binding locate(Binding generated) {
        Alias alias = aliases.get(generated.signal());
        if (alias == null) {
            return Binding.reference(generated.signal(), generated.encoding(), "same name");
        }
        used.add(generated.signal());
        if (alias.encoding.form() != generated.encoding().form()) {
            throw wrong(alias.line, alias.encoding + " is not comparable with " + generated.encoding()
                + " (" + generated.signal() + ")");
        }
        return Binding.reference(alias.target, alias.encoding, "alias");
    }

    /**
     * Why the reference does not record {@code expected}, the counterpart of
     * {@code generated}. Throws {@link IllegalArgumentException} if an alias gave
     * it: a wrong alias is not a fallback.
     */
    public String notFound(Binding generated, Binding expected) {
        Alias alias = aliases.get(generated.signal());
        if (alias != null) {
            throw wrong(alias.line, "the reference does not record " + alias.target);
        }
        return "the reference does not record " + expected.signal()
            + "; if it records it under another name, give an alias in " + file.getFileName();
    }

    /**
     * Throws if an alias was never used: the compiled model does not generate its
     * signal. Call it after every output was located.
     */
    public void checkAllUsed() {
        for (Map.Entry<String, Alias> alias : aliases.entrySet()) {
            if (!used.contains(alias.getKey())) {
                throw wrong(alias.getValue().line, "the compiled model does not generate " + alias.getKey());
            }
        }
    }

    private IllegalArgumentException wrong(int line, String problem) {
        return new IllegalArgumentException(file.getFileName() + ", line " + line + ": " + problem);
    }
}
