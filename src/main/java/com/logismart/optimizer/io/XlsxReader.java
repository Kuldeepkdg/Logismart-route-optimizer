package com.logismart.optimizer.io;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Minimal .xlsx reader built only on the JDK (an .xlsx file is a zip of XML parts).
 * Supports shared strings, inline strings and numeric cells - enough for the
 * supplied dataset - so the project has no third-party runtime dependency.
 */
public class XlsxReader {

    private XlsxReader() { }

    /** Returns sheet name -> rows; each row is a list of cell strings (empty string for blanks). */
    public static Map<String, List<List<String>>> read(InputStream in) throws DataLoadException {
        Map<String, byte[]> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (!e.isDirectory()) parts.put(e.getName(), readAll(zip));
            }
        } catch (IOException ex) {
            throw new DataLoadException("File is not a readable .xlsx workbook: " + ex.getMessage(), ex);
        }
        if (!parts.containsKey("xl/workbook.xml")) {
            throw new DataLoadException("File is not a valid .xlsx workbook (xl/workbook.xml not found)");
        }
        try {
            List<String> shared = readSharedStrings(parts.get("xl/sharedStrings.xml"));
            Map<String, String> relTargets = readRelationships(parts.get("xl/_rels/workbook.xml.rels"));
            Document wb = parse(parts.get("xl/workbook.xml"));
            NodeList sheets = wb.getElementsByTagNameNS("*", "sheet");
            Map<String, List<List<String>>> result = new LinkedHashMap<>();
            for (int i = 0; i < sheets.getLength(); i++) {
                Element s = (Element) sheets.item(i);
                String name = s.getAttribute("name");
                String rid = s.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
                String target = relTargets.get(rid);
                if (target == null) continue;
                String path = target.startsWith("/") ? target.substring(1) : "xl/" + target;
                byte[] sheetXml = parts.get(path);
                if (sheetXml == null) continue;
                result.put(name, readSheet(sheetXml, shared));
            }
            return result;
        } catch (DataLoadException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DataLoadException("Workbook XML could not be parsed: " + ex.getMessage(), ex);
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    private static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setExpandEntityReferences(false);
        DocumentBuilder b = f.newDocumentBuilder();
        return b.parse(new ByteArrayInputStream(xml));
    }

    private static List<String> readSharedStrings(byte[] xml) throws Exception {
        List<String> list = new ArrayList<>();
        if (xml == null) return list;
        NodeList sis = parse(xml).getElementsByTagNameNS("*", "si");
        for (int i = 0; i < sis.getLength(); i++) list.add(collectText((Element) sis.item(i)));
        return list;
    }

    private static Map<String, String> readRelationships(byte[] xml) throws Exception {
        Map<String, String> map = new HashMap<>();
        if (xml == null) return map;
        NodeList rels = parse(xml).getElementsByTagNameNS("*", "Relationship");
        for (int i = 0; i < rels.getLength(); i++) {
            Element r = (Element) rels.item(i);
            map.put(r.getAttribute("Id"), r.getAttribute("Target"));
        }
        return map;
    }

    private static List<List<String>> readSheet(byte[] xml, List<String> shared) throws Exception {
        List<List<String>> rows = new ArrayList<>();
        NodeList rowNodes = parse(xml).getElementsByTagNameNS("*", "row");
        for (int i = 0; i < rowNodes.getLength(); i++) {
            Element row = (Element) rowNodes.item(i);
            List<String> cells = new ArrayList<>();
            NodeList cs = row.getElementsByTagNameNS("*", "c");
            for (int j = 0; j < cs.getLength(); j++) {
                Element c = (Element) cs.item(j);
                int col = columnIndex(c.getAttribute("r"), cells.size());
                while (cells.size() < col) cells.add("");
                cells.add(cellValue(c, shared));
            }
            rows.add(cells);
        }
        return rows;
    }

    private static String cellValue(Element c, List<String> shared) {
        String type = c.getAttribute("t");
        if ("inlineStr".equals(type)) {
            NodeList is = c.getElementsByTagNameNS("*", "is");
            return is.getLength() > 0 ? collectText((Element) is.item(0)) : "";
        }
        NodeList vs = c.getElementsByTagNameNS("*", "v");
        String v = vs.getLength() > 0 ? vs.item(0).getTextContent() : "";
        if ("s".equals(type) && !v.isEmpty()) {
            int idx = Integer.parseInt(v.trim());
            return idx < shared.size() ? shared.get(idx) : "";
        }
        return v == null ? "" : v.trim();
    }

    private static String collectText(Element el) {
        StringBuilder sb = new StringBuilder();
        NodeList ts = el.getElementsByTagNameNS("*", "t");
        for (int i = 0; i < ts.getLength(); i++) {
            Node t = ts.item(i);
            sb.append(t.getTextContent());
        }
        return sb.toString();
    }

    /** "C12" -> 2 (zero-based). Falls back to the next position if no reference is present. */
    static int columnIndex(String ref, int fallback) {
        if (ref == null || ref.isEmpty()) return fallback;
        int col = 0;
        for (char ch : ref.toCharArray()) {
            if (Character.isLetter(ch)) col = col * 26 + (Character.toUpperCase(ch) - 'A' + 1);
            else break;
        }
        return col - 1;
    }
}
