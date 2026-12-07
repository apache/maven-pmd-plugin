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

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

import org.apache.maven.plugin.logging.Log;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.FileUtils;

/**
 * Collects the source files, which should be analyzed by PMD or CPD.
 * Used by the report goals as well as by the check goals.
 */
class SourceFileCollector {
    private static final Supplier<String> NO_XREF = () -> null;

    private final Log log;

    private MavenProject project;

    private List<MavenProject> reactorProjects = Collections.emptyList();

    private List<String> compileSourceRoots;

    private List<String> testSourceRoots;

    private File[] excludeRoots;

    private List<String> includes;

    private List<String> excludes;

    private boolean includeTests;

    private boolean aggregate;

    private boolean aggregator;

    private Supplier<String> sourceXref = NO_XREF;

    private Supplier<String> testSourceXref = NO_XREF;

    SourceFileCollector(Log log) {
        this.log = log;
    }

    SourceFileCollector project(MavenProject project) {
        this.project = project;
        return this;
    }

    SourceFileCollector reactorProjects(List<MavenProject> reactorProjects) {
        this.reactorProjects = reactorProjects != null ? reactorProjects : Collections.emptyList();
        return this;
    }

    SourceFileCollector compileSourceRoots(List<String> compileSourceRoots) {
        this.compileSourceRoots = compileSourceRoots;
        return this;
    }

    SourceFileCollector testSourceRoots(List<String> testSourceRoots) {
        this.testSourceRoots = testSourceRoots;
        return this;
    }

    SourceFileCollector excludeRoots(File[] excludeRoots) {
        this.excludeRoots = excludeRoots;
        return this;
    }

    SourceFileCollector includes(List<String> includes) {
        this.includes = includes;
        return this;
    }

    SourceFileCollector excludes(List<String> excludes) {
        this.excludes = excludes;
        return this;
    }

    SourceFileCollector includeTests(boolean includeTests) {
        this.includeTests = includeTests;
        return this;
    }

    /**
     * @param aggregate the value of the deprecated parameter {@code aggregate}
     * @return this
     */
    SourceFileCollector aggregate(boolean aggregate) {
        this.aggregate = aggregate;
        return this;
    }

    /**
     * @param aggregator whether the sources of all modules should be collected
     * @return this
     */
    SourceFileCollector aggregator(boolean aggregator) {
        this.aggregator = aggregator;
        return this;
    }

    /**
     * @param sourceXref supplies the location of the source xref, only needed for the HTML report.
     *                   Might supply <code>null</code>.
     * @return this
     */
    SourceFileCollector sourceXref(Supplier<String> sourceXref) {
        this.sourceXref = sourceXref != null ? sourceXref : NO_XREF;
        return this;
    }

    /**
     * @param testSourceXref supplies the location of the test source xref, only needed for the HTML report.
     *                       Might supply <code>null</code>.
     * @return this
     */
    SourceFileCollector testSourceXref(Supplier<String> testSourceXref) {
        this.testSourceXref = testSourceXref != null ? testSourceXref : NO_XREF;
        return this;
    }

    /**
     * Collects the files to analyze.
     *
     * @return the files to analyze
     * @throws IOException if an I/O error occurs during construction of the
     *                     canonical paths of the files
     */
    Map<File, PmdFileInfo> collect() throws IOException {
        if (aggregate && !project.isExecutionRoot()) {
            return Collections.emptyMap();
        }

        Collection<File> excludeRootFiles = new HashSet<>();
        if (excludeRoots != null) {
            for (File file : excludeRoots) {
                if (file.isDirectory()) {
                    excludeRootFiles.add(file);
                }
            }
        }

        List<PmdFileInfo> directories = new ArrayList<>();

        List<String> effectiveCompileSourceRoots =
                compileSourceRoots != null ? compileSourceRoots : project.getCompileSourceRoots();
        if (effectiveCompileSourceRoots != null) {
            for (String root : effectiveCompileSourceRoots) {
                File sroot = new File(root);
                if (sroot.exists()) {
                    directories.add(new PmdFileInfo(project, sroot, sourceXref.get()));
                }
            }
        }

        List<String> effectiveTestSourceRoots =
                testSourceRoots != null ? testSourceRoots : project.getTestCompileSourceRoots();
        if (includeTests && effectiveTestSourceRoots != null) {
            for (String root : effectiveTestSourceRoots) {
                File sroot = new File(root);
                if (sroot.exists()) {
                    directories.add(new PmdFileInfo(project, sroot, testSourceXref.get()));
                }
            }
        }
        if (aggregator) {
            for (MavenProject localProject : getAggregatedProjects()) {
                List<String> localCompileSourceRoots = localProject.getCompileSourceRoots();
                for (String root : localCompileSourceRoots) {
                    File sroot = new File(root);
                    if (sroot.exists()) {
                        directories.add(new PmdFileInfo(localProject, sroot, sourceXref.get()));
                    }
                }
                if (includeTests) {
                    List<String> localTestCompileSourceRoots = localProject.getTestCompileSourceRoots();
                    for (String root : localTestCompileSourceRoots) {
                        File sroot = new File(root);
                        if (sroot.exists()) {
                            directories.add(new PmdFileInfo(localProject, sroot, testSourceXref.get()));
                        }
                    }
                }
            }
        }

        String excluding = getExcludes();
        log.debug("Exclusions: " + excluding);
        String including = getIncludes();
        log.debug("Inclusions: " + including);

        Map<File, PmdFileInfo> files = new TreeMap<>();

        for (PmdFileInfo finfo : directories) {
            log.debug("Searching for files in directory "
                    + finfo.getSourceDirectory().toString());
            File sourceDirectory = finfo.getSourceDirectory();
            if (sourceDirectory.isDirectory() && !isDirectoryExcluded(excludeRootFiles, sourceDirectory)) {
                List<File> newfiles = FileUtils.getFiles(sourceDirectory, including, excluding);
                for (File newfile : newfiles) {
                    files.put(newfile.getCanonicalFile(), finfo);
                }
            }
        }

        return files;
    }

    private boolean isDirectoryExcluded(Collection<File> excludedRootFiles, File sourceDirectoryToCheck) {
        for (File excludedDirectory : excludedRootFiles) {
            try {
                if (sourceDirectoryToCheck
                        .getCanonicalFile()
                        .toPath()
                        .startsWith(excludedDirectory.getCanonicalFile().toPath())) {
                    log.debug("Directory " + sourceDirectoryToCheck.getAbsolutePath()
                            + " has been excluded as it matches excludeRoot "
                            + excludedDirectory.getAbsolutePath());
                    return true;
                }
            } catch (IOException e) {
                log.warn("Error while checking whether " + sourceDirectoryToCheck + " should be excluded.", e);
            }
        }
        return false;
    }

    /**
     * Gets the comma separated list of effective include patterns.
     *
     * @return the comma separated list of effective include patterns, never <code>null</code>
     */
    private String getIncludes() {
        Collection<String> patterns = new LinkedHashSet<>();
        if (includes != null) {
            patterns.addAll(includes);
        }
        if (patterns.isEmpty()) {
            patterns.add("**/*.java");
        }
        return String.join(",", patterns);
    }

    /**
     * Gets the comma separated list of effective exclude patterns.
     *
     * @return the comma separated list of effective exclude patterns, never <code>null</code>
     */
    private String getExcludes() {
        Collection<String> patterns = new LinkedHashSet<>(FileUtils.getDefaultExcludesAsList());
        if (excludes != null) {
            patterns.addAll(excludes);
        }
        return String.join(",", patterns);
    }

    /**
     * Determines the modules of the current project, including transitive modules.
     * Note: same logic as in m-javadoc-p (MJAVADOC-134).
     *
     * @return the aggregated projects
     */
    Collection<MavenProject> getAggregatedProjects() {
        return getAggregatedProjects(project, reactorProjects);
    }

    static Collection<MavenProject> getAggregatedProjects(MavenProject project, List<MavenProject> reactorProjects) {
        Map<Path, MavenProject> reactorProjectsMap = new HashMap<>();
        for (MavenProject reactorProject : reactorProjects) {
            reactorProjectsMap.put(normalize(reactorProject.getBasedir()), reactorProject);
        }

        return modulesForAggregatedProject(project, reactorProjectsMap);
    }

    /**
     * Recursively add the modules of the aggregatedProject to the set of aggregatedModules.
     *
     * @param aggregatedProject the project being aggregated
     * @param reactorProjectsMap map of (still) available reactor projects
     */
    private static Set<MavenProject> modulesForAggregatedProject(
            MavenProject aggregatedProject, Map<Path, MavenProject> reactorProjectsMap) {
        // Maven does not supply an easy way to get the projects representing
        // the modules of a project. So we will get the paths to the base
        // directories of the modules from the project and compare with the
        // base directories of the projects in the reactor.

        if (aggregatedProject.getModules().isEmpty()) {
            return Collections.singleton(aggregatedProject);
        }

        List<Path> modulePaths = new LinkedList<>();
        for (String module : aggregatedProject.getModules()) {
            File moduleFile = new File(aggregatedProject.getBasedir(), module);
            // a module may point to its POM file instead of its directory, e.g. "module-a/pom.xml"
            if (moduleFile.isFile()) {
                moduleFile = moduleFile.getParentFile();
            }
            modulePaths.add(normalize(moduleFile));
        }

        Set<MavenProject> aggregatedModules = new LinkedHashSet<>();

        for (Path modulePath : modulePaths) {
            MavenProject module = reactorProjectsMap.remove(modulePath);
            if (module != null) {
                aggregatedModules.addAll(modulesForAggregatedProject(module, reactorProjectsMap));
            }
        }

        return aggregatedModules;
    }

    /**
     * Normalizes the path of a directory, so that module paths like {@code ./module-a} or
     * {@code ../module-a} match the base directories of the reactor projects.
     *
     * @param directory the directory
     * @return the absolute and normalized path of the directory
     */
    private static Path normalize(File directory) {
        return directory.toPath().toAbsolutePath().normalize();
    }
}
