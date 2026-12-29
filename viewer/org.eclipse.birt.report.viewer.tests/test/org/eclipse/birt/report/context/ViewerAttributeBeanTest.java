/*************************************************************************************
 * Copyright (c) 2022 Remain Software.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/.
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     Remain Software - Initial implementation.
 ************************************************************************************/
package org.eclipse.birt.report.context;

import java.io.File;
import java.io.IOException;

import org.eclipse.birt.report.IBirtConstants;
import org.eclipse.birt.report.exception.ViewerException;
import org.eclipse.birt.report.resource.ResourceConstants;
import org.eclipse.birt.report.utility.ParameterAccessor;
import org.eclipse.birt.report.viewer.util.BaseTestCase;
import org.junit.Test;

/**
 *
 * Test the VBA.
 *
 */
public class ViewerAttributeBeanTest extends BaseTestCase {

	@Override
	protected void setUp() throws Exception {
		ParameterAccessor.reset();
		super.setUp();
	}

	@Override
	protected void tearDown() throws Exception {
		// the settings are static, so don't leave them to the next test class
		ParameterAccessor.reset();
		super.tearDown();
	}

	/**
	 * Extensions with invalid characters are not allowed.
	 *
	 * @throws ViewerException
	 */
	@Test
	public void testCheckExtensionAllowedForRPTDocument() throws ViewerException {
		ViewerAttributeBean.checkExtensionAllowedForRPTDocument("report");
		ViewerAttributeBean.checkExtensionAllowedForRPTDocument("report.pdf");
	}

	/**
	 * Extensions with invalid characters are not allowed.
	 *
	 * @throws ViewerException
	 */
	@Test
	public void testDisallowEmptyExtension() throws ViewerException {

		try {
			ViewerAttributeBean.checkExtensionAllowedForRPTDocument("report.");
		} catch (Exception e) {
			return;
		}

		fail("invalid extension accepted");
	}

	/**
	 * Extensions with invalid characters are not allowed.
	 *
	 * @throws ViewerException
	 */
	@Test
	public void testCheckExtensionAllowedForRPTDocument3() throws ViewerException {

		try {
			ViewerAttributeBean.checkExtensionAllowedForRPTDocument("./file.jsp/.");
		} catch (Exception e) {
			return;
		}

		fail("invalid extension accepted");
	}

	/**
	 * Extensions with invalid characters are not allowed.
	 *
	 * @throws ViewerException
	 */
	@Test
	public void testDocumentIsDirectory() throws ViewerException {

		try {
			ViewerAttributeBean.checkExtensionAllowedForRPTDocument("./file.jsp/");
		} catch (Exception e) {
			return;
		}
		fail("invalid extension accepted");
	}

	/**
	 * Extensions with invalid characters are not allowed.
	 *
	 * @throws ViewerException
	 */
	@Test
	public void testValidDirectoryAndFile() throws ViewerException {
		try {
			ViewerAttributeBean.checkExtensionAllowedForRPTDocument("./file/hello.jsp/.test/blok.pdf");
		} catch (Exception e) {
			fail("valid extension not accepted");
		}
	}

	/**
	 * An existing document is only deleted if the viewer settings allow its path,
	 * its extension and the resource folder.
	 *
	 * @throws IOException
	 */
	@Test
	public void testDeleteOnlyAllowedDocument() throws IOException {
		File tempFolder = new File(System.getProperty("java.io.tmpdir")); //$NON-NLS-1$
		assertDocumentDeleted(true, ".rptdocument", tempFolder); //$NON-NLS-1$
		assertDocumentDeleted(false, ".jsp", tempFolder); //$NON-NLS-1$

		ParameterAccessor.reset();
		context.setInitParameter(ParameterAccessor.INIT_PARAM_WORKING_FOLDER_ACCESS_ONLY, "true"); //$NON-NLS-1$
		ParameterAccessor.initParameters(context);
		assertDocumentDeleted(true, ".rptdocument", root); //$NON-NLS-1$
		assertDocumentDeleted(false, ".rptdocument", tempFolder); //$NON-NLS-1$

		// a relative resource folder is not in the working folder
		request.addParameter(ParameterAccessor.PARAM_RESOURCE_FOLDER, "resource"); //$NON-NLS-1$
		assertDocumentDeleted(false, ".rptdocument", root); //$NON-NLS-1$
	}

	/**
	 * A document cannot be a URL if only the working folder can be accessed.
	 */
	@Test
	public void testDocumentUrl() {
		ParameterAccessor.reset();
		context.setInitParameter(ParameterAccessor.INIT_PARAM_WORKING_FOLDER_ACCESS_ONLY, "true"); //$NON-NLS-1$
		context.setInitParameter(ParameterAccessor.INIT_PARAM_URL_REPORT_PATH_POLICY, ParameterAccessor.POLICY_ALL);
		ParameterAccessor.initParameters(context);

		request.setServletPath(IBirtConstants.SERVLET_PATH_RUN);
		request.addParameter(ParameterAccessor.PARAM_REPORT_DOCUMENT, "http://localhost/report.rptdocument"); //$NON-NLS-1$
		Exception exception = new ViewerAttributeBean(request).getException();
		assertEquals(new ViewerException(ResourceConstants.GENERAL_EXCEPTION_DOCUMENT_ACCESS_ERROR,
				new String[] { "http://localhost/report.rptdocument" }).getMessage(), exception.getMessage()); //$NON-NLS-1$
	}

	private void assertDocumentDeleted(boolean deleted, String extension, File documentFolder) throws IOException {
		// the report is always in the working folder, so that only the document can be
		// refused
		File report = File.createTempFile("report", ".rptdesign", root); //$NON-NLS-1$ //$NON-NLS-2$
		File document = File.createTempFile("report", extension, documentFolder); //$NON-NLS-1$
		try {
			request.setServletPath(IBirtConstants.SERVLET_PATH_RUN);
			request.addParameter(ParameterAccessor.PARAM_REPORT, report.getAbsolutePath());
			request.addParameter(ParameterAccessor.PARAM_REPORT_DOCUMENT, document.getAbsolutePath());
			request.addParameter(ParameterAccessor.PARAM_OVERWRITE, "true"); //$NON-NLS-1$
			new ViewerAttributeBean(request);
			assertEquals(deleted, !document.exists());
		} finally {
			report.delete();
			document.delete();
		}
	}
}
