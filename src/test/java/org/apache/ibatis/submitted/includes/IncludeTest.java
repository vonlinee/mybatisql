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
package org.apache.ibatis.submitted.includes;

import java.io.Reader;
import java.io.StringReader;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.apache.ibatis.BaseDataTest;
import org.apache.ibatis.builder.BuilderException;
import org.apache.ibatis.builder.xml.XMLIncludeTransformer;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

class IncludeTest {

  private static SqlSessionFactory sqlSessionFactory;

  @BeforeAll
  static void setUp() throws Exception {
    // create a SqlSessionFactory
    try (Reader reader = Resources.getResourceAsReader("org/apache/ibatis/submitted/includes/MapperConfig.xml")) {
      sqlSessionFactory = new SqlSessionFactoryBuilder().build(reader);
    }

    // populate in-memory database
    BaseDataTest.runScript(sqlSessionFactory, "org/apache/ibatis/submitted/includes/CreateDB.sql");
  }

  @Test
  void includes() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      final Integer result = sqlSession.selectOne("org.apache.ibatis.submitted.includes.mapper.selectWithProperty");
      Assertions.assertEquals(Integer.valueOf(1), result);
    }
  }

  @Test
  void parametrizedIncludes() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      sqlSession.selectOne("org.apache.ibatis.submitted.includes.mapper.select");
    }
  }

  @Test
  void shouldNamespaceBeResolvedAfterIncluded() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      Assertions.assertNotNull(sqlSession.selectList("org.apache.ibatis.submitted.includes.mapper.selectIds"));
    }
  }

  @Test
  void refAndRefidCannotBeUsedTogether() throws Exception {
    var document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(new InputSource(new StringReader("<include ref='fragment' refid='fragment'/>")));
    BuilderException exception = Assertions.assertThrows(BuilderException.class,
        () -> new XMLIncludeTransformer().applyIncludes(document.getDocumentElement(), null, Map.of()));
    Assertions.assertEquals("The 'ref' and 'refid' attributes cannot be used together", exception.getMessage());
  }

  @Test
  void includeRequiresRefOrRefid() throws Exception {
    Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(new InputSource(new StringReader("<include/>")));
    BuilderException exception = Assertions.assertThrows(BuilderException.class,
        () -> new XMLIncludeTransformer().applyIncludes(document.getDocumentElement(), null, Map.of()));
    Assertions.assertEquals("Include element requires either a 'ref' or 'refid' attribute", exception.getMessage());
  }
}
