/*******************************************************************************
 * Copyright (c) 2026 Contributors to the Eclipse Foundation
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/.
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *   See git history
 *******************************************************************************/

package org.eclipse.birt.core.i18n.test;

import org.eclipse.birt.core.i18n.ResourceHandle;

import com.ibm.icu.util.ULocale;

import junit.framework.TestCase;

/**
 * Tests which of the message files next to this class is chosen for a locale.
 */
public class ResourceHandleTest extends TestCase {

	private static class TestResourceHandle extends ResourceHandle {
		TestResourceHandle(String locale) {
			super(new ULocale(locale));
		}
	}

	private static void assertFile(String expected, String locale) {
		assertEquals(locale, expected, new TestResourceHandle(locale).getMessage("file")); //$NON-NLS-1$
	}

	public void testLocaleWithoutScript() {
		assertFile("zh_CN", "zh_CN"); //$NON-NLS-1$ //$NON-NLS-2$
	}

	public void testScriptIsIgnoredWithoutFileForIt() {
		assertFile("zh_CN", "zh_Hans_CN"); //$NON-NLS-1$ //$NON-NLS-2$
	}

	public void testFileForScriptComesFirst() {
		assertFile("zh_Hant", "zh_Hant_TW"); //$NON-NLS-1$ //$NON-NLS-2$
	}

	public void testLanguageFileWithoutFileForCountry() {
		assertFile("zh", "zh_Hans_SG"); //$NON-NLS-1$ //$NON-NLS-2$
	}
}
