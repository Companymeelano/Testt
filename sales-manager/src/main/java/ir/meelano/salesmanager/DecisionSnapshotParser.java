package ir.meelano.salesmanager;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Strictly parses the entire SQL review snapshot; not a decision UI or authorization check. */
final class DecisionSnapshotParser {
    private static final String XSI = "http://www.w3.org/2001/XMLSchema-instance";
    static final class Field {
        final String name, value;
        final boolean isNull;
        Field(String name, String value, boolean isNull) {
            this.name = name; this.value = value; this.isNull = isNull;
        }
    }
    static final class Snapshot {
        final List<Field> header;
        final List<List<Field>> items;
        Snapshot(List<Field> header, List<List<Field>> items) {
            this.header = Collections.unmodifiableList(new ArrayList<>(header));
            List<List<Field>> copy = new ArrayList<>();
            for (List<Field> item : items) copy.add(Collections.unmodifiableList(new ArrayList<>(item)));
            this.items = Collections.unmodifiableList(copy);
        }
    }
    static Snapshot parse(ManagerDecisionRepository.Review review) throws Exception {
        if (review == null) throw new IllegalArgumentException("Missing review");
        Handler header = parseXml(review.headerXml, true);
        Handler items = parseXml(review.itemsXml, false);
        if (header.rows.size() != 1 || header.rows.get(0).isEmpty()) throw new SAXException("Invalid header");
        return new Snapshot(header.rows.get(0), items.rows);
    }
    private static Handler parseXml(String xml, boolean header) throws Exception {
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        // Fail closed if a parser cannot enforce these protections.
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        Handler handler = new Handler(header);
        org.xml.sax.XMLReader reader = factory.newSAXParser().getXMLReader();
        reader.setContentHandler(handler);
        reader.setEntityResolver((publicId, systemId) -> { throw new SAXException("External entity denied"); });
        reader.parse(new InputSource(new StringReader(xml)));
        if (!handler.finished) throw new SAXException("Incomplete snapshot");
        return handler;
    }
    private static final class Handler extends DefaultHandler {
        final boolean header;
        final List<List<Field>> rows = new ArrayList<>();
        List<Field> current;
        String fieldName;
        StringBuilder value;
        boolean nil, finished;
        int depth;
        Handler(boolean header) { this.header = header; }
        @Override public void startElement(String uri, String local, String qName, Attributes attrs) throws SAXException {
            if (!uri.isEmpty()) throw new SAXException("Unexpected namespace");
            depth++;
            boolean root = depth == 1 && local.equals(header ? "header" : "items");
            boolean row = !header && depth == 2 && local.equals("item");
            boolean field = depth == (header ? 2 : 3) && current != null;
            if (root || row) {
                if (attrs.getLength() != 0) throw new SAXException("Unexpected row attributes");
                if (header || row) { current = new ArrayList<>(); rows.add(current); }
            } else if (field) {
                fieldName = local; value = new StringBuilder(); nil = false;
                for (int i = 0; i < attrs.getLength(); i++) {
                    if (!XSI.equals(attrs.getURI(i)) || !"nil".equals(attrs.getLocalName(i)) || !"true".equals(attrs.getValue(i)) || nil)
                        throw new SAXException("Unexpected field attribute");
                    nil = true;
                }
            } else throw new SAXException("Unexpected snapshot structure");
        }
        @Override public void characters(char[] ch, int start, int length) throws SAXException {
            if (value != null) value.append(ch, start, length);
            else for (int i = start; i < start + length; i++) if (!Character.isWhitespace(ch[i])) throw new SAXException("Unexpected text");
        }
        @Override public void endElement(String uri, String local, String qName) throws SAXException {
            if (value != null && depth == (header ? 2 : 3)) {
                if (nil && value.length() != 0) throw new SAXException("Null field has content");
                current.add(new Field(fieldName, nil ? null : value.toString(), nil));
                value = null; fieldName = null;
            } else if ((!header && depth == 2) || (header && depth == 1)) {
                if (current == null || current.isEmpty()) throw new SAXException("Empty row");
                current = null;
            }
            depth--;
            if (depth == 0) finished = true;
        }
    }
}
