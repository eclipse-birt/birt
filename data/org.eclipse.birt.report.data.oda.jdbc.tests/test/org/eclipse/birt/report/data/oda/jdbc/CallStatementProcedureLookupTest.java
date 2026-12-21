/*******************************************************************************
 * Copyright (c) 2026 Contributors to the Eclipse Foundation
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/.
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.birt.report.data.oda.jdbc;

import static org.junit.Assert.assertEquals;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.datatools.connectivity.oda.IParameterMetaData;
import org.junit.Before;
import org.junit.Test;

/**
 * Test case for the lookup of the parameters of a stored procedure call. A call
 * {@code schema.procedure} that finds nothing is retried with the procedure
 * name as package name, in the schema of the connection. The Oracle thin driver
 * reads an empty schema name as NULL and then searches every schema of the
 * database, so the retry has to name the schema of the connection.
 */
public class CallStatementProcedureLookupTest {

	private static final String PACKAGED_CALL = "{call MyPackage.GetDetails(?,?)}";
	private static final String PACKAGE = "MYPACKAGE";
	private static final String PROCEDURE = "GETDETAILS";
	private static final String CURRENT_SCHEMA = "APP_SCHEMA";

	private static final Object[] IN_PART_NO = { "P_PARTNO", DatabaseMetaData.procedureColumnIn, Types.NUMERIC,
			"NUMBER" };
	private static final Object[] OUT_WEIGHT = { "P_WEIGHT", DatabaseMetaData.procedureColumnOut, Types.VARCHAR,
			"VARCHAR2" };

	/** the lookups made, as "catalog|schema|procedure", null shown as null */
	private final List<String> lookups = new ArrayList<>();
	/** the parameters the database returns for a lookup */
	private final Map<String, List<Object[]>> parameters = new HashMap<>();
	private String currentSchema = CURRENT_SCHEMA;
	private boolean schemaLookupFails = false;
	private String failingLookup = null;

	@Before
	public void setUp() {
		lookups.clear();
		parameters.clear();
		currentSchema = CURRENT_SCHEMA;
		schemaLookupFails = false;
		failingLookup = null;
	}

	@Test
	public void testRetryLooksInTheSchemaOfTheConnectionFirst() throws Exception {
		returns(PACKAGE, "APP\\_SCHEMA", PROCEDURE);

		assertEquals(2, parameterMetaData().getParameterCount());

		assertEquals(Arrays.asList("null|" + PACKAGE + "|" + PROCEDURE, PACKAGE + "|APP\\_SCHEMA|" + PROCEDURE),
				lookups);
	}

	@Test
	public void testRetryFallsBackToTheEmptySchemaForProceduresReachedThroughSynonyms() throws Exception {
		returns(PACKAGE, "", PROCEDURE);

		assertEquals(2, parameterMetaData().getParameterCount());

		assertEquals(Arrays.asList("null|" + PACKAGE + "|" + PROCEDURE, PACKAGE + "|APP\\_SCHEMA|" + PROCEDURE,
				PACKAGE + "||" + PROCEDURE), lookups);
	}

	@Test
	public void testRetryUsesTheEmptySchemaWhenTheDriverCannotTellTheSchema() throws Exception {
		schemaLookupFails = true;
		returns(PACKAGE, "", PROCEDURE);

		assertEquals(2, parameterMetaData().getParameterCount());

		assertEquals(Arrays.asList("null|" + PACKAGE + "|" + PROCEDURE, PACKAGE + "||" + PROCEDURE), lookups);
	}

	@Test
	public void testRetryUsesTheEmptySchemaWhenTheConnectionHasNoSchema() throws Exception {
		currentSchema = null;
		returns(PACKAGE, "", PROCEDURE);

		assertEquals(2, parameterMetaData().getParameterCount());

		assertEquals(Arrays.asList("null|" + PACKAGE + "|" + PROCEDURE, PACKAGE + "||" + PROCEDURE), lookups);
	}

	@Test
	public void testRetryFallsBackWhenTheLookupInTheSchemaFails() throws Exception {
		failingLookup = PACKAGE + "|APP\\_SCHEMA|" + PROCEDURE;
		returns(PACKAGE, "", PROCEDURE);

		assertEquals(2, parameterMetaData().getParameterCount());

		assertEquals(Arrays.asList("null|" + PACKAGE + "|" + PROCEDURE, PACKAGE + "|APP\\_SCHEMA|" + PROCEDURE,
				PACKAGE + "||" + PROCEDURE), lookups);
	}

	@Test
	public void testFirstLookupThatFindsTheProcedureNeedsNoRetry() throws Exception {
		returns(null, PACKAGE, PROCEDURE);

		assertEquals(2, parameterMetaData().getParameterCount());

		assertEquals(Arrays.asList("null|" + PACKAGE + "|" + PROCEDURE), lookups);
	}

	private void returns(String catalog, String schema, String procedure) {
		parameters.put(catalog + "|" + schema + "|" + procedure, Arrays.asList(IN_PART_NO, OUT_WEIGHT));
	}

	private IParameterMetaData parameterMetaData() throws Exception {
		CallStatement statement = new CallStatement(connection());
		statement.prepare(PACKAGED_CALL);
		return statement.getParameterMetaData();
	}

	private Connection connection() {
		CallableStatement callable = proxy(CallableStatement.class, (p, method, args) -> defaultValue(method.getReturnType()));
		DatabaseMetaData metaData = proxy(DatabaseMetaData.class, (p, method, args) -> {
			switch (method.getName()) {
			case "getIdentifierQuoteString":
				return "\"";
			case "getSearchStringEscape":
				return "\\";
			case "storesUpperCaseIdentifiers":
			case "storesUpperCaseQuotedIdentifiers":
				return true;
			case "getProcedureColumns":
				return procedureColumns(args);
			default:
				return defaultValue(method.getReturnType());
			}
		});
		return proxy(Connection.class, (p, method, args) -> {
			switch (method.getName()) {
			case "getMetaData":
				return metaData;
			case "prepareCall":
				return callable;
			case "getSchema":
				if (schemaLookupFails) {
					throw new SQLException("no schema");
				}
				return currentSchema;
			default:
				return defaultValue(method.getReturnType());
			}
		});
	}

	private ResultSet procedureColumns(Object[] args) throws SQLException {
		String key = args[0] + "|" + args[1] + "|" + args[2];
		lookups.add(key);
		if (key.equals(failingLookup)) {
			throw new SQLException("lookup failed");
		}
		List<Object[]> rows = parameters.getOrDefault(key, new ArrayList<>());
		int[] position = { -1 };
		return proxy(ResultSet.class, (p, method, a) -> {
			switch (method.getName()) {
			case "next":
				return ++position[0] < rows.size();
			case "getString":
				return column(rows.get(position[0]), (String) a[0]);
			case "getInt":
				Object value = column(rows.get(position[0]), (String) a[0]);
				return value == null ? 0 : value;
			default:
				return defaultValue(method.getReturnType());
			}
		});
	}

	private static Object column(Object[] row, String name) {
		switch (name) {
		case "COLUMN_NAME":
			return row[0];
		case "COLUMN_TYPE":
			return row[1];
		case "DATA_TYPE":
			return row[2];
		case "TYPE_NAME":
			return row[3];
		default:
			return null;
		}
	}

	@SuppressWarnings("unchecked")
	private static <T> T proxy(Class<T> type, InvocationHandler handler) {
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler);
	}

	private static Object defaultValue(Class<?> type) {
		if (type == boolean.class) {
			return false;
		}
		if (type == int.class) {
			return 0;
		}
		if (type == long.class) {
			return 0L;
		}
		return null;
	}
}
