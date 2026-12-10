package ir.meelano.salesmanager;
import org.junit.Test;
import static org.junit.Assert.assertFalse;
public class PreviewPolicyTest {
    @Test public void previewNeverGrantsDataOrApproval() {
        assertFalse(PreviewPolicy.canReadRealData());
        assertFalse(PreviewPolicy.canApprove());
    }
}
