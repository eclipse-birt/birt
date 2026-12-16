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

import java.util.Comparator;
import java.util.function.BiFunction;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;

import com.ibm.icu.text.Collator;

/**
 * Sorts the rows of a form table by the column whose header is clicked.
 *
 * @since 4.27
 */
public final class TableColumnSorter {

	/**
	 * The rows of a table that can be sorted by a column.
	 *
	 * @since 4.27
	 */
	public interface ISortable {

		/**
		 * Sets the column to sort by.
		 *
		 * @param index the column index, or -1 for the model order
		 */
		void setSortingColumnIndex(int index);

		/**
		 * Sets the sort direction.
		 *
		 * @param dir {@link SWT#UP} or {@link SWT#DOWN}
		 */
		void setSortDirection(int dir);

		/**
		 * Returns the model position of a row.
		 *
		 * @param pos the row as shown
		 * @return the model position, or -1 if there is no such row
		 */
		int getOriginalIndex(int pos);

		/**
		 * Returns the row that shows a model position.
		 *
		 * @param pos the model position
		 * @return the row as shown, or -1 if there is no such row
		 */
		int getShowIndex(int pos);
	}

	private TableColumnSorter() {
	}

	/**
	 * Compares rows by the collated text shown in a column.
	 *
	 * @param columnText returns the text of a row in a column; <code>null</code>
	 *                   is compared as an empty text
	 * @param column     the column index
	 * @param dir        {@link SWT#UP} for ascending, otherwise descending
	 * @return the comparator
	 */
	public static Comparator<Object> byColumnText(BiFunction<Object, Integer, String> columnText, int column,
			int dir) {
		Collator collator = Collator.getInstance();
		Comparator<Object> ascending = (o1, o2) -> collator.compare(textOf(columnText.apply(o1, column)),
				textOf(columnText.apply(o2, column)));
		return dir == SWT.UP ? ascending : ascending.reversed();
	}

	private static String textOf(String text) {
		return text == null ? "" : text; //$NON-NLS-1$
	}

	/**
	 * Sorts the rows when a column header is clicked and keeps the selected row
	 * selected. A click on a new column sorts it ascending, a click on the sorted
	 * column reverses it or, if <code>canRestoreModelOrder</code> and it is
	 * descending, returns to the model order.
	 *
	 * @param table                 the table
	 * @param sortable              the rows
	 * @param canRestoreModelOrder  whether a third click returns to the model order
	 * @param refresh               shows the rows in their new order
	 * @param selectionChanged      updates the selection state after restoring it
	 */
	public static void install(Table table, ISortable sortable, boolean canRestoreModelOrder, Runnable refresh,
			Runnable selectionChanged) {
		Listener listener = e -> {
			int modelPos = table.getSelectionIndex() > -1 ? sortable.getOriginalIndex(table.getSelectionIndex())
					: -1;
			TableColumn column = (TableColumn) e.widget;
			if (table.getSortColumn() != column) {
				table.setSortColumn(column);
				table.setSortDirection(SWT.UP);
				sortable.setSortingColumnIndex(table.indexOf(column));
			} else if (table.getSortDirection() == SWT.UP) {
				table.setSortDirection(SWT.DOWN);
			} else if (canRestoreModelOrder) {
				table.setSortColumn(null);
				table.setSortDirection(SWT.NONE);
				sortable.setSortingColumnIndex(-1);
			} else {
				table.setSortDirection(SWT.UP);
			}
			if (table.getSortColumn() != null) {
				sortable.setSortDirection(table.getSortDirection());
			}
			refresh.run();
			if (modelPos > -1) {
				table.setSelection(sortable.getShowIndex(modelPos));
			} else {
				table.deselectAll();
			}
			selectionChanged.run();
		};
		for (TableColumn column : table.getColumns()) {
			column.addListener(SWT.Selection, listener);
		}
	}
}
