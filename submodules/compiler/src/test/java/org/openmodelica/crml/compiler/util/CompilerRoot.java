package org.openmodelica.crml.compiler.util;

import java.nio.file.Path;
import java.nio.file.Paths;

import org.openmodelica.crml.testresources.TestResourcesRoot;

public class CompilerRoot {
    public static Path RESOURCES = TestResourcesRoot.RESOURCES;
    public static Path OUT = Paths.get("build","testSuiteGenerated");
}
