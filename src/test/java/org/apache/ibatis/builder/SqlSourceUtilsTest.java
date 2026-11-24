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

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.extension.ParamType;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlSource;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class SqlSourceUtilsTest {

  private static final String MAPPER_RESOURCE = "org/apache/ibatis/builder/SqlSourceUtilsTest.xml";

  private static final String SQL_FRAGMENT_RESOURCE = "org/apache/ibatis/builder/SqlSourceUtilsSqlFragments.xml";

  interface EvaluationMapper {

    String findById(@Param("id") Integer id);

    String findByConfiguredTable(@Param("id") Integer id);

    String findByDatabaseId(@Param("id") Integer id);

    String findByCriteria(Map<String, Object> criteria);

    String findByUserQuery(UserQuery query);

    String findByMultipleParams(@Param("id") Integer id, @Param("status") String status);
  }

  static class UserQuery {

    private final Integer id;

    private final String status;

    UserQuery(Integer id, String status) {
      this.id = id;
      this.status = status;
    }

    public Integer getId() {
      return id;
    }

    public String getStatus() {
      return status;
    }
  }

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

  @Test
  void parseScriptSqlSourceParsesScriptRoot() {
    Configuration configuration = new Configuration();

    SqlSource sqlSource = SqlSourceUtils.parseScriptSqlSource(configuration,
        "<script>SELECT * FROM users WHERE id = #{id}</script>");

    BoundSql boundSql = sqlSource.getBoundSql(configuration, Collections.singletonMap("id", 1));
    Assertions.assertEquals("SELECT * FROM users WHERE id = ?", boundSql.getSql());
  }

  @Test
  void parseScriptSqlSourceUsesConfigurationVariables() {
    Configuration configuration = new Configuration();
    Properties variables = new Properties();
    variables.setProperty("enabled", "true");
    configuration.setVariables(variables);

    SqlSource sqlSource = SqlSourceUtils.parseScriptSqlSource(configuration,
        "<script>SELECT * FROM users <if test=\"${enabled}\">WHERE id = #{id}</if></script>");

    BoundSql boundSql = sqlSource.getBoundSql(configuration, Collections.singletonMap("id", 1));
    Assertions.assertEquals("SELECT * FROM users  WHERE id = ?", boundSql.getSql());
  }

  @Test
  void parseScriptSqlSourceRejectsNonScriptRoot() {
    BuilderException exception = Assertions.assertThrows(BuilderException.class,
        () -> SqlSourceUtils.parseScriptSqlSource(new Configuration(), "<select>SELECT 1</select>"));

    Assertions.assertEquals("The script content must have a <script> root element.", exception.getMessage());
  }

  @Test
  void evaluationSqlUsesMapperMethodParameterNames() throws IOException {
    Configuration configuration = evaluationConfiguration();

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findById"), 7);

    Assertions.assertEquals("SELECT u.id, u.name FROM users u WHERE u.id = 7", sql);
    Assertions.assertEquals(ParamType.INDEXED, configuration.getDefaultParamType());
  }

  @Test
  void evaluationSqlUsesChooseWhenParameterIsNull() throws IOException {
    Configuration configuration = evaluationConfiguration();

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findById"), null);

    Assertions.assertEquals("SELECT u.id, u.name FROM users u WHERE u.deleted = 0", sql);
  }

  @Test
  void evaluationSqlUsesConfigurationVariables() throws IOException {
    Properties variables = new Properties();
    variables.setProperty("table", "users");
    Configuration configuration = evaluationConfiguration(null, variables);

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findByConfiguredTable"), 7);

    Assertions.assertEquals("SELECT u.id FROM users u WHERE u.id = 7", sql);
  }

  @Test
  void evaluationSqlSelectsStatementForConfiguredDatabaseId() throws IOException {
    Configuration configuration = evaluationConfiguration("mysql", null);

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findByDatabaseId"), 7);

    Assertions.assertEquals("SELECT id FROM users WHERE id = 7 LIMIT 1", sql);
  }

  @Test
  void evaluationSqlUsesDefaultStatementWithoutDatabaseId() throws IOException {
    Configuration configuration = evaluationConfiguration();

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findByDatabaseId"), 7);

    Assertions.assertEquals("SELECT id FROM users WHERE id = 7", sql);
  }

  @Test
  void evaluationSqlRendersNestedDynamicElements() throws IOException {
    Configuration configuration = evaluationConfiguration();
    Map<String, Object> criteria = new HashMap<>();
    criteria.put("minId", 10);
    criteria.put("statuses", List.of("ACTIVE", "PENDING"));
    criteria.put("keyword", "Ada");
    criteria.put("includeArchived", false);
    criteria.put("limit", 20);

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findByCriteria"), criteria);

    Assertions.assertEquals("SELECT u.id, u.name, u.status, u.created_at FROM users u "
        + "WHERE u.id >= 10 AND u.status IN ( 'ACTIVE' , 'PENDING' ) "
        + "AND (u.name LIKE '%Ada%' OR u.email LIKE '%Ada%') AND u.archived = 0 "
        + "ORDER BY u.created_at DESC LIMIT 20", sql);
  }

  @Test
  void evaluationSqlOmitsEmptyOptionalCriteria() throws IOException {
    Configuration configuration = evaluationConfiguration();
    Map<String, Object> criteria = new HashMap<>();
    criteria.put("statuses", Collections.emptyList());
    criteria.put("keyword", "");
    criteria.put("includeArchived", true);
    criteria.put("sortBy", "name");

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findByCriteria"), criteria);

    Assertions.assertEquals(
        "SELECT u.id, u.name, u.status, u.created_at FROM users u " + "WHERE u.archived IN (0, 1) ORDER BY u.name ASC",
        sql);
  }

  @Test
  void evaluationSqlResolvesPropertiesFromEntityParameter() throws IOException {
    Configuration configuration = evaluationConfiguration();
    UserQuery query = new UserQuery(7, "ACTIVE");

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findByUserQuery"), query);

    Assertions.assertEquals("SELECT u.id, u.status FROM users u WHERE u.id = 7 AND u.status = 'ACTIVE'", sql);
  }

  @Test
  void evaluationSqlResolvesMultipleNamedParameters() throws IOException {
    Configuration configuration = evaluationConfiguration();
    Map<String, Object> parameters = new HashMap<>();
    parameters.put("id", 7);
    parameters.put("status", "ACTIVE");

    String sql = SqlSourceUtils.evaluationSql(configuration, statementId("findByMultipleParams"), parameters);

    Assertions.assertEquals("SELECT u.id, u.status FROM users u WHERE u.id = 7 AND u.status = 'ACTIVE'", sql);
  }

  private static String statementId(String methodName) {
    return EvaluationMapper.class.getName() + "." + methodName;
  }

  private static Configuration evaluationConfiguration() throws IOException {
    return evaluationConfiguration(null, null);
  }

  private static Configuration evaluationConfiguration(String databaseId, Properties variables) throws IOException {
    Configuration configuration = new Configuration();
    configuration.setShrinkWhitespacesInSql(true);
    if (databaseId != null) {
      configuration.setDatabaseId(databaseId);
    }
    if (variables != null) {
      configuration.setVariables(variables);
    }
    try (InputStream inputStream = Resources.getResourceAsStream(SQL_FRAGMENT_RESOURCE)) {
      new XMLMapperBuilder(inputStream, configuration, SQL_FRAGMENT_RESOURCE, configuration.getSqlFragments()).parse();
    }
    try (InputStream inputStream = Resources.getResourceAsStream(MAPPER_RESOURCE)) {
      new XMLMapperBuilder(inputStream, configuration, MAPPER_RESOURCE, configuration.getSqlFragments(),
          EvaluationMapper.class).parse();
    }
    return configuration;
  }
}
