package io.github.abdurazaaqmohammed.ui.reader.book;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;

import androidx.core.content.FileProvider;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Share-sheet and open-with-external intents plus MIME lookup. */
public final class ReaderShareHandler {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    ReaderShareHandler(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    private String mimeForBook() {
        if (session.format == null) return "*/*";
        switch (session.format) {
            case PDF: return "application/pdf";
            case EPUB: return "application/epub+zip";
            case MOBI: return "application/x-mobipocket-ebook";
            case FB2: return "application/x-fictionbook+xml";
            case DOCX: return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case XLSX: return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case PPTX: return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            case ODT: return "application/vnd.oasis.opendocument.text";
            case RTF: return "application/rtf";
            case CBZ: return "application/x-cbr";
            case CBR: return "application/vnd.comicbook-rar";
            case DJVU: return "image/vnd.djvu";
            default: return "text/plain";
        }
    }

    void shareBook() {
        if (session.bookFile == null) return;
        try {
            Uri uri = FileProvider.getUriForFile(host, host.getPackageName() + ".provider", session.bookFile);
            Intent intent = new Intent(Intent.ACTION_SEND)
                    .setType(mimeForBook())
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
            host.startActivity(Intent.createChooser(intent, host.getString(R.string.share)));
        } catch (Exception e) {
            host.feedback(host.getString(R.string.cannot_open_item));
        }
    }

    void openWithExternal() {
        if (session.bookFile == null) return;
        try {
            Uri uri = FileProvider.getUriForFile(host, host.getPackageName() + ".provider", session.bookFile);
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mimeForBook())
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
            host.startActivity(Intent.createChooser(intent, host.getString(R.string.open_with)));
        } catch (Exception e) {
            host.feedback(host.getString(R.string.cannot_open_item));
        }
    }

    static Context botoContext(View v) {
        return v.getContext();
    }
}
