/*******************************************************************************
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/.
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.birt.report.engine.layout.pdf.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import org.eclipse.birt.report.engine.content.ICellContent;
import org.eclipse.birt.report.engine.content.IRowContent;

/**
 * Retains the actual neighboring cells while a renderer streams a table.
 *
 * @since 4.27
 */
public final class CellBorderContext {
	private final Deque<TableRows> tables = new ArrayDeque<>();

	/**
	 * Opens a nested table's border context.
	 *
	 * @since 4.27
	 */
	public void startTable() {
		tables.push(new TableRows());
	}

	/**
	 * Restores the parent table's border context.
	 *
	 * @since 4.27
	 */
	public void endTable() {
		if (!tables.isEmpty()) {
			tables.pop();
		}
	}

	/**
	 * Records the new row while retaining the previous row and its cells.
	 *
	 * @since 4.27
	 */
	public void startRow(IRowContent row) {
		if (!tables.isEmpty()) {
			TableRows rows = tables.peek();
			rows.previous = rows.current;
			rows.current = new RowCells(row);
			if (rows.previous != null) {
				for (ICellContent cell : rows.previous.cells) {
					if (cell.getRow() < row.getRowID() && cell.getRow() + cell.getRowSpan() > row.getRowID()) {
						rows.current.cells.add(cell);
					}
				}
			}
		}
	}

	/**
	 * Records the actual computed content of the cell as it is emitted.
	 *
	 * @since 4.27
	 */
	public void startCell(ICellContent cell) {
		if (!tables.isEmpty() && cell.getParent() instanceof IRowContent row && matches(tables.peek().current, row)) {
			tables.peek().current.cells.add(cell);
		}
	}

	IRowContent getPreviousRow(IRowContent row) {
		for (TableRows rows : tables) {
			if (matches(rows.current, row)) {
				return rows.previous == null ? null : rows.previous.row;
			}
		}
		return null;
	}

	ICellContent getCell(IRowContent row, int column) {
		for (TableRows rows : tables) {
			RowCells cells = matches(rows.current, row) ? rows.current : rows.previous;
			if (matches(cells, row)) {
				for (ICellContent cell : cells.cells) {
					if (column >= cell.getColumn() && column < cell.getColumn() + cell.getColSpan()) {
						return cell;
					}
				}
				return null;
			}
		}
		return null;
	}

	private static boolean matches(RowCells cells, IRowContent row) {
		return cells != null && (cells.row == row || (row.getRowID() >= 0 && cells.row.getRowID() == row.getRowID()
				&& cells.row.getTable() == row.getTable()));
	}

	private static final class TableRows {
		RowCells current;
		RowCells previous;
	}

	private static final class RowCells {
		final IRowContent row;
		final List<ICellContent> cells = new ArrayList<>();

		RowCells(IRowContent row) {
			this.row = row;
		}
	}
}
