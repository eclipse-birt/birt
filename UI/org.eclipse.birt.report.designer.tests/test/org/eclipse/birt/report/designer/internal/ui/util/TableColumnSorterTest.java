/*******************************************************************************
 * Copyright (c) 2026 Contributors to the Eclipse Foundation
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/.
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors: See git history
 *******************************************************************************/

package org.eclipse.birt.report.designer.internal.ui.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;

import junit.framework.TestCase;

public class TableColumnSorterTest extends TestCase {

	public void testThreeClickSortPreservesSelection() {
		withTable(true, fixture -> {
			fixture.selectRow(3);
			fixture.clickAndAssert(fixture.nameColumn, SWT.UP, 3, 1, 3, 0, 2);
			fixture.clickAndAssert(fixture.nameColumn, SWT.DOWN, 3, 2, 0, 1, 3);
			fixture.clickAndAssert(fixture.nameColumn, SWT.NONE, 3, 0, 1, 2, 3);
		});
	}

	public void testTwoClickSortPreservesSelection() {
		withTable(false, fixture -> {
			fixture.selectRow(3);
			fixture.clickAndAssert(fixture.nameColumn, SWT.UP, 3, 1, 3, 0, 2);
			fixture.clickAndAssert(fixture.nameColumn, SWT.DOWN, 3, 2, 0, 1, 3);
			fixture.clickAndAssert(fixture.nameColumn, SWT.UP, 3, 1, 3, 0, 2);
		});
	}

	public void testThreeClickSortWithoutSelection() {
		withTable(true, fixture -> {
			fixture.table.deselectAll();
			fixture.clickAndAssert(fixture.nameColumn, SWT.UP, -1, 1, 3, 0, 2);
			fixture.clickAndAssert(fixture.nameColumn, SWT.DOWN, -1, 2, 0, 1, 3);
			fixture.clickAndAssert(fixture.nameColumn, SWT.NONE, -1, 0, 1, 2, 3);
		});
	}

	public void testTwoClickSortWithoutSelection() {
		withTable(false, fixture -> {
			fixture.table.deselectAll();
			fixture.clickAndAssert(fixture.nameColumn, SWT.UP, -1, 1, 3, 0, 2);
			fixture.clickAndAssert(fixture.nameColumn, SWT.DOWN, -1, 2, 0, 1, 3);
			fixture.clickAndAssert(fixture.nameColumn, SWT.UP, -1, 1, 3, 0, 2);
		});
	}

	public void testChangingColumnStartsAscending() {
		withTable(true, fixture -> {
			fixture.selectRow(3);
			fixture.clickAndAssert(fixture.nameColumn, SWT.UP, 3, 1, 3, 0, 2);
			fixture.clickAndAssert(fixture.nameColumn, SWT.DOWN, 3, 2, 0, 1, 3);
			fixture.clickAndAssert(fixture.otherColumn, SWT.UP, 3, 3, 2, 1, 0);
		});
	}

	private void withTable(boolean canRestoreModelOrder, Consumer<Fixture> test) {
		Display current = Display.getCurrent();
		Display display = current != null ? current : Display.getDefault();
		boolean ownsDisplay = current == null && display.getThread() == Thread.currentThread();
		try {
			display.syncExec(() -> {
				Shell shell = new Shell(display);
				try {
					test.accept(new Fixture(shell, canRestoreModelOrder));
				} finally {
					shell.dispose();
				}
			});
		} finally {
			if (ownsDisplay) {
				display.dispose();
			}
		}
	}

	private record Row(String name, String other) {
	}

	private static class Fixture implements TableColumnSorter.ISortable {

		// The two rows named "a" are distinct bindings with equal column text.
		private final List<Row> model = List.of(new Row("b", "z"), new Row("a", "y"), new Row("c", "x"),
				new Row("a", "w"));
		private final Table table;
		private final TableColumn nameColumn;
		private final TableColumn otherColumn;
		private int sortingColumn = -1;
		private int direction = SWT.NONE;
		private int cachedSelection;
		private int selectionChanges;

		Fixture(Shell shell, boolean canRestoreModelOrder) {
			table = new Table(shell, SWT.SINGLE);
			nameColumn = new TableColumn(table, SWT.NONE);
			otherColumn = new TableColumn(table, SWT.NONE);
			refresh();
			TableColumnSorter.install(table, this, canRestoreModelOrder, this::refresh, this::selectionChanged);
		}

		@Override
		public void setSortingColumnIndex(int index) {
			sortingColumn = index;
		}

		@Override
		public void setSortDirection(int dir) {
			direction = dir;
		}

		@Override
		public int getOriginalIndex(int pos) {
			return pos >= 0 && pos < model.size() ? model.indexOf(sortedRows().get(pos)) : -1;
		}

		@Override
		public int getShowIndex(int pos) {
			return pos >= 0 && pos < model.size() ? sortedRows().indexOf(model.get(pos)) : -1;
		}

		private List<Row> sortedRows() {
			List<Row> rows = new ArrayList<>(model);
			if (sortingColumn >= 0) {
				rows.sort(TableColumnSorter.byColumnText((row, column) -> column == 0 ? ((Row) row).name()
						: ((Row) row).other(), sortingColumn, direction));
			}
			return rows;
		}

		private void refresh() {
			table.removeAll();
			for (Row row : sortedRows()) {
				TableItem item = new TableItem(table, SWT.NONE);
				item.setText(new String[] { row.name(), row.other() });
				item.setData(row);
			}
			// Emulate FormPage restoring its cached display index during refresh.
			table.setSelection(cachedSelection);
		}

		private void selectionChanged() {
			cachedSelection = table.getSelectionIndex();
			selectionChanges++;
		}

		private void selectRow(int modelIndex) {
			table.setSelection(getShowIndex(modelIndex));
			cachedSelection = table.getSelectionIndex();
		}

		private void clickAndAssert(TableColumn column, int expectedDirection, int selectedModelIndex,
				int... expectedOrder) {
			int previousSelectionChanges = selectionChanges;
			column.notifyListeners(SWT.Selection, new Event());

			assertSame(expectedDirection == SWT.NONE ? null : column, table.getSortColumn());
			assertEquals(expectedDirection, table.getSortDirection());
			assertEquals(expectedDirection == SWT.NONE ? -1 : table.indexOf(column), sortingColumn);
			assertEquals(model.size(), table.getItemCount());
			for (int i = 0; i < expectedOrder.length; i++) {
				assertSame(model.get(expectedOrder[i]), table.getItem(i).getData());
			}
			if (selectedModelIndex >= 0) {
				assertEquals(1, table.getSelectionCount());
				assertSame(model.get(selectedModelIndex), table.getSelection()[0].getData());
			} else {
				assertEquals(0, table.getSelectionCount());
			}
			assertEquals(table.getSelectionIndex(), cachedSelection);
			assertEquals(previousSelectionChanges + 1, selectionChanges);
		}
	}
}
