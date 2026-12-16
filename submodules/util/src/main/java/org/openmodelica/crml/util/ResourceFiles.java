package org.openmodelica.crml.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Copies of resources on disk, for tools such as omc that read files by name
 * and so cannot see a resource inside a jar, where {@link SafeResource} finds
 * it in a zip file system. Works the same for a resource in a folder.
 */
public final class ResourceFiles {

    private ResourceFiles() {
    }

    /**
     * Copies the file or folder {@code source}, of any file system, to
     * {@code target}, replacing whatever is there. The parent folders of
     * {@code target} are created.
     *
     * @return {@code target}
     */
    public static Path copy(Path source, Path target) throws IOException {
        deleteRecursively(target);
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path path : (Iterable<Path>) walk::iterator) {
                Path copy = resolve(target, source.relativize(path));
                if (Files.isDirectory(path)) {
                    Files.createDirectories(copy);
                } else {
                    Path parent = copy.toAbsolutePath().getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    Files.copy(path, copy);
                }
            }
        }
        return target;
    }

    /**
     * {@code relative} resolved against {@code base} name by name, so that
     * the two may be of different file systems, such as a path inside a jar
     * and a folder on disk, which {@link Path#resolve(Path)} refuses.
     */
    public static Path resolve(Path base, Path relative) {
        Path resolved = base;
        for (Path name : relative) {
            resolved = resolved.resolve(name.toString());
        }
        return resolved;
    }

    /** Deletes {@code path} and, if it is a folder, everything in it; nothing if it does not exist. */
    public static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(path)) {
            for (Path each : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(each);
            }
        }
    }
}
