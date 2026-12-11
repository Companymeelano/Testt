package ir.meelano.salesmanager;

import java.lang.reflect.Constructor;
import org.junit.Test;
import static org.junit.Assert.*;

public class DecisionSnapshotParserTest {
    private ManagerDecisionRepository.Review review(String header, String items) throws Exception {
        Constructor<ManagerDecisionRepository.Review> c = ManagerDecisionRepository.Review.class
                .getDeclaredConstructor(long.class, byte[].class, String.class, String.class);
        c.setAccessible(true);
        return c.newInstance(1L, new byte[32], header, items);
    }
    @Test public void retainsEveryFieldAndNullWithoutTruncation() throws Exception {
        String header = "<header xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">"
                + "<id>1</id><customer_name>علی &amp; همکاران</customer_name><approval_reason xsi:nil=\"true\"/></header>";
        String items = "<items><item><id>10</id><product_name>کالا</product_name></item>"
                + "<item><id>11</id><product_name></product_name></item></items>";
        DecisionSnapshotParser.Snapshot s = DecisionSnapshotParser.parse(review(header, items));
        assertEquals(3, s.header.size()); assertEquals("علی & همکاران", s.header.get(1).value);
        assertTrue(s.header.get(2).isNull); assertNull(s.header.get(2).value);
        assertEquals(2, s.items.size()); assertEquals("", s.items.get(1).get(1).value);
        assertThrows(UnsupportedOperationException.class, () -> s.items.get(0).clear());
    }
    @Test public void acceptsEmptyItemListButNeverEmptyHeader() throws Exception {
        assertTrue(DecisionSnapshotParser.parse(review("<header><id>1</id></header>", "<items/>" )).items.isEmpty());
        assertThrows(Exception.class, () -> DecisionSnapshotParser.parse(review("<header/>", "<items/>")));
    }
    @Test public void failsClosedForNestedElementsAttributesAndExternalEntities() throws Exception {
        String header = "<header><id>1</id></header>";
        assertThrows(Exception.class, () -> DecisionSnapshotParser.parse(review(header, "<items><item><id><nested/></id></item></items>")));
        assertThrows(Exception.class, () -> DecisionSnapshotParser.parse(review(header, "<items><item hidden='1'><id>1</id></item></items>")));
        assertThrows(Exception.class, () -> DecisionSnapshotParser.parse(review("<!DOCTYPE header [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><header><id>&x;</id></header>", "<items/>")));
        assertThrows(Exception.class, () -> DecisionSnapshotParser.parse(review(header, "<items><item/></items>")));
    }
}
