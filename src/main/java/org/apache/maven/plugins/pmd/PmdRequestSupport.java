/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.pmd;

import javax.inject.Inject;
import javax.inject.Named;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import net.sourceforge.pmd.lang.rule.RuleSetLoadException;
import net.sourceforge.pmd.lang.rule.RuleSetLoader;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugins.pmd.exec.PmdServiceExecutor;
import org.apache.maven.project.MavenProject;
import org.apache.maven.reporting.MavenReportException;
import org.apache.maven.toolchain.Toolchain;
import org.apache.maven.toolchain.ToolchainManager;
import org.codehaus.plexus.resource.ResourceManager;
import org.codehaus.plexus.resource.loader.FileResourceCreationException;
import org.codehaus.plexus.resource.loader.FileResourceLoader;
import org.codehaus.plexus.resource.loader.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Determines the parts of a {@link org.apache.maven.plugins.pmd.exec.PmdRequest}, that need
 * additional resolution: rulesets, auxclasspath and number of threads.
 * Used by the report goals as well as by the check goals.
 * <p>
 * Note: This component is intentionally not a singleton, as the {@link ResourceManager}
 * is configured with project specific search paths.
 */
@Named
public class PmdRequestSupport {
    private static final Logger LOG = LoggerFactory.getLogger(PmdRequestSupport.class);

    /**
     * Since PMD 7.31.0, the built-in rulesets are located below this path on the classpath,
     * but they are still referenced without it, e.g. {@code category/java/bestpractices.xml}.
     */
    private static final String PMD_RESOURCE_PREFIX = "META-INF/pmd/";

    /**
     * Used to locate configured rulesets. The rulesets could be on the plugin
     * classpath or in the local project file system.
     */
    private final ResourceManager locator;

    private final ConfigurationService configurationService;

    private final PmdServiceExecutor serviceExecutor;

    private final ToolchainManager toolchainManager;

    @Inject
    public PmdRequestSupport(
            ResourceManager locator,
            ConfigurationService configurationService,
            PmdServiceExecutor serviceExecutor,
            ToolchainManager toolchainManager) {
        this.locator = locator;
        this.configurationService = configurationService;
        this.serviceExecutor = serviceExecutor;
        this.toolchainManager = toolchainManager;
    }

    /**
     * Resolves the configured rulesets and copies them as files into the {@code rulesetsTargetDirectory}.
     *
     * @param project the current project
     * @param session the current session
     * @param rulesets the configured rulesets
     * @param rulesetsTargetDirectory the directory, into which the rulesets are copied
     * @return list of absolute file paths of ruleset files
     * @throws MavenReportException if a ruleset or a referenced single rule could not be found
     */
    public List<String> resolveRulesets(
            MavenProject project, MavenSession session, String[] rulesets, File rulesetsTargetDirectory)
            throws MavenReportException {
        // configure ResourceManager - will search for urls (URLResourceLoader) and files in various directories:
        // in the directory of the current project's pom file - note: extensions might replace the pom file on the fly
        locator.addSearchPath(
                FileResourceLoader.ID, project.getFile().getParentFile().getAbsolutePath());
        // in the current project's directory
        locator.addSearchPath(FileResourceLoader.ID, project.getBasedir().getAbsolutePath());
        // in the base directory - that's the directory of the initial pom requested to build,
        // e.g. the root of a multi-module build
        locator.addSearchPath(FileResourceLoader.ID, session.getRequest().getBaseDirectory());
        locator.setOutputDirectory(rulesetsTargetDirectory);

        String[] sets = new String[rulesets.length];
        try {
            for (int idx = 0; idx < rulesets.length; idx++) {
                String set = rulesets[idx];
                LOG.debug("Preparing ruleset: {}", set);
                String ruleName = determineRuleName(set);
                String rulesetFilename = determineRulesetFilename(set, ruleName);
                File ruleset = getRulesetAsFile(
                        rulesetFilename, getLocationTemp(ruleName == null ? set : rulesetFilename, idx + 1));
                if (null == ruleset) {
                    throw new MavenReportException("Could not resolve " + set);
                }
                // keep the reference to the single rule, e.g. /path/to/001-codestyle.xml/UnnecessaryImport
                sets[idx] = ruleName == null ? ruleset.getAbsolutePath() : ruleset.getAbsolutePath() + '/' + ruleName;
                if (ruleName != null) {
                    checkRuleExists(sets[idx], set);
                }
            }
        } catch (ResourceNotFoundException | FileResourceCreationException e) {
            throw new MavenReportException(e.getMessage(), e);
        }
        return Arrays.asList(sets);
    }

    /**
     * PMD only logs a warning for a reference to a single rule that does not match any rule.
     */
    private static void checkRuleExists(String resolvedReference, String configuredReference)
            throws MavenReportException {
        try {
            if (new RuleSetLoader()
                    .loadFromResource(resolvedReference)
                    .getRules()
                    .isEmpty()) {
                throw new MavenReportException(
                        "No rule found for " + configuredReference + ", the rule name is misspelled or deprecated");
            }
        } catch (RuleSetLoadException e) {
            throw new MavenReportException("Could not load the rule " + configuredReference, e);
        }
    }

    /**
     * Locates the ruleset under the given name first and then, like PMD does, below {@link #PMD_RESOURCE_PREFIX}.
     */
    private File getRulesetAsFile(String name, String outputFile)
            throws ResourceNotFoundException, FileResourceCreationException {
        try {
            return locator.getResourceAsFile(name, outputFile);
        } catch (ResourceNotFoundException e) {
            String builtInName = PMD_RESOURCE_PREFIX + (name.startsWith("/") ? name.substring(1) : name);
            try {
                return locator.getResourceAsFile(builtInName, outputFile);
            } catch (ResourceNotFoundException ignored) {
                // report the name as configured by the user
                throw e;
            }
        }
    }

    /**
     * Determines the name of the single rule a ruleset reference points to, if any.
     * Follows the PMD syntax {@code <ruleset>.xml/<RuleName>}, e.g.
     * {@code category/java/codestyle.xml/UnnecessaryImport}.
     *
     * @param ruleset the configured ruleset reference
     * @return the rule name, or {@code null} if the whole ruleset is referenced
     */
    static String determineRuleName(String ruleset) {
        String trimmed = ruleset.trim();
        int separatorIndex = trimmed.lastIndexOf('/');
        if (separatorIndex > 0
                && separatorIndex < trimmed.length() - 1
                && trimmed.substring(0, separatorIndex).toLowerCase(Locale.ROOT).endsWith(".xml")
                && !trimmed.toLowerCase(Locale.ROOT).endsWith(".xml")) {
            return trimmed.substring(separatorIndex + 1);
        }
        return null;
    }

    static String determineRulesetFilename(String ruleset, String ruleName) {
        String result = ruleset.trim();
        if (ruleName != null) {
            // strip the single rule, e.g. myruleset.xml/SingleRule -> myruleset.xml
            return result.substring(0, result.length() - ruleName.length() - 1);
        }

        String lowercase = result.toLowerCase(Locale.ROOT);
        if (lowercase.startsWith("http://") || lowercase.startsWith("https://") || lowercase.endsWith(".xml")) {
            return result;
        }

        // maybe a built-in ruleset name, e.g. java-design -> rulesets/java/design.xml
        int dashIndex = lowercase.indexOf('-');
        if (dashIndex > -1 && lowercase.indexOf('-', dashIndex + 1) == -1) {
            String language = result.substring(0, dashIndex);
            String rulesetName = result.substring(dashIndex + 1);
            return "rulesets/" + language + "/" + rulesetName + ".xml";
        }
        // fallback - no change of the given ruleset specifier
        return result;
    }

    /**
     * Convenience method to get the location of the specified file name.
     *
     * @param name     the name of the file whose location is to be resolved
     * @param position position in the list of rulesets (1-based)
     * @return a String that contains the absolute file name of the file
     */
    static String getLocationTemp(String name, int position) {
        String loc = name;
        if (loc.indexOf('/') != -1) {
            loc = loc.substring(loc.lastIndexOf('/') + 1);
        }
        if (loc.indexOf('\\') != -1) {
            loc = loc.substring(loc.lastIndexOf('\\') + 1);
        }

        // MPMD-127 in the case that the rules are defined externally on a URL,
        // we need to replace some special URL characters that cannot be
        // used in filenames on disk or produce awkward filenames.
        // Replace all occurrences of the following characters: ? : & = %
        loc = loc.replaceAll("[\\?\\:\\&\\=\\%]", "_");

        if (loc.endsWith(".xml")) {
            loc = loc.substring(0, loc.length() - 4);
        }
        loc = String.format("%03d-%s.xml", position, loc);

        LOG.debug("Before: {} After: {}", name, loc);
        return loc;
    }

    /**
     * Determines the auxclasspath for PMD's type resolution.
     *
     * @param project the current project
     * @param aggregatedProjects the aggregated projects or <code>null</code>, if not aggregating
     * @param includeTests whether to use the test classpath
     * @param language the language to analyze
     * @param targetJdk the target JDK
     * @param jdkToolchain the configured jdk toolchain requirements, might be <code>null</code>
     * @param session the current session
     * @return the auxclasspath
     * @throws MavenReportException if the classpath could not be determined
     */
    public String determineAuxClasspath(
            MavenProject project,
            Collection<MavenProject> aggregatedProjects,
            boolean includeTests,
            String language,
            String targetJdk,
            Map<String, String> jdkToolchain,
            MavenSession session)
            throws MavenReportException {
        try {
            List<String> classpath = new ArrayList<>();
            if (aggregatedProjects != null) {
                List<String> dependencies = new ArrayList<>();
                for (MavenProject localProject : aggregatedProjects) {
                    configurationService
                            .resolveDependenciesAsFile(localProject, aggregatedProjects, includeTests)
                            .forEach(file -> dependencies.add(file.getAbsolutePath()));
                    // Add the project's classes first
                    classpath.addAll(
                            includeTests
                                    ? localProject.getTestClasspathElements()
                                    : localProject.getCompileClasspathElements());
                }

                // Add the dependencies as last entries
                classpath.addAll(dependencies);
                classpath.removeIf(PmdRequestSupport::emptyOrNotExisting);

                LOG.debug("Using aggregated aux classpath: {}", classpath);
            } else {
                classpath.addAll(
                        includeTests ? project.getTestClasspathElements() : project.getCompileClasspathElements());
                classpath.removeIf(PmdRequestSupport::emptyOrNotExisting);

                LOG.debug("Using aux classpath: {}", classpath);
            }

            classpath.addAll(determineJavaRuntimeClasses(language, targetJdk, jdkToolchain, session));

            return String.join(File.pathSeparator, classpath);
        } catch (Exception e) {
            throw new MavenReportException(e.getMessage(), e);
        }
    }

    private static boolean emptyOrNotExisting(String entry) {
        Path path = Paths.get(entry);
        if (Files.isDirectory(path)) {
            boolean emptyDirectory = false;
            try (Stream<Path> stream = Files.list(path)) {
                emptyDirectory = !stream.findAny().isPresent();
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            if (emptyDirectory) {
                LOG.debug("Ignoring empty directory for aux classpath: {}", path);
                return true;
            }
        } else if (!Files.exists(path)) {
            LOG.debug("Ignoring non-existing entry for aux classpath: {}", path);
            return true;
        }
        return false;
    }

    /**
     * Resolves the target JDK: the explicit {@code targetJdk}, else {@code maven.compiler.release},
     * else {@code maven.compiler.source}.
     *
     * @param targetJdk the explicitly configured target JDK, might be <code>null</code>
     * @param release the value of {@code maven.compiler.release}, might be <code>null</code>
     * @param source the value of {@code maven.compiler.source}, might be <code>null</code>
     * @return the resolved target JDK or <code>null</code>, if none is set
     */
    public static String resolveTargetJdk(String targetJdk, String release, String source) {
        if (isNotBlank(targetJdk)) {
            return targetJdk;
        }
        if (isNotBlank(release)) {
            return release;
        }
        return isNotBlank(source) ? source : null;
    }

    private static boolean isNotBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private List<String> determineJavaRuntimeClasses(
            String language, String targetJdk, Map<String, String> jdkToolchain, MavenSession session) {
        if (!"java".equals(language) && null != language) {
            return Collections.emptyList();
        }
        if (targetJdk == null) {
            return Collections.emptyList();
        }

        Toolchain toolchain = serviceExecutor.getToolchain(jdkToolchain);
        if (toolchain == null) {
            List<Toolchain> toolchains =
                    toolchainManager.getToolchains(session, "jdk", Collections.singletonMap("version", targetJdk));
            if (toolchains != null && !toolchains.isEmpty()) {
                if (toolchains.size() > 1) {
                    LOG.warn(
                            "More than one toolchain found for jdk {}: {} - Using the first toolchain. Consider using <jdkToolchain> configuration parameter.",
                            targetJdk,
                            toolchains);
                }
                toolchain = toolchains.get(0);
            }
        }
        if (toolchain != null) {
            LOG.info("Toolchain in maven-pmd-plugin: {}", toolchain);
            String javaPath = toolchain.findTool("java");

            if (javaPath != null) {
                Path javaHome = Paths.get(javaPath).resolve("../..").normalize();
                Path runtimeJar = findJavaRuntimeJar(javaHome);
                if (runtimeJar != null) {
                    LOG.debug("Adding {} to aux classpath", runtimeJar);
                    return Collections.singletonList(runtimeJar.toString());
                }

                LOG.warn(
                        "Couldn't find java runtime classes in {}. Please make sure the java installation exists.",
                        javaHome);
            } else {
                LOG.warn(
                        "Couldn't find java executable for {}. Please double check your toolchains.xml for outdated entries.",
                        toolchain);
            }
        }

        // There is no toolchain configured or the toolchain config is invalid. In that case we let PMD fallback
        // to the current runtime and provide no explicit java runtime jars for the aux classpath.
        // This might be the wrong java version for targetJdk, but PMD might also be able to use
        // cross-version symbols (ct.sym, since PMD 7.31.0).
        // We just log debug here: This situation might be corrected by providing a proper toolchain
        // configuration, but it is not needed anymore with PMD 7.31.0.
        LOG.debug(
                "Couldn't find java runtime classes via toolchain configuration. PMD might warn about"
                        + " improper aux classpath. Please make sure to configure a toolchain for java version {}"
                        + " in your toolchains.xml. See also <https://maven.apache.org/plugins/maven-pmd-plugin/examples/targetJdk.html>.",
                targetJdk);
        return Collections.emptyList();
    }

    private static Path findJavaRuntimeJar(Path javaHome) {
        // Java 11+
        Path jrtFsJar = javaHome.resolve("lib/jrt-fs.jar");
        if (Files.isRegularFile(jrtFsJar)) {
            return jrtFsJar;
        }

        // Java 8 (javaHome is jre subdirectory)
        Path rtJar = javaHome.resolve("lib/rt.jar"); // Java 8
        if (Files.isRegularFile(rtJar)) {
            return rtJar;
        }

        // Java 8 (javaHome is top-level directory)
        Path rtJar2 = javaHome.resolve("jre/lib/rt.jar"); // Java 8
        if (Files.isRegularFile(rtJar2)) {
            return rtJar2;
        }

        return null;
    }

    /**
     * Essentially per org.apache.maven.cli.MavenCli.calculateDegreeOfConcurrency(String).
     *
     * @param executionThreadsString the thread request for this report
     * @param numberOfProcessors the number of processors available (for testability)
     * @return the (integer) number of threads, where a suffix of C means that a multiple of available cores is calculated.
     *         {@code 0} threads disables multi-threaded processing.
     */
    static Integer numThreadsConverter(String executionThreadsString, int numberOfProcessors) {
        if (executionThreadsString == null) {
            return null;
        }
        boolean isCoreMultiplied = executionThreadsString.endsWith("C");
        if (isCoreMultiplied) {
            executionThreadsString =
                    executionThreadsString.substring(0, executionThreadsString.length() - 1); // remove the C
            try {
                float f = Float.parseFloat(executionThreadsString);
                if (f <= 0.0f) {
                    throw new IllegalArgumentException(
                            "Invalid threads core multiplier value: '" + f + "C'. Value must be positive.");
                }
                return (int) (f * numberOfProcessors);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("'" + executionThreadsString + "' is not a float or integer");
            }
        }
        try {
            int numberOfThreads = Integer.parseInt(executionThreadsString);
            if (numberOfThreads < 0) {
                throw new IllegalArgumentException(
                        "Invalid threads '" + numberOfThreads + "'. Value must not be negative.");
            }
            return numberOfThreads;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + executionThreadsString + "' is not an integer");
        }
    }

    /**
     * Selects the exclude file of a goal.
     *
     * @param specific the PMD or CPD specific exclude file, might be <code>null</code> or empty
     * @param shared the exclude file shared by PMD and CPD
     * @return the specific exclude file if set, otherwise the shared one
     */
    static String resolveExcludeFromFailureFile(String specific, String shared) {
        return isNotBlank(specific) ? specific : shared;
    }

    /**
     * Converts the configured number of threads for the current machine.
     *
     * @param executionThreadsString the thread request
     * @return the number of threads, or <code>null</code> if not configured
     * @see #numThreadsConverter(String, int)
     */
    public static Integer numThreads(String executionThreadsString) {
        return numThreadsConverter(executionThreadsString, Runtime.getRuntime().availableProcessors());
    }
}
