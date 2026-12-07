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

File pmdXml = new File(basedir, 'target/pmd.xml')
assert pmdXml.exists()
File cpdXml = new File(basedir, 'target/cpd.xml')
assert cpdXml.exists()

// all modules must be analyzed, regardless of how they are declared:
// ./module-a, module-b/pom.xml and ./module-c/pom.xml (nested in group)
def sources = ['ModuleA.java', 'ModuleB.java', 'ModuleC.java']
for (String source : sources) {
    assert pmdXml.text.contains(source) : "PMD did not analyze " + source
    assert cpdXml.text.contains(source) : "CPD did not analyze " + source
}

def pmd = new groovy.xml.XmlSlurper().parse(pmdXml)
assert pmd.file.size() == 3
assert pmd.file.violation.findAll { it.@rule == 'EmptyCatchBlock' }.size() == 3

def cpd = new groovy.xml.XmlSlurper().parse(cpdXml)
assert cpd.duplication.size() == 1
assert cpd.duplication.file.size() == 3
