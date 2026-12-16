package org.openmodelica.crml.testutil;

import static j2html.TagCreator.a;
import static j2html.TagCreator.br;
import static j2html.TagCreator.code;
import static j2html.TagCreator.details;
import static j2html.TagCreator.join;
import static j2html.TagCreator.p;
import static j2html.TagCreator.pre;
import static j2html.TagCreator.summary;

import j2html.tags.specialized.DetailsTag;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.opentest4j.TestAbortedException;

import com.aventstack.extentreports.AnalysisStrategy;
import com.aventstack.extentreports.ExtentReports;
import com.aventstack.extentreports.ExtentTest;
import com.aventstack.extentreports.model.Test;
import com.aventstack.extentreports.reporter.ExtentSparkReporter;

import org.openmodelica.crml.util.NaturalCompare;
import org.openmodelica.crml.util.SafeResource;

import static com.aventstack.extentreports.Status.FAIL;

public class SpecificationTestListener implements TestExecutionListener, AfterEachCallback, AfterAllCallback {

    // Static report state shared across all instances
    private static ExtentReports extentReport;
    private static volatile boolean reportInitialized = false;

    // True once testPlanExecutionStarted fires (ServiceLoader path active)
    private static volatile boolean serviceLoaderActive = false;

    // TestExecutionListener path: results keyed by TestIdentifier
    private static final Map<TestIdentifier, TestExecutionResult> RESULTS = new HashMap<>();

    // Extension path: results keyed by "className#displayName"
    private static final Map<String, TestExecutionResult.Status> EXT_STATUSES = new HashMap<>();
    private static final Map<String, Throwable> EXT_THROWABLES = new HashMap<>();
    private static final Map<String, List<String>> RESULTS_BY_CLASS = new HashMap<>();

    // Shared parameters (both paths), keyed by "className#displayName": two
    // classes may run the same files, and so have the same display names.
    private static final Map<String, Map<String, ? extends Object>> SHARED = new HashMap<>();

    /**
     * {@code content} inside a {@code <details>} element, closed by default, so
     * code, logs and tree dumps do not dominate the report. The summary line
     * shows the key and, when given, a short note such as the size.
     */
    private static DetailsTag collapsed(String key, String note, Object content) {
        return details(
            summary(note == null || note.isEmpty() ? key : key + " (" + note + ")"),
            join(content));
    }

    @java.lang.SuppressWarnings("squid:S4507") // Hide warning for printStackTrace; This is a utility for tests, and failure is nor critical.
    private static synchronized void initReport() {
        if (!reportInitialized) {
            // A task running a separate suite names its own report, so it does
            // not overwrite the one the test task wrote.
            ExtentSparkReporter reporter = new ExtentSparkReporter(System.getProperty("crml.test.report",
                "build" + java.io.File.separator + "test_report.html"));
            // The report's scripts, styles and fonts go into spark/ next to
            // it, instead of loading from CDNs, so it opens without internet
            // (e.g. from the test results bundle).
            reporter.config().enableOfflineMode(true);
            extentReport = new ExtentReports();
            extentReport.attachReporter(reporter);
            extentReport.setAnalysisStrategy(AnalysisStrategy.SUITE);
            try {
                reporter.config().setCss(new String(
                        Files.readAllBytes(SafeResource.get("res/org/openmodelica/crml/testutil/testreport.css")),
                        StandardCharsets.UTF_8
                ));
            } catch (IOException e) {
                e.printStackTrace();
            }

            reportInitialized = true;
        }
    }

    // -------------------------------------------------------------------------
    // TestExecutionListener path (ServiceLoader – works in VSCode, some IDEs)
    // -------------------------------------------------------------------------

    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        serviceLoaderActive = true;
        initReport();
        testPlan.getChildren(getRoot(testPlan)).forEach(testIdentifier -> {
            RESULTS.put(testIdentifier, null);
        });
    }

    @Override
    public void testPlanExecutionFinished(TestPlan testPlan) {
        testPlan.getChildren(getRoot(testPlan)).stream()
                .filter(SpecificationTestListener::isReportedTest)
                .forEach(klass -> {
            final ExtentTest testKlass = extentReport.createTest(getKlassName(klass.getUniqueId()));
            testPlan.getDescendants(klass).stream()
                    .sorted(Comparator.comparing(TestIdentifier::getDisplayName, NaturalCompare::compareStrings))
                    .forEach(test -> processTestNode(testKlass, test));
        });
        flushReport();
    }

    @Override
    public void executionFinished(TestIdentifier testIdentifier, TestExecutionResult testExecutionResult) {
        RESULTS.put(testIdentifier, testExecutionResult);
    }

    private void processTestNode(ExtentTest testKlass, TestIdentifier test) {
        if (test.getDisplayName().startsWith("simulateTestFile("))
            return;

        final TestExecutionResult testResult = RESULTS.get(test);
        if (testResult == null)
            return;

        processNode(testKlass, getKlassName(test.getUniqueId()), test.getDisplayName(), testResult.getStatus(),
                testResult.getThrowable().orElse(null));
    }

    // -------------------------------------------------------------------------
    // Extension path (AfterEachCallback / AfterAllCallback – works in Gradle)
    // -------------------------------------------------------------------------

    @Override
    public void afterEach(ExtensionContext context) throws Exception {
        String className = context.getRequiredTestClass().getName();
        String displayName = context.getDisplayName();
        SHARED.put(className + "#" + displayName, SharedParameter.asMap(context));

        TestExecutionResult.Status status;
        Throwable throwable = null;
        if (!context.getExecutionException().isPresent()) {
            status = TestExecutionResult.Status.SUCCESSFUL;
        } else {
            throwable = context.getExecutionException().get();
            status = (throwable instanceof TestAbortedException)
                    ? TestExecutionResult.Status.ABORTED
                    : TestExecutionResult.Status.FAILED;
        }
        EXT_STATUSES.put(className + "#" + displayName, status);
        if (throwable != null)
            EXT_THROWABLES.put(className + "#" + displayName, throwable);
        RESULTS_BY_CLASS.computeIfAbsent(className, k -> new ArrayList<>()).add(displayName);
    }

    @Override
    public void afterAll(ExtensionContext context) throws Exception {
        if (serviceLoaderActive)
            return; // TestExecutionListener path handles reporting

        initReport();

        String className = context.getRequiredTestClass().getName();
        List<String> testNames = RESULTS_BY_CLASS.getOrDefault(className, Collections.emptyList());
        if (testNames.isEmpty())
            return;

        final ExtentTest testKlass = extentReport.createTest(className);
        for (String displayName : testNames) {
            TestExecutionResult.Status status = EXT_STATUSES.get(className + "#" + displayName);
            Throwable throwable = EXT_THROWABLES.get(className + "#" + displayName);
            if (status == null)
                continue;
            processNode(testKlass, className, displayName, status, throwable);
        }
        flushReport();
    }

    // -------------------------------------------------------------------------
    // Shared node rendering
    // -------------------------------------------------------------------------

    private void processNode(ExtentTest testKlass, String className, String displayName,
            TestExecutionResult.Status status, Throwable throwable) {
        if (displayName.startsWith("simulateTestFile("))
            return;

        String name = "";
        Pattern patternIdx = Pattern.compile("^(\\[\\d+\\])");
        Matcher matcherIdx = patternIdx.matcher(displayName);
        if (matcherIdx.find())
            name += matcherIdx.group(1) + " ";

        Pattern patternPath = Pattern.compile("([^\\\\\\/]+\\.crml(?:\\.disabled)?)");
        Matcher matcherPath = patternPath.matcher(displayName);
        if (matcherPath.find())
            name += matcherPath.group(1);
        else
            // Not about a single file (e.g. a folder of models): the display
            // name, which already carries the index, is the best label.
            name = displayName;

        final ExtentTest node = testKlass.createNode(name);
        for (Entry<String, ? extends Object> entry : SHARED.getOrDefault(className + "#" + displayName, new HashMap<>()).entrySet()) {
            if (entry.getValue() instanceof Path) {
                // A file's contents are collapsed; its link stays visible.
                Path path = (Path) entry.getValue();
                try { 
                    String fileContent = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                    if (fileContent.indexOf('\0') >= 0) {
                        // Binary, such as a simulation result: only the link is useful.
                        throw new IOException(path + " is not a text file");
                    }
                    node.info(join(
                        collapsed(entry.getKey(), FormatUtil.lineCount(fileContent) + " lines",
                            pre(FormatUtil.numcode(fileContent))),
                        p(a(path.toString()).withHref(path.toUri().toString()))
                    ).render());
                } catch (Exception e) {
                    node.info(join(
                        p(join(entry.getKey(), br())),
                        p(a(path.toString()).withHref(path.toUri().toString()))
                    ).render());
                }     
            } else if (entry.getValue() instanceof CustomHtmlReporter) {
                CustomHtmlReporter reporter = (CustomHtmlReporter) entry.getValue();
                Object report;
                try {
                    report = reporter.report();
                } catch (Exception e) {
                    report = "<" + e.getClass().getSimpleName() + " while rendering report: " + e.getMessage() + ">";
                    node.log(FAIL, e);
                }
                if (reporter.collapsible()) {
                    node.info(collapsed(entry.getKey(), reporter.summary(), report).render());
                } else {
                    node.info(join(
                        p(join(entry.getKey(), br())),
                        report
                    ).render());
                }
            } else if (entry.getValue() instanceof String && "AST".equals(entry.getKey())) {
                    String ast = (String) entry.getValue();
                    node.info(details(
                        summary(entry.getKey()),
                        pre(code(ast))
                    ).render());
            } else {
                String value;
                try {
                    value = entry.getValue().toString();
                } catch (Exception e) {
                    value = "<" + e.getClass().getSimpleName() + " while rendering value: " + e.getMessage() + ">";
                    node.log(FAIL, e);
                }
                node.info(join(p(join(entry.getKey(), br())),
                        p(value)).render());
            }
        }

        switch (status) {
            case SUCCESSFUL:
                node.pass(status.toString());
                break;
            case FAILED:
                node.fail(status.toString());
                if (throwable != null)
                    node.log(FAIL, throwable);
                break;
            case ABORTED:
                node.skip(status.toString());
                break;
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * Writes the report with the test classes in natural order of their names.
     * The report lists classes in creation order, which follows execution (or
     * discovery) order and so looks random; sorting the live list just before
     * every flush fixes that for both reporting paths.
     */
    private static synchronized void flushReport() {
        List<Test> tests = extentReport.getReport().getTestList();
        synchronized (tests) {
            tests.sort(Comparator.comparing(Test::getName, NaturalCompare::compareStrings));
        }
        extentReport.flush();
    }

    /**
     * Whether {@code klass} is a {@link ReportedTest}. The listener is loaded
     * for every test run, so it sees classes that do not want a report.
     */
    private static boolean isReportedTest(TestIdentifier klass) {
        return klass.getSource()
                .filter(ClassSource.class::isInstance)
                .map(source -> ((ClassSource) source).getJavaClass())
                .map(ReportedTest.class::isAssignableFrom)
                .orElse(false);
    }

    private TestIdentifier getRoot(TestPlan testPlan) {
        return testPlan.getRoots().stream().findFirst().get();
    }

    private String getKlassName(String uniqueId) {
        return getKlassName(UniqueId.parse(uniqueId));
    }

    private String getKlassName(UniqueId uniqueId) {
        return uniqueId.getSegments().stream()
                .filter(segment -> segment.getType().equals("class"))
                .map(UniqueId.Segment::getValue)
                .collect(Collectors.joining());
    }
}
