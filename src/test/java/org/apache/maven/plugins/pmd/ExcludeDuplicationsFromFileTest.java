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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.apache.maven.plugins.pmd.model.CpdFile;
import org.apache.maven.plugins.pmd.model.Duplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcludeDuplicationsFromFileTest {

    @TempDir
    private Path tempDir;

    private final ExcludeDuplicationsFromFile exclusions = new ExcludeDuplicationsFromFile();

    @BeforeEach
    void loadExclusions() throws Exception {
        Path file = tempDir.resolve("exclude-cpd.properties");
        Files.write(file, Arrays.asList("# comment", "", "org.example.A,,org.example.B", "  ", "org.example.C", ","));
        exclusions.loadExcludeFromFailuresData(file.toString());
    }

    @Test
    void listedClassesAreExcluded() {
        assertTrue(exclusions.isExcludedFromFailure(duplication("src/org/example/C.java")));
        assertTrue(exclusions.isExcludedFromFailure(duplication("src/org/example/A.java", "src/org/example/B.java")));
    }

    @Test
    void blankLinesAndEmptyNamesExcludeNothing() {
        assertFalse(exclusions.isExcludedFromFailure(duplication("src/org/example/Other.java")));
        assertFalse(exclusions.isExcludedFromFailure(
                duplication("src/org/example/A.java", "src/org/example/B.java", "src/org/example/Other.java")));
        assertEquals(2, exclusions.countExclusions());
    }

    private static Duplication duplication(String... paths) {
        Duplication duplication = new Duplication();
        for (String path : paths) {
            CpdFile file = new CpdFile();
            file.setPath(path);
            duplication.addFile(file);
        }
        return duplication;
    }
}
