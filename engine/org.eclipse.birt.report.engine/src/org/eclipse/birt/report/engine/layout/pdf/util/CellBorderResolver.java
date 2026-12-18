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

import java.util.StringJoiner;

import org.eclipse.birt.report.engine.content.IBandContent;
import org.eclipse.birt.report.engine.content.ICellContent;
import org.eclipse.birt.report.engine.content.IColumn;
import org.eclipse.birt.report.engine.content.IContent;
import org.eclipse.birt.report.engine.content.IRowContent;
import org.eclipse.birt.report.engine.content.IStyle;
import org.eclipse.birt.report.engine.content.ITableContent;
import org.eclipse.birt.report.engine.content.ITableGroupContent;
import org.eclipse.birt.report.engine.content.impl.ReportContent;
import org.eclipse.birt.report.engine.executor.ExecutionContext;
import org.eclipse.birt.report.engine.ir.CellDesign;
import org.eclipse.birt.report.engine.ir.Expression;
import org.eclipse.birt.report.engine.ir.GridItemDesign;
import org.eclipse.birt.report.engine.ir.RowDesign;
import org.eclipse.birt.report.engine.ir.TableBandDesign;
import org.eclipse.birt.report.engine.ir.VisibilityDesign;
import org.eclipse.birt.report.engine.ir.VisibilityRuleDesign;
import org.eclipse.birt.report.engine.layout.LayoutUtil;
import org.eclipse.birt.report.engine.nLayout.area.impl.BorderConflictResolver;
import org.eclipse.birt.report.engine.nLayout.area.style.BorderInfo;

/** Resolves the cell edges from the report contents and available layout information. */
final class CellBorderResolver {

	private final ICellContent cell;
	private final IRowContent row;
	private final ITableContent table;
	private final CellBorderContext context;
	private final BorderConflictResolver resolver = new BorderConflictResolver();

	CellBorderResolver(ICellContent cell, CellBorderContext context) {
		this.cell = cell;
		this.context = context;
		row = cell.getParent() instanceof IRowContent parent ? parent : null;
		table = row == null ? null : row.getTable();
	}

	int getVerticalBorderWidth(boolean top) {
		IStyle cellStyle = cell.getComputedStyle();
		IStyle rowStyle = row == null ? null : row.getComputedStyle();
		if (row == null || table == null || cell.getColumn() < 0 || cell.getColSpan() < 1
				|| cell.getColumn() + cell.getColSpan() > table.getColumnCount()) {
			return width(top ? resolver.resolveTableTopBorder(null, rowStyle, null, cellStyle)
					: resolver.resolveTableBottomBorder(null, rowStyle, null, cellStyle));
		}
		IRowContent adjacent = getAdjacentRow(top);
		boolean outer = adjacent == null && isTableEdge(top);
		IStyle adjacentRowStyle = adjacent == null ? null : adjacent.getComputedStyle();
		int borderWidth = 0;
		for (int column = cell.getColumn(); column < cell.getColumn() + cell.getColSpan(); column++) {
			if (isColumnHidden(table, column)) {
				continue;
			}
			BorderInfo border;
			if (outer) {
				IStyle tableStyle = table.getComputedStyle();
				IStyle columnStyle = getColumnStyle(column);
				border = top ? resolver.resolveTableTopBorder(tableStyle, rowStyle, columnStyle, cellStyle)
						: resolver.resolveTableBottomBorder(tableStyle, rowStyle, columnStyle, cellStyle);
			} else {
				IStyle adjacentCellStyle = getCellStyle(adjacent, column);
				border = top ? resolver.resolveCellTopBorder(adjacentRowStyle, rowStyle, adjacentCellStyle, cellStyle)
						: resolver.resolveCellTopBorder(rowStyle, adjacentRowStyle, cellStyle, adjacentCellStyle);
			}
			borderWidth = Math.max(borderWidth, width(border));
		}
		return borderWidth;
	}

	int getHorizontalBorderWidth(boolean left) {
		IStyle cellStyle = cell.getComputedStyle();
		if (table == null) {
			return width(left ? resolver.resolveTableLeftBorder(null, null, null, cellStyle)
					: resolver.resolveTableRightBorder(null, null, null, cellStyle));
		}
		boolean before = left != table.isRTL();
		int column = before ? cell.getColumn() : cell.getColumn() + cell.getColSpan() - 1;
		while (column != cell.getColumn() && isColumnHidden(table, column)) {
			column--;
		}
		int adjacentColumn = before ? column - 1 : cell.getColumn() + cell.getColSpan();
		while (isColumnHidden(table, adjacentColumn)) {
			adjacentColumn += before ? -1 : 1;
		}
		IStyle columnStyle = getColumnStyle(column);
		if (adjacentColumn < 0 || adjacentColumn >= table.getColumnCount()) {
			IStyle tableStyle = table.getComputedStyle();
			IStyle rowStyle = row.getComputedStyle();
			return width(left ? resolver.resolveTableLeftBorder(tableStyle, rowStyle, columnStyle, cellStyle)
					: resolver.resolveTableRightBorder(tableStyle, rowStyle, columnStyle, cellStyle));
		}
		IStyle adjacentColumnStyle = getColumnStyle(adjacentColumn);
		IStyle adjacentCellStyle = getCellStyle(row, adjacentColumn);
		return width(left ? resolver.resolveCellLeftBorder(adjacentColumnStyle, columnStyle, adjacentCellStyle, cellStyle)
				: resolver.resolveCellLeftBorder(columnStyle, adjacentColumnStyle, cellStyle, adjacentCellStyle));
	}

	/** Returns whether the column exists and is hidden in the output format. */
	static boolean isColumnHidden(ITableContent table, int column) {
		return column >= 0 && column < table.getColumnCount()
				&& LayoutUtil.isHidden(table.getColumn(column), getOutputFormat(table), false, false);
	}

	/** Returns the column's position among the emitted columns, counted from the rendered cell. */
	private int getRenderedColumn(int column) {
		int rendered = context.getRenderedCell(cell).getColumn();
		for (int i = Math.min(column, cell.getColumn()); i < Math.max(column, cell.getColumn()); i++) {
			if (!isColumnHidden(table, i)) {
				rendered += column < cell.getColumn() ? -1 : 1;
			}
		}
		return rendered;
	}

	private IStyle getColumnStyle(int column) {
		if (column < 0 || column >= table.getColumnCount()) {
			return null;
		}
		IColumn content = table.getColumn(column);
		return content == null ? null : content.getComputedStyle();
	}

	/** Returns whether the row without a visible neighbor is at the table's edge. */
	private boolean isTableEdge(boolean top) {
		if (top && (row.getRowID() == 0 || isFirstRow())) {
			return true;
		}
		if (table.getGenerateBy() instanceof GridItemDesign) {
			return row.getRowID() >= 0;
		}
		IBandContent band = row.getBand();
		return !top && band != null && band.getBandType() == IBandContent.BAND_FOOTER
				&& band.getGenerateBy() instanceof TableBandDesign design && getBandRowIndex(design) >= 0;
	}

	private boolean isFirstRow() {
		return context != null && context.isFirstRow(row);
	}

	/** Returns the nearest visible row, or null if there is none or it is unknown. */
	private IRowContent getAdjacentRow(boolean top) {
		if (top && context != null) {
			// Hidden rows aren't rendered, so this is the previous visible row.
			IRowContent previous = context.getPreviousRow(row);
			if (previous != null) {
				return previous;
			}
		}
		if (row.getRowID() < 0 || top && isFirstRow()) {
			return null;
		}
		int step = top ? -1 : 1;
		int offset = top ? -1 : Math.max(1, cell.getRowSpan());
		IRowContent adjacent = getRow(offset);
		while (adjacent != null && isHidden(adjacent)) {
			offset += step;
			adjacent = getRow(offset);
		}
		return adjacent;
	}

	private IRowContent getRow(int offset) {
		int rowId = row.getRowID() + offset;
		if (rowId < 0) {
			return null;
		}
		IRowContent content = findRow(table, rowId);
		if (content != null) {
			return content;
		}
		RowDesign design = null;
		if (table.getGenerateBy() instanceof GridItemDesign grid && rowId < grid.getRowCount()) {
			design = grid.getRow(rowId);
		} else if (row.getBand() != null && row.getBand().getGenerateBy() instanceof TableBandDesign band) {
			int index = getBandRowIndex(band);
			if (index >= 0 && index + offset >= 0 && index + offset < band.getRowCount()) {
				design = band.getRow(index + offset);
			}
		}
		if (design == null) {
			return null;
		}
		// During run-and-render, neighboring rows may not have been materialized yet.
		// Use their declared styles when no computed report content is available.
		content = row.getReportContent().createRowContent();
		content.setParent(row.getParent());
		content.setGenerateBy(design);
		content.getStyle().setVisibleFormat(getConstantVisibleFormat(design.getVisibility()));
		return content;
	}

	/**
	 * Returns the formats in which the row is always hidden. Rules depending on data
	 * can't be evaluated before the row is executed, so such a row counts as visible.
	 */
	private static String getConstantVisibleFormat(VisibilityDesign visibility) {
		if (visibility == null) {
			return null;
		}
		StringJoiner formats = new StringJoiner(","); //$NON-NLS-1$
		for (int i = 0; i < visibility.count(); i++) {
			VisibilityRuleDesign rule = visibility.getRule(i);
			Expression expression = rule.getExpression();
			if (expression != null && expression.getType() != Expression.CONDITIONAL
					&& expression.getScriptText() != null
					&& Boolean.parseBoolean(expression.getScriptText().trim())) {
				formats.add(rule.getFormat());
			}
		}
		return formats.length() == 0 ? null : formats.toString();
	}

	private static boolean isHidden(IRowContent row) {
		return LayoutUtil.isHidden(row, getOutputFormat(row), false, false);
	}

	private static String getOutputFormat(IContent content) {
		ExecutionContext execution = content.getReportContent() instanceof ReportContent report
				? report.getExecutionContext()
				: null;
		return execution == null ? "" : execution.getOutputFormat(); //$NON-NLS-1$
	}

	private int getBandRowIndex(TableBandDesign band) {
		for (int i = 0; i < band.getRowCount(); i++) {
			if (band.getRow(i) == row.getGenerateBy()) {
				return i;
			}
		}
		return -1;
	}

	private static IRowContent findRow(IContent container, int rowId) {
		for (IContent child : container.getChildren()) {
			if (child instanceof IRowContent candidate && candidate.getRowID() == rowId) {
				return candidate;
			}
			if (child instanceof IBandContent || child instanceof ITableGroupContent) {
				IRowContent found = findRow(child, rowId);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	private IStyle getCellStyle(IRowContent row, int column) {
		if (row == null) {
			return null;
		}
		if (context != null) {
			ICellContent actual = context.getCell(row, getRenderedColumn(column));
			if (actual != null) {
				return actual.getComputedStyle();
			}
		}
		for (IContent child : row.getChildren()) {
			if (child instanceof ICellContent candidate && column >= candidate.getColumn()
					&& column < candidate.getColumn() + candidate.getColSpan()) {
				return candidate.getComputedStyle();
			}
		}
		if (row.getGenerateBy() instanceof RowDesign design) {
			for (CellDesign candidate : design.getCells()) {
				if (column >= candidate.getColumn() && column < candidate.getColumn() + candidate.getColSpan()) {
					ICellContent content = row.getReportContent().createCellContent();
					content.setParent(row);
					content.setGenerateBy(candidate);
					return content.getComputedStyle();
				}
			}
		}
		return null;
	}

	private static int width(BorderInfo border) {
		return border == null ? 0 : border.getWidth();
	}
}
