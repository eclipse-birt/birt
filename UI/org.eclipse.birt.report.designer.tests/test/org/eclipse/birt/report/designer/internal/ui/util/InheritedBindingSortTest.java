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

import java.util.List;

import org.eclipse.birt.report.designer.internal.ui.dialogs.DataSetColumnBindingsFormPage;
import org.eclipse.birt.report.designer.internal.ui.views.dialogs.provider.DataSetColumnBindingsFormHandleProvider;
import org.eclipse.birt.report.model.api.DesignConfig;
import org.eclipse.birt.report.model.api.DesignEngine;
import org.eclipse.birt.report.model.api.ListHandle;
import org.eclipse.birt.report.model.api.ReportDesignHandle;
import org.eclipse.birt.report.model.api.ReportItemHandle;
import org.eclipse.birt.report.model.api.StructureFactory;
import org.eclipse.birt.report.model.api.elements.structures.ComputedColumn;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;

import com.ibm.icu.util.ULocale;

import junit.framework.TestCase;

public class InheritedBindingSortTest extends TestCase {
	public void testListInheritedBindingsPreserveSelection() {
		checkInheritedBindings(true);
	}

	public void testTableInheritedBindingsPreserveSelection() {
		checkInheritedBindings(false);
	}

	private void checkInheritedBindings(boolean list) {
		Display current = Display.getCurrent();
		Display display = current != null ? current : Display.getDefault();
		boolean ownsDisplay = current == null && display.getThread() == Thread.currentThread();
		try {
			display.syncExec(() -> {
				Shell shell = new Shell(display);
				ReportDesignHandle design = new DesignEngine(new DesignConfig()).newSessionHandle((ULocale) null)
						.createDesign();
				try {
					ListHandle parent = design.getElementFactory().newList("parent");
					ReportItemHandle child = list ? design.getElementFactory().newList("child")
							: design.getElementFactory().newTableItem("child", 1);
					design.getBody().add(parent);
					parent.getDetail().add(child);
					for (String name : List.of("zeta", "alpha", "beta")) {
						ComputedColumn column = StructureFactory.newComputedColumn(parent, name);
						column.setExpression("\"" + name + "\"");
						parent.addColumnBinding(column, false);
					}
					DataSetColumnBindingsFormHandleProvider provider = new DataSetColumnBindingsFormHandleProvider(false);
					TestPage page = new TestPage(shell, provider);
					page.setInput(List.of(child));
					Table table = page.getTable();
					assertEquals(3, table.getItemCount());
					assertFalse(child.getColumnBindings().iterator().hasNext());
					table.setSelection(0);
					table.notifyListeners(SWT.Selection, new Event());
					int[] indices = { 2, 0, 0 };
					for (int index : indices) {
						table.getColumn(0).notifyListeners(SWT.Selection, new Event());
						assertEquals(index, table.getSelectionIndex());
						assertEquals("zeta", table.getSelection()[0].getText(0));
						assertSame(parent, provider.getBindingObject());
						assertEquals(0, provider.getOriginalIndex(index));
					}
				} catch (Exception e) {
					throw new AssertionError(e);
				} finally {
					shell.dispose();
					design.close();
				}
			});
		} finally {
			if (ownsDisplay) {
				display.dispose();
			}
		}
	}

	private static class TestPage extends DataSetColumnBindingsFormPage {
		TestPage(Shell parent, DataSetColumnBindingsFormHandleProvider provider) {
			super(parent, provider);
		}

		Table getTable() {
			return table;
		}
	}
}
