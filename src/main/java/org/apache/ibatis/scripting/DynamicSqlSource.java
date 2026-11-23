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
package org.apache.ibatis.scripting;

import org.apache.ibatis.builder.SqlSourceUtils;
import org.apache.ibatis.extension.ParamType;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.SqlSource;
import org.apache.ibatis.reflection.ParamNameResolver;
import org.apache.ibatis.session.Configuration;

/**
 * @author Clinton Begin
 */
public class DynamicSqlSource implements SqlSource {

  private final SqlNode rootSqlNode;
  private final ParamNameResolver paramNameResolver;

  public DynamicSqlSource(SqlNode rootSqlNode) {
    this(rootSqlNode, null);
  }

  public DynamicSqlSource(SqlNode rootSqlNode, ParamNameResolver paramNameResolver) {
    this.rootSqlNode = rootSqlNode;
    this.paramNameResolver = paramNameResolver;
  }

  @Override
  public BoundSql getBoundSql(Configuration configuration, Object parameterObject, ParamType paramType) {
    DynamicContext context = new DynamicContext(configuration, parameterObject, null, paramNameResolver, true,
        paramType);
    rootSqlNode.apply(context);
    String sql = context.getSql();
    SqlSource sqlSource = SqlSourceUtils.buildStaticSqlSource(configuration, sql, context.getParameterMappings());
    BoundSql boundSql = sqlSource.getBoundSql(configuration, parameterObject, paramType);
    context.getBindings().forEach(boundSql::setAdditionalParameter);
    return boundSql;
  }

}
