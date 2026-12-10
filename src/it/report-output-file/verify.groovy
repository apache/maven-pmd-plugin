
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

File buildLog = new File(basedir, 'build.log')
assert buildLog.exists()

// the default result files are always written
File pmdXml = new File(basedir, 'target/pmd.xml')
File pmdCsv = new File(basedir, 'target/pmd.csv')
File cpdXml = new File(basedir, 'target/cpd.xml')
File cpdCsv = new File(basedir, 'target/cpd.csv')
assert pmdXml.exists()
assert pmdCsv.exists()
assert cpdXml.exists()
assert cpdCsv.exists()

// each tool writes its own additional file, with the content of its result in the configured format
File customPmd = new File(basedir, 'target/custom/reports/my-pmd.csv')
File customCpd = new File(basedir, 'target/custom/reports/my-cpd.csv')
assert customPmd.exists()
assert customCpd.exists()
assert customPmd.getText('UTF-8') == pmdCsv.getText('UTF-8')
assert customCpd.getText('UTF-8') == cpdCsv.getText('UTF-8')
assert customPmd.getText('UTF-8').contains('Foo.java')
