package ir.meelano.android;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class MeelanoUpdateManifestTest {
    private static final String APK_URL =
            "https://raw.githubusercontent.com/Companymeelano/Testt/arena/3a131779-testt/dist/MEELANO-v7.0.11-release.apk";

    private JSONObject manifest() throws Exception {
        JSONObject json = new JSONObject();
        json.put("versionCode", 211);
        json.put("versionName", "7.0.11");
        json.put("packageName", MeelanoUpdateManifest.PACKAGE_NAME);
        json.put("url", APK_URL);
        json.put("sha256", "a".repeat(64));
        json.put("signerSha256", MeelanoUpdateManifest.RELEASE_SIGNER_SHA256);
        json.put("size", 2_700_000);
        return json;
    }

    @Test public void acceptsNewerWellFormedRelease() throws Exception {
        MeelanoUpdateManifest parsed = MeelanoUpdateManifest.parse(manifest().toString(), 210);
        assertEquals(211, parsed.versionCode);
        assertEquals("7.0.11", parsed.versionName);
        assertEquals(2_700_000, parsed.size);
        assertEquals(APK_URL, parsed.url);
    }

    @Test public void rejectsSameOrOlderVersion() throws Exception {
        assertRejected(manifest().toString(), 211);
        assertRejected(manifest().toString(), 212);
    }

    @Test public void rejectsUnexpectedPackageHostAndSigner() throws Exception {
        JSONObject json = manifest();
        json.put("packageName", "ir.attacker.app");
        assertRejected(json.toString(), 200);

        json = manifest();
        json.put("url", "https://example.com/app.apk");
        assertRejected(json.toString(), 200);

        json = manifest();
        json.put("signerSha256", "b".repeat(64));
        assertRejected(json.toString(), 200);
    }

    @Test public void rejectsWrongBranchArtifactVersionAndURLDecorations() throws Exception {
        JSONObject json = manifest();
        json.put("url", APK_URL.replace("arena/3a131779-testt", "arena/another-branch"));
        assertRejected(json.toString(), 200);

        json = manifest();
        json.put("url", APK_URL.replace("7.0.11", "7.0.6"));
        assertRejected(json.toString(), 200);

        json = manifest();
        json.put("url", APK_URL + "?download=1");
        assertRejected(json.toString(), 200);
    }

    @Test public void rejectsMissingOrMalformedIntegrityMetadata() throws Exception {
        JSONObject json = manifest();
        json.put("sha256", "not-a-digest");
        assertRejected(json.toString(), 200);

        json = manifest();
        json.put("size", MeelanoUpdateManifest.MAX_APK_BYTES + 1);
        assertRejected(json.toString(), 200);

        json = manifest();
        json.remove("signerSha256");
        assertRejected(json.toString(), 200);
    }

    private static void assertRejected(String json, long installedCode) throws Exception {
        try {
            MeelanoUpdateManifest.parse(json, installedCode);
            fail("Invalid update manifest was accepted");
        } catch (Exception expected) {
            // Expected rejection by validation policy.
        }
    }
}
