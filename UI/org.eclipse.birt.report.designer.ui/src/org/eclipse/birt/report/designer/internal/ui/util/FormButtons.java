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

import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Table;

/**
 * Enables the buttons next to a form table for its current selection.
 *
 * @since 4.27
 */
public final class FormButtons {

	private FormButtons() {
	}

	/**
	 * Enables Up when the selected row is not the first one and Down when it is
	 * not the last one.
	 *
	 * @param table the form table
	 * @param up    the Up button
	 * @param down  the Down button
	 */
	public static void updateMoveButtons(Table table, Button up, Button down) {
		int selectIndex = table.getSelectionIndex();
		int max = table.getItemCount() - 1;
		up.setEnabled(selectIndex > 0 && selectIndex <= max);
		down.setEnabled(selectIndex >= 0 && selectIndex < max);
	}

	/**
	 * Enables Delete and Edit when a row is selected.
	 *
	 * @param table  the form table
	 * @param delete the Delete button
	 * @param edit   the Edit button, or <code>null</code> if there is none
	 */
	public static void updateSelectionButtons(Table table, Button delete, Button edit) {
		int selectIndex = table.getSelectionIndex();
		boolean selected = selectIndex >= 0 && selectIndex < table.getItemCount();
		delete.setEnabled(selected);
		if (edit != null) {
			edit.setEnabled(selected);
		}
	}
}
