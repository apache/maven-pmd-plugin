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
package org.apache.maven.plugins.pmd.exec;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.List;

import net.sourceforge.pmd.PMDVersion;
import net.sourceforge.pmd.lang.rule.RuleSetLoadException;
import net.sourceforge.pmd.lang.rule.RuleSetLoader;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.reporting.MavenReportException;
import org.apache.maven.toolchain.ToolchainManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service for executing PMD.
 * <p>
 * Every execution writes the XML result file {@code pmd.xml} into the
 * {@link PmdRequest#getTargetDirectory() target directory}, even if there are no files to process.
 * This file is consumed by the check goals and can be consumed by other tools.
 */
@Named
@Singleton
public class PmdServiceExecutor extends ServiceExecutor {
    private static final Logger LOG = LoggerFactory.getLogger(PmdServiceExecutor.class);

    @Inject
    public PmdServiceExecutor(ToolchainManager toolchainManager, Provider<MavenSession> sessionProvider) {
        super(toolchainManager, sessionProvider);
    }

    public PmdResult execute(PmdRequest request) throws MavenReportException {
        if (request.getFiles().isEmpty()) {
            // When there are no files found to process, we do not need to execute PMD,
            // but an invalid ruleset must still fail the build
            checkRulesets(request.getRulesets());
            LOG.info("No files found to process. Skipping PMD execution.");
            return createEmptyPmdResult(request);
        }

        LOG.info("PMD version: {}", PMDVersion.VERSION);

        // make sure the class loaders are correct and call this in the same JVM
        ClassLoader origLoader = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(PmdExecutor.class.getClassLoader());
            PmdExecutor executor = new PmdExecutor(request);
            return executor.run();
        } finally {
            Thread.currentThread().setContextClassLoader(origLoader);
        }
    }

    private static void checkRulesets(List<String> rulesets) throws MavenReportException {
        try {
            new RuleSetLoader().loadFromResources(rulesets);
        } catch (RuleSetLoadException e) {
            throw new MavenReportException("The ruleset could not be loaded", e);
        }
    }

    private PmdResult createEmptyPmdResult(PmdRequest request) throws MavenReportException {
        try {
            Path pmdXml = Paths.get(request.getTargetDirectory(), "pmd.xml");
            Files.createDirectories(pmdXml.getParent());
            Files.write(pmdXml, Collections.singletonList("<pmd></pmd>"), Charset.forName(request.getOutputEncoding()));
            if (request.isIncludeXmlInReports()) {
                Path reportPmdXml = Paths.get(request.getReportOutputDirectory(), "pmd.xml");
                Files.createDirectories(reportPmdXml.getParent());
                Files.copy(pmdXml, reportPmdXml, StandardCopyOption.REPLACE_EXISTING);
            }
            return new PmdResult(pmdXml.toFile(), request.getOutputEncoding());
        } catch (IOException e) {
            throw new MavenReportException("Couldn't create empty pmd.xml file", e);
        }
    }
}
