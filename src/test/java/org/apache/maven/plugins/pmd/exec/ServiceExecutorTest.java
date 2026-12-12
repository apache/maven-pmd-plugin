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

import javax.inject.Provider;

import java.util.Collections;
import java.util.Map;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.toolchain.Toolchain;
import org.apache.maven.toolchain.ToolchainManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ServiceExecutorTest {

    private static final Map<String, String> SELECTOR = Collections.singletonMap("version", "11");

    private ToolchainManager toolchainManager;

    private Toolchain selected;

    private Toolchain fromBuildContext;

    private PmdServiceExecutor executor;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        toolchainManager = mock(ToolchainManager.class);
        selected = mock(Toolchain.class);
        fromBuildContext = mock(Toolchain.class);

        MavenSession session = mock(MavenSession.class);
        Provider<MavenSession> sessionProvider = mock(Provider.class);
        when(sessionProvider.get()).thenReturn(session);

        when(toolchainManager.getToolchains(eq(session), eq("jdk"), anyMap()))
                .thenReturn(Collections.singletonList(selected));
        when(toolchainManager.getToolchainFromBuildContext(eq("jdk"), any(MavenSession.class)))
                .thenReturn(fromBuildContext);

        executor = new PmdServiceExecutor(toolchainManager, sessionProvider);
    }

    @Test
    void configuredToolchainIsUsed() {
        assertSame(selected, executor.getToolchain(SELECTOR));
    }

    @Test
    void buildContextToolchainIsUsedWithoutSelector() {
        assertSame(fromBuildContext, executor.getToolchain(null));
    }

    @Test
    void buildContextToolchainIsUsedWhenSelectorMatchesNothing() {
        when(toolchainManager.getToolchains(any(MavenSession.class), eq("jdk"), anyMap()))
                .thenReturn(Collections.emptyList());
        assertSame(fromBuildContext, executor.getToolchain(SELECTOR));
    }
}
