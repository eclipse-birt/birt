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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.eclipse.birt.report.engine.EngineCase;
import org.eclipse.birt.report.engine.api.HTMLRenderOption;
import org.eclipse.birt.report.engine.api.IRunAndRenderTask;
import org.eclipse.birt.report.engine.api.RenderOption;
import org.eclipse.birt.report.engine.content.ICellContent;
import org.eclipse.birt.report.engine.content.IImageContent;
import org.eclipse.birt.report.engine.content.IRowContent;
import org.eclipse.birt.report.engine.content.IStyle;
import org.eclipse.birt.report.engine.content.ITableBandContent;
import org.eclipse.birt.report.engine.content.ITableContent;
import org.eclipse.birt.report.engine.content.impl.Column;
import org.eclipse.birt.report.engine.content.impl.ReportContent;
import org.eclipse.birt.report.engine.css.engine.value.FloatValue;
import org.eclipse.birt.report.engine.ir.DimensionType;
import org.eclipse.birt.report.engine.layout.pdf.util.CellBorderContext;
import org.eclipse.birt.report.engine.layout.pdf.util.PropertyUtil;
import org.eclipse.birt.report.model.api.ReportDesignHandle;
import org.openpdf.text.pdf.PdfArray;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfReader;
import org.w3c.dom.css.CSSPrimitiveValue;

public class ImagePercentSizeTest extends EngineCase {

	private static final String DESIGN = "org/eclipse/birt/report/engine/emitter/image-percent-fit.rptdesign";
	private static final String INSETS_DESIGN = "org/eclipse/birt/report/engine/emitter/image-percent-fit-insets.rptdesign";
	private static final String LIMITS_DESIGN = "org/eclipse/birt/report/engine/emitter/image-percent-fit-limits.rptdesign";
	private static final String BORDERS_DESIGN = "org/eclipse/birt/report/engine/emitter/image-percent-fit-borders.rptdesign";
	private static final double INTRINSIC_WIDTH_MM = 100 * 25.4 / 96;
	private static final double INTRINSIC_HEIGHT_MM = 10 * 25.4 / 96;
	private record Size(double width, double height) {
	}
	private static final List<Size> EXPECTED_SIZES = List.of(new Size(40, 1), new Size(40, 1), new Size(24, 1),
			new Size(INTRINSIC_WIDTH_MM, 1), new Size(0.6 * INTRINSIC_WIDTH_MM, 1), new Size(40, 2.0 / 3),
			new Size(24, 2.4), new Size(20, 10), new Size(20, 6), new Size(20, INTRINSIC_HEIGHT_MM),
			new Size(20, 0.6 * INTRINSIC_HEIGHT_MM), new Size(40.0 / 3, 10), new Size(18, 1.8),
			new Size(20, INTRINSIC_HEIGHT_MM), new Size(20, 7), new Size(40, 4), new Size(24, 1),
			new Size(20, 25.4));

	private byte[] renderAs(String format, boolean performanceMode) throws Exception {
		return renderAs(format, performanceMode, 96);
	}

	private byte[] renderAs(String format, boolean performanceMode, int imageDpi) throws Exception {
		return renderAs(DESIGN, format, performanceMode, imageDpi);
	}

	private byte[] renderAs(String design, String format, boolean performanceMode, int imageDpi) throws Exception {
		IRunAndRenderTask task = createRunAndRenderTask(design);
		try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			((ReportDesignHandle) task.getReportRunnable().getDesignHandle()).setImageDPI(imageDpi);
			RenderOption options = new RenderOption();
			if ("html".equals(format)) {
				HTMLRenderOption html = new HTMLRenderOption();
				html.setEnableAgentStyleEngine(performanceMode);
				options = html;
			}
			options.setOutputStream(out);
			options.setOutputFormat(format);
			task.setRenderOption(options);
			task.run();
			assertTrue(task.getErrors().toString(), task.getErrors().isEmpty());
			return out.toByteArray();
		} finally {
			task.close();
		}
	}

	public void testPdfDimensions() throws Exception {
		assertSizes(getPdfSizes(renderAs("pdf", false)));
	}

	private List<Size> getPdfSizes(byte[] pdf) throws Exception {
		PdfReader reader = new PdfReader(pdf);
		try {
			assertEquals(1, reader.getNumberOfPages());
			PdfDictionary forms = reader.getPageN(1).getAsDict(PdfName.RESOURCES).getAsDict(PdfName.XOBJECT);
			String content = new String(reader.getPageContent(1), StandardCharsets.ISO_8859_1);
			// Each image is placed by scaling its reusable form XObject.
			Matcher matcher = Pattern.compile("q ([0-9.]+) 0 0 ([0-9.]+) 0 0 cm /(\\S+) Do Q").matcher(content);
			List<Size> sizes = new ArrayList<>();
			while (matcher.find()) {
				PdfArray box = forms.getAsStream(new PdfName(matcher.group(3))).getAsArray(PdfName.BBOX);
				double formWidth = box.getAsNumber(2).doubleValue() - box.getAsNumber(0).doubleValue();
				double formHeight = box.getAsNumber(3).doubleValue() - box.getAsNumber(1).doubleValue();
				sizes.add(new Size(Double.parseDouble(matcher.group(1)) * formWidth * 25.4 / 72,
						Double.parseDouble(matcher.group(2)) * formHeight * 25.4 / 72));
			}
			return sizes;
		} finally {
			reader.close();
		}
	}

	public void testHtmlPerformanceDimensions() throws Exception {
		assertHtmlDimensions(true);
	}

	public void testHtmlVisionDimensions() throws Exception {
		assertHtmlDimensions(false);
	}

	private void assertHtmlDimensions(boolean performanceMode) throws Exception {
		String content = new String(renderAs("html", performanceMode), StandardCharsets.UTF_8);
		List<String> styles = getImageStyles(content);
		assertEquals(EXPECTED_SIZES.size(), styles.size());
		String[] widths = { "40mm", "100%", "60%", "100px", "60px", "100%", "60%", "20mm", "20mm",
				"20mm", "20mm", "13.333mm", "51.018pt", "20mm", "20mm", "113.385pt", "60%", "20mm" };
		String[] heights = { "1mm", "1mm", "1mm", "1mm", "1mm", "0.667mm", null, "28.346pt", "17.008pt",
				"10px", "6px", "28.346pt", "5.102pt", "10px", "19.844pt", "11.339pt", "1mm", "72pt" };
		for (int i = 0; i < styles.size(); i++) {
			assertEquals("Image width " + (i + 1), widths[i], getStyleValue(styles.get(i), "width"));
			assertEquals("Image height " + (i + 1), heights[i], getStyleValue(styles.get(i), "height"));
		}
		Matcher wrapper = Pattern.compile("<div([^>]*)>\\s*<a\\s+href=\"https://eclipse.dev/birt/\"").matcher(content);
		assertTrue("Hyperlinked image wrapper missing", wrapper.find());
		assertFalse("Percentage width applied to wrapper", wrapper.group(1).contains("width:"));
	}

	public void testHtmlPixelHeightAtNonDefaultReportDpi() throws Exception {
		for (boolean performanceMode : new boolean[] { true, false }) {
			String content = new String(renderAs("html", performanceMode, 192), StandardCharsets.UTF_8);
			List<String> styles = getImageStyles(content);
			assertEquals(EXPECTED_SIZES.size(), styles.size());
			assertEquals("72pt", getStyleValue(styles.get(styles.size() - 1), "height"));
		}
	}

	private List<String> getImageStyles(String content) {
		Matcher matcher = Pattern.compile("<img\\b[^>]*\\bstyle=\"([^\"]*)\"").matcher(content);
		List<String> styles = new ArrayList<>();
		while (matcher.find()) {
			styles.add(matcher.group(1));
		}
		return styles;
	}

	private String getStyleValue(String style, String property) {
		Matcher matcher = Pattern.compile("(?:^|;)\\s*" + property + ":\\s*([^;]+);").matcher(style);
		return matcher.find() ? matcher.group(1) : null;
	}

	public void testDocxDimensions() throws Exception {
		assertSizes(getDocxSizes(renderAs("docx", false)));
	}

	private List<Size> getDocxSizes(byte[] docx) throws Exception {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(docx))) {
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null) {
				if ("word/document.xml".equals(entry.getName())) {
					String xml = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
					Matcher matcher = Pattern.compile("<v:shape\\b[^>]*\\bstyle=\"width:([0-9.]+)pt;height:([0-9.]+)pt\"")
							.matcher(xml);
					List<Size> sizes = new ArrayList<>();
					while (matcher.find()) {
						sizes.add(new Size(Double.parseDouble(matcher.group(1)) * 25.4 / 72,
								Double.parseDouble(matcher.group(2)) * 25.4 / 72));
					}
					return sizes;
				}
			}
		}
		fail("DOCX document.xml missing");
		return List.of();
	}

	public void testPdfResolvedCellInsets() throws Exception {
		// PDF uses 1.5pt default padding on each side when unspecified.
		List<Size> expected = List.of(new Size(40, 4), new Size(20, 9), new Size(20, (10 - 3 * 25.4 / 72) * 0.6),
				new Size(38, 3.8), new Size(20, 6));
		assertSizes(expected, getPdfSizes(renderAs(INSETS_DESIGN, "pdf", false, 96)), 0.1);
	}

	public void testDocxResolvedCellInsets() throws Exception {
		List<Size> expected = List.of(new Size(40, 4), new Size(20, 9), new Size(20, 6), new Size(38, 3.8),
				new Size(20, 6));
		assertSizes(expected, getDocxSizes(renderAs(INSETS_DESIGN, "docx", false, 96)), 0.2);
	}

	public void testHtmlResolvedCellInsets() throws Exception {
		// HTML cannot determine automatic column widths before the browser lays out the table.
		List<Size> expected = List.of(new Size(40, 4), new Size(20, 9), new Size(20, 6), new Size(38, 3.8),
				new Size(20, INTRINSIC_HEIGHT_MM));
		for (boolean performanceMode : new boolean[] { true, false }) {
			String content = new String(renderAs(INSETS_DESIGN, "html", performanceMode, 96), StandardCharsets.UTF_8);
			List<Size> sizes = new ArrayList<>();
			for (String style : getImageStyles(content)) {
				sizes.add(new Size(getStyleSizeInMm(style, "width"), getStyleSizeInMm(style, "height")));
			}
			assertSizes(expected, sizes, 0.1);
		}
	}

	public void testPercentageRowHeightThroughBand() {
		ReportContent report = new ReportContent();
		ITableContent table = report.createTableContent();
		table.setHeight(new DimensionType(20, DimensionType.UNITS_MM));
		ITableBandContent band = report.createTableBandContent();
		band.setParent(table);
		IRowContent row = report.createRowContent();
		row.setParent(band);
		row.setHeight(new DimensionType(50, DimensionType.UNITS_PERCENTAGE));
		ICellContent cell = report.createCellContent();
		cell.setParent(row);
		cell.setRowSpan(1);
		IImageContent image = report.createImageContent();
		image.setParent(cell);
		assertEquals(10, PropertyUtil.getImageContainerHeight(image, 96, (c, height) -> height) * 25.4 / 72000,
				0.01);
	}

	public void testPdfFitHeightAccountsForImageInsets() throws Exception {
		List<Size> sizes = getPdfSizes(renderAs(LIMITS_DESIGN, "pdf", false, 96));
		assertEquals(7, sizes.size());
		assertEquals(10, sizes.get(0).height(), 0.1);
		// 10mm row, with two 1mm margins, two 1mm paddings and two 0.5mm borders.
		assertEquals(5, sizes.get(1).height(), 0.1);
	}

	public void testDocxSubpixelPercentageWidths() throws Exception {
		List<Size> sizes = getDocxSizes(renderAs(LIMITS_DESIGN, "docx", false, 96));
		assertEquals(7, sizes.size());
		assertEquals(10, sizes.get(0).height(), 0.1);
		assertEquals(0.6, sizes.get(2).width() * 72 / 25.4, 0.001);
		assertEquals(0.3, sizes.get(3).width() * 72 / 25.4, 0.001);
	}

	public void testHtmlFitHeightAccountsForImageInsets() throws Exception {
		for (boolean performanceMode : new boolean[] { true, false }) {
			String content = new String(renderAs(LIMITS_DESIGN, "html", performanceMode, 96), StandardCharsets.UTF_8);
			List<String> styles = getImageStyles(content);
			assertEquals(7, styles.size());
			assertEquals(5, getStyleSizeInMm(styles.get(1), "height"), 0.1);
		}
	}

	public void testHtmlFitWidthAccountsForRowEdgeBorders() throws Exception {
		for (boolean performanceMode : new boolean[] { true, false }) {
			String content = new String(renderAs(LIMITS_DESIGN, "html", performanceMode, 96), StandardCharsets.UTF_8);
			List<String> styles = getImageStyles(content);
			assertEquals(7, styles.size());
			List<Size> sizes = new ArrayList<>();
			for (String style : styles.subList(4, 7)) {
				sizes.add(new Size(getStyleSizeInMm(style, "width"), getStyleSizeInMm(style, "height")));
			}
			assertSizes(List.of(new Size(39, 3.9), new Size(40, 4), new Size(39, 3.9)), sizes, 0.1);
		}
	}

	public void testHtmlFitWidthAccountsForImageInsets() throws Exception {
		for (boolean performanceMode : new boolean[] { true, false }) {
			String content = new String(renderAs(BORDERS_DESIGN, "html", performanceMode, 96), StandardCharsets.UTF_8);
			List<String> styles = getImageStyles(content);
			assertEquals(9, styles.size());
			assertEquals(38, getStyleSizeInMm(styles.get(0), "width"), 0.1);
			assertEquals(9.5, getStyleSizeInMm(styles.get(0), "height"), 0.1);
			String relativeWidth = getStyleValue(styles.get(1), "width");
			assertTrue(relativeWidth.endsWith("%"));
			assertEquals(95, Double.parseDouble(relativeWidth.substring(0, relativeWidth.length() - 1)), 0.01);
			assertEquals(9.5, getStyleSizeInMm(styles.get(1), "height"), 0.1);
		}
	}

	public void testHtmlFitAccountsForTableAndSharedBorders() throws Exception {
		List<Size> expected = List.of(new Size(20, 9), new Size(37, 3.7), new Size(36, 3.6), new Size(37, 3.7),
				new Size(20, 7), new Size(20, 7), new Size(20, 9));
		for (boolean performanceMode : new boolean[] { true, false }) {
			String content = new String(renderAs(BORDERS_DESIGN, "html", performanceMode, 96), StandardCharsets.UTF_8);
			List<String> styles = getImageStyles(content);
			assertEquals(9, styles.size());
			List<Size> sizes = new ArrayList<>();
			for (String style : styles.subList(2, 9)) {
				sizes.add(new Size(getStyleSizeInMm(style, "width"), getStyleSizeInMm(style, "height")));
			}
			assertSizes(expected, sizes, 0.1);
		}
	}

	public void testPdfAndDocxFitAccountsForTableAndSharedBorders() throws Exception {
		List<Size> pdf = getPdfSizes(renderAs(BORDERS_DESIGN, "pdf", false, 96));
		List<Size> docx = getDocxSizes(renderAs(BORDERS_DESIGN, "docx", false, 96));
		for (List<Size> sizes : List.of(pdf, docx)) {
			assertEquals(9, sizes.size());
			assertEquals(9, sizes.get(2).height(), 0.1);
			assertEquals(7, sizes.get(6).height(), 0.1);
			assertEquals(7, sizes.get(7).height(), 0.1);
			assertEquals(9, sizes.get(8).height(), 0.1);
		}
	}

	public void testColumnAndRenderedNeighborBorders() {
		ReportContent report = new ReportContent();
		ITableContent table = report.createTableContent();
		for (int i = 0; i < 2; i++) {
			Column column = new Column(report);
			column.setWidth(new DimensionType(40, DimensionType.UNITS_MM));
			setBorder(column.getStyle(), IStyle.STYLE_BORDER_TOP_STYLE, IStyle.STYLE_BORDER_TOP_WIDTH, 2);
			table.addColumn(column);
		}
		setBorder(table.getStyle(), IStyle.STYLE_BORDER_TOP_STYLE, IStyle.STYLE_BORDER_TOP_WIDTH, 1);
		CellBorderContext borders = new CellBorderContext();
		borders.startTable();
		IRowContent first = report.createRowContent();
		first.setParent(table);
		first.setRowID(0);
		first.setHeight(new DimensionType(10, DimensionType.UNITS_MM));
		borders.startRow(first);
		ICellContent previous = createCell(first, 0);
		setBorder(previous.getStyle(), IStyle.STYLE_BORDER_BOTTOM_STYLE, IStyle.STYLE_BORDER_BOTTOM_WIDTH, 3);
		borders.startCell(previous);
		IImageContent image = report.createImageContent();
		image.setParent(previous);
		assertEquals(5, PropertyUtil.getImageContainerHeight(image, 96, borders) * 25.4 / 72000, 0.01);

		IRowContent second = report.createRowContent();
		second.setParent(table);
		second.setRowID(1);
		second.setHeight(new DimensionType(10, DimensionType.UNITS_MM));
		borders.startRow(second);
		ICellContent left = createCell(second, 0);
		setBorder(left.getStyle(), IStyle.STYLE_BORDER_RIGHT_STYLE, IStyle.STYLE_BORDER_RIGHT_WIDTH, 2);
		borders.startCell(left);
		image.setParent(left);
		assertEquals(7, PropertyUtil.getImageContainerHeight(image, 96, borders) * 25.4 / 72000, 0.01);
		ICellContent right = createCell(second, 1);
		borders.startCell(right);
		image.setParent(right);
		assertEquals(38, PropertyUtil.getImageContainerWidth(image, 96, borders) * 25.4 / 72000, 0.01);
		borders.endTable();
	}

	private ICellContent createCell(IRowContent row, int column) {
		ICellContent cell = row.getReportContent().createCellContent();
		cell.setParent(row);
		cell.setColumn(column);
		cell.setColSpan(1);
		cell.setRowSpan(1);
		return cell;
	}

	private void setBorder(IStyle style, int styleProperty, int widthProperty, int width) {
		style.setProperty(styleProperty, IStyle.SOLID_VALUE);
		style.setProperty(widthProperty, new FloatValue(CSSPrimitiveValue.CSS_MM, width));
	}

	private double getStyleSizeInMm(String style, String property) {
		String value = getStyleValue(style, property);
		assertNotNull(property + " missing from " + style, value);
		Matcher matcher = Pattern.compile("([0-9.]+)(mm|pt|px)").matcher(value);
		assertTrue("Expected an absolute size: " + value, matcher.matches());
		double measure = Double.parseDouble(matcher.group(1));
		return switch (matcher.group(2)) {
		case "pt" -> measure * 25.4 / 72;
		case "px" -> measure * 25.4 / 96;
		default -> measure;
		};
	}

	private void assertSizes(List<Size> sizes) {
		assertSizes(EXPECTED_SIZES, sizes, 0.1);
	}

	private void assertSizes(List<Size> expected, List<Size> sizes, double tolerance) {
		assertEquals(expected.size(), sizes.size());
		for (int i = 0; i < expected.size(); i++) {
			assertEquals("Image width " + (i + 1), expected.get(i).width(), sizes.get(i).width(), tolerance);
			assertEquals("Image height " + (i + 1), expected.get(i).height(), sizes.get(i).height(), tolerance);
		}
	}
}
