/*
 *    Copyright 2009-2026 the original author or authors.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *       https://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */
package org.apache.ibatis.builder;

import java.util.Collections;

import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class SqlSourceUtilsTest {

  @Test
  void shrinkWhitespacesInSqlIsTrue() {
    String sqlFromXml = "\t\n\n  SELECT * \n        FROM user\n \t        WHERE user_id = 1\n\t  ";
    String actual = SqlSourceUtils.removeExtraWhitespaces(sqlFromXml);
    String shrankWhitespacesInSql = "SELECT * FROM user WHERE user_id = 1";
    Assertions.assertEquals(shrankWhitespacesInSql, actual);
  }

  @Test
  void inlinedSqlKeepsInjectionPayloadInsideStringLiteral() {
    Configuration configuration = new Configuration();
    ParameterMapping mapping = new ParameterMapping.Builder("name", String.class).build();

    BoundSql boundSql = SqlSourceUtils.getInlinedBoundSql(configuration, "SELECT * FROM users WHERE name = ?",
        Collections.singletonList(mapping), Collections.singletonMap("name", "' OR '1'='1' --"));

    Assertions.assertEquals("SELECT * FROM users WHERE name = ''' OR ''1''=''1'' --'", boundSql.getSql());
    Assertions.assertTrue(boundSql.getParameterMappings().isEmpty());
  }
}
