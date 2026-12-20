# Unified Reader Plan

Status: implemented (verified 2026-12-20). One note: AZW3 support
reuses the MOBI parser path, not a separate parser.

This document describes the unified reader for MP Manager.
The reader replaces the separate PDF viewer and EPUB reader screens.
The reader uses one settings model for all supported formats.
The reader uses one position store for all supported formats.

## 1. Formats

The reader supports these formats without an external library:

1. PDF files use the platform PdfRenderer class.
2. EPUB files use the existing EpubBook parser and WebView.
3. TXT files use the bundled charset detector.
4. FB2 files use the platform XML pull parser.
5. DOCX files use the ZIP archive and the XML pull parser.
6. ODT files use the ZIP archive and the XML pull parser.
7. RTF files use a small pure Java text converter.
8. CBZ files use the ZIP archive and the platform bitmap decoder.
9. MOBI and AZW3 files use a small pure Java MOBI parser.
10. CBR files use the bundled junrar library.

The reader needs optional engine packs for these formats:

1. DJVU files need a native DjVuLibre decoder.
2. PDF text search needs a PDF text extractor.
3. PDF text-to-speech needs the same PDF text extractor.
4. The DjVuLibre pack provides the DJVU decoder.
5. The MuPDF pack provides the PDF text extractor.
6. Bundle the small Java bindings for both packs in the APK.
7. Download only the native libraries on first use.
8. Prompt the user for consent before each download.
9. Verify each pack with an embedded SHA-256 digest before use.
10. Store each pack in private app storage.
11. Delete a pack file that fails verification.

## 2. Format Classification

Classify a file by extension and by content signature.
Use the extension from MimeUtil for the display name.
Use the signature for PDF, ZIP and MOBI files.
Route ZIP based files to the correct engine by inner entries.
Route a CBZ file to the image engine.
Route an EPUB file to the EPUB engine.
Route a DOCX file to the DOCX engine.
Route an ODT file to the ODT engine.
Route an FB2 ZIP file to the FB2 engine.

## 3. Engines

Each engine implements one common interface.
The interface opens a file and reports the unit count.
The interface reports table of contents entries.
The interface loads one chapter or one page.
The interface extracts plain text for search and speech.
The interface reports a reading position fraction.

The interface has two engine kinds.
A reflowable engine returns chapter HTML files.
A fixed page engine returns page bitmaps.

Reflowable engines: EPUB, TXT, FB2, DOCX, ODT, RTF, MOBI.
Fixed page engines: PDF, CBZ, CBR, DJVU.

## 4. Shared Settings

Store all reader settings under reader_ preference keys.
Read legacy pdf_ keys once as fallback values.
Do not delete legacy keys in the migration step.
Define one theme mode setting for all formats.
Theme modes: day, night, sepia, console and system.
Define one font family setting for reflowable formats.
Font families: serif, sans-serif, monospace and system.
Define font size, line spacing and page margin settings.
Define text alignment and bold text settings.
Define brightness and contrast settings for all formats.
Define fit mode, page mode and orientation settings.
Define keep-screen-on and tap-zone paging settings.
Define text-to-speech rate and pitch settings.

## 5. Reading Features

Save the last position for every book.
Save the position on pause, on stop and on page change.
Restore the position on the next open of the book.
Show a progress bar and a page or chapter label.
Allow scrubbing with the progress slider.
Toggle the chrome with a tap at the screen centre.
Page with a tap at the edge in paged mode.
Turn pages with volume keys in paged mode.
Change brightness with a vertical swipe at the left edge.
Lock orientation to auto, portrait or landscape.
Keep the screen on during reading if the user enables it.
Enter immersive mode with the fullscreen action.

## 6. Navigation Features

Show the table of contents in a dialog list.
Add a bookmark with one action at any position.
List, open and delete bookmarks in a dialog.
Highlight text and save the selection as a quote.
Attach a personal note to each quote.
List, open and delete quotes in a dialog.
Search the full text of reflowable formats.
Search PDF text after the engine pack installation.
Show search results with chapter or page context.
Move to the next and previous search result.
Read the current chapter or page aloud with text-to-speech.
Stop speech on page change or on close.
Share the file and open the file in another app.
Show book metadata: title, format, size and unit count.

## 7. Optional Engine Pack

Follow the DatabaseRuntimeLibs pattern for the pack.
Show a consent dialog before the first download.
State the pack size and the license in the dialog.
Download over HTTPS only.
Verify the SHA-256 digest after the download.
Show progress and report a failure with MpFeedback.
Retry the download from the preferences screen.
Prompt only when the user opens a DJVU file.
Prompt only when the user searches or reads a PDF file.
Do not prompt for a PDF that only needs rendering.

## 8. Book Library

Open the library from the built-in tools list.
Scan the Downloads folder at each library open.
Scan one user-chosen folder in addition to Downloads.
Persist the chosen folder as a tree URI permission.
Extract title, author and series metadata per format.
Cache metadata by path, size and modification time.
Show books in a list with format and size.
Show reading progress from the shared position store.
Sort books by title, author, recency or size.
Filter books by shelf, format or search text.
Group books by author, series or format.
Mark books as favorites, to-read or read.
Remove a book from the library without deleting it.
Open a selected book in the unified reader.
