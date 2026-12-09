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

File pmdXml = new File( basedir, 'target/pmd.xml' )
assert pmdXml.exists()
String pmdXmlText = pmdXml.getText( 'UTF-8' )
def rules = ( pmdXmlText =~ /rule="([^"]+)"/ ).collect { it[1] } as Set

// selected single rules from codestyle.xml and custom.xml
assert rules.containsAll( [ 'UnnecessaryImport', 'ShortVariable', 'ShortClassName', 'ControlStatementBraces' ] )
// complete bestpractices.xml
assert rules.containsAll( [ 'UnusedPrivateField', 'UnusedLocalVariable' ] )

// rules of codestyle.xml and custom.xml which have not been selected
assert !rules.contains( 'LongVariable' )
assert !rules.contains( 'AtLeastOneConstructor' )
assert !rules.contains( 'CommentDefaultAccessModifier' )

// nothing else
assert rules == [ 'UnnecessaryImport', 'ShortVariable', 'ShortClassName', 'ControlStatementBraces',
                  'UnusedPrivateField', 'UnusedLocalVariable' ] as Set

// each configured ruleset is copied separately and named after the ruleset file
File rulesetsDir = new File( basedir, 'target/pmd/rulesets' )
for ( String name : [ '001-codestyle.xml', '002-bestpractices.xml', '003-custom.xml', '004-codestyle.xml', '005-custom.xml' ] ) {
    assert new File( rulesetsDir, name ).exists()
}
