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

package org.eclipse.birt.report.engine.emitter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.birt.core.util.CommonUtil;
import org.eclipse.birt.report.engine.EngineCase;
import org.eclipse.birt.report.engine.api.IRunAndRenderTask;
import org.eclipse.birt.report.engine.api.RenderOption;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;


public class OdtImageTest extends EngineCase {

	private static final String DESIGN = "org/eclipse/birt/report/engine/emitter/odtImage.rptdesign"; //$NON-NLS-1$
	private static final String DRAW_NS = "urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"; //$NON-NLS-1$
	private static final String TEXT_NS = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"; //$NON-NLS-1$
	private static final String SVG_NS = "urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"; //$NON-NLS-1$

	public void testImageAnchorTypeFollowsDisplay() throws Exception {
		Map<String, String> anchors = getAnchorTypesByAltText(renderContentXml());
		assertEquals(anchors.toString(), 2, anchors.size());
		assertEquals("paragraph", anchors.get("block image")); //$NON-NLS-1$ //$NON-NLS-2$
		assertEquals("as-char", anchors.get("inline image")); //$NON-NLS-1$ //$NON-NLS-2$
	}

	private byte[] renderContentXml() throws Exception {
		IRunAndRenderTask task = createRunAndRenderTask(DESIGN);
		byte[] odt;
		try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			RenderOption options = new RenderOption();
			options.setOutputStream(out);
			options.setOutputFormat("odt"); //$NON-NLS-1$
			task.setRenderOption(options);
			task.run();
			assertTrue(task.getErrors().toString(), task.getErrors().isEmpty());
			odt = out.toByteArray();
		} finally {
			task.close();
		}

		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(odt))) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if ("content.xml".equals(entry.getName())) { //$NON-NLS-1$
					return zip.readAllBytes();
				}
			}
		}
		fail("content.xml not found in the ODT output"); //$NON-NLS-1$
		return null;
	}

	private static Map<String, String> getAnchorTypesByAltText(byte[] contentXml) throws Exception {
		DocumentBuilderFactory factory = CommonUtil.newDocumentBuilderFactory();
		factory.setNamespaceAware(true);
		Document document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(contentXml));

		Map<String, String> anchors = new HashMap<>();
		NodeList frames = document.getElementsByTagNameNS(DRAW_NS, "frame"); //$NON-NLS-1$
		for (int i = 0; i < frames.getLength(); i++) {
			Element frame = (Element) frames.item(i);
			NodeList titles = frame.getElementsByTagNameNS(SVG_NS, "title"); //$NON-NLS-1$
			String altText = titles.getLength() > 0 ? titles.item(0).getTextContent() : null;
			anchors.put(altText, frame.getAttributeNS(TEXT_NS, "anchor-type")); //$NON-NLS-1$
		}
		return anchors;
	}

}