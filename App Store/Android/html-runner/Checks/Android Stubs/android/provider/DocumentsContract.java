package android.provider;

import android.net.Uri;

public final class DocumentsContract {
    public static final String EXTRA_LOADING = "loading";
    public static final String EXTRA_ERROR = "error";
    public static String getTreeDocumentId(Uri uri) { return "root"; }
    public static Uri buildChildDocumentsUriUsingTree(Uri uri, String id) {
        return Uri.parse("children:" + id);
    }
    public static Uri buildDocumentUriUsingTree(Uri uri, String id) {
        return Uri.parse("document:" + id);
    }
    public static final class Document {
        public static final String COLUMN_DOCUMENT_ID = "document_id";
        public static final String COLUMN_DISPLAY_NAME = "display_name";
        public static final String COLUMN_MIME_TYPE = "mime_type";
        public static final String MIME_TYPE_DIR = "vnd.android.document/directory";
    }
}
