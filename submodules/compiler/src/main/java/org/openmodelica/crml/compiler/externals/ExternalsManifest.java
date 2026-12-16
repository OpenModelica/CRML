package org.openmodelica.crml.compiler.externals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What a CRML model exposes to a verification tool: the classes with their
 * external variables and requirements, the external variables and sets of the
 * model, its instances and its requirements. Written as JSON by
 * {@link ExternalsJson}, built by {@link ExternalsExtractor}.
 *
 * <p>Immutable.
 */
public final class ExternalsManifest {

    /** One declared variable: its name, element type, size parameter (sets only) and source line. */
    public static final class Entry {
        private final String name;
        private final String type;
        private final String sizeParameter;
        private final int line;

        public Entry(String name, String type, String sizeParameter, int line) {
            this.name = name;
            this.type = type;
            this.sizeParameter = sizeParameter;
            this.line = line;
        }

        public String name() {
            return name;
        }

        /** The element type as written, without the set marker {@code {}}. */
        public String type() {
            return type;
        }

        /** The name of the size parameter of an external set; null for anything else. */
        public String sizeParameter() {
            return sizeParameter;
        }

        /** The line the declaration starts on, from 1; 0 if unknown. */
        public int line() {
            return line;
        }
    }

    /** One class of the model with its own external variables and requirements. */
    public static final class ClassEntry {
        private final String name;
        private final int line;
        private final List<Entry> externals;
        private final List<Entry> requirements;

        public ClassEntry(String name, int line, List<Entry> externals, List<Entry> requirements) {
            this.name = name;
            this.line = line;
            this.externals = copy(externals);
            this.requirements = copy(requirements);
        }

        public String name() {
            return name;
        }

        public int line() {
            return line;
        }

        public List<Entry> externals() {
            return externals;
        }

        public List<Entry> requirements() {
            return requirements;
        }
    }

    private final String model;
    private final String source;
    private final List<ClassEntry> classes;
    private final List<Entry> externals;
    private final List<Entry> sets;
    private final List<Entry> instances;
    private final List<Entry> requirements;

    public ExternalsManifest(String model, String source, List<ClassEntry> classes, List<Entry> externals,
            List<Entry> sets, List<Entry> instances, List<Entry> requirements) {
        this.model = model;
        this.source = source;
        this.classes = copy(classes);
        this.externals = copy(externals);
        this.sets = copy(sets);
        this.instances = copy(instances);
        this.requirements = copy(requirements);
    }

    /** The name of the model or library. */
    public String model() {
        return model;
    }

    /** The name of the CRML file, without directories. */
    public String source() {
        return source;
    }

    public List<ClassEntry> classes() {
        return classes;
    }

    /** The external variables of the model that are not sets. */
    public List<Entry> externals() {
        return externals;
    }

    /** The external sets of the model, each with its size parameter. */
    public List<Entry> sets() {
        return sets;
    }

    /** The objects of the model: single variables whose type is a class of the model. */
    public List<Entry> instances() {
        return instances;
    }

    /** The requirements of the model: Boolean or Requirement variables with a value. */
    public List<Entry> requirements() {
        return requirements;
    }

    private static <T> List<T> copy(List<T> list) {
        return Collections.unmodifiableList(new ArrayList<T>(list));
    }
}
