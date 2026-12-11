plugins {
    id("java")
}

dependencies {
    implementation(project(":util"))

    // The model constraint engine (org.openmodelica.crml.testutil.constraints) works on
    // any EMF model. Versions are the ones the root build pins for the whole project.
    val emfCoreVersion: String by rootProject.extra
    val emfCommonVersion: String by rootProject.extra
    implementation("org.eclipse.emf:org.eclipse.emf.ecore:$emfCoreVersion")
    implementation("org.eclipse.emf:org.eclipse.emf.common:$emfCommonVersion")

    implementation("com.j2html:j2html:1.6.0")

    // JUnit is part of this project's main code (ReportedTest, the report
    // listener), so the BOM that aligns its modules is declared there too;
    // the test configurations inherit it.
    implementation(platform("org.junit:junit-bom:5.10.1"))
    implementation("org.junit.jupiter:junit-jupiter")
    implementation("org.junit.platform:junit-platform-launcher")
    testImplementation("org.junit.platform:junit-platform-reporting")

    implementation("com.aventstack:extentreports:5.0.9")
}

tasks.test {
    useJUnitPlatform()

    testLogging {
        events("passed", "skipped", "failed")
    }
    ignoreFailures = true
}
