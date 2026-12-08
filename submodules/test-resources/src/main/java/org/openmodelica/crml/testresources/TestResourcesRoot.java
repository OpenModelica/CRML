package org.openmodelica.crml.testresources;

import java.nio.file.Path;

import org.openmodelica.crml.util.SafeResource;

public final class TestResourcesRoot {
    public static final Path RESOURCES = SafeResource.get("testResourcesRoot").getParent();

    private TestResourcesRoot() {
    }
}
