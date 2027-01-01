package io.github.abdurazaaqmohammed.domain.network.http;

/**
 * Login page and shared page style extracted verbatim from
 * feature/httpserv/FileHttpServer.java:667-678 and :948-969.
 */
public final class HttpPages {
    /** Parsed from feature/httpserv/FileHttpServer.java:948-969. */
    public static final String PAGE_STYLE = "<style>"
            + ":root{color-scheme:light dark}"
            + "body{margin:0;background:#101418;color:#e8eef2;font:16px/1.5 system-ui,sans-serif}"
            + "main{max-width:860px;margin:0 auto;padding:24px}"
            + "h1{font-size:1.35rem;margin:0 0 8px}"
            + ".path{font-family:ui-monospace,monospace;word-break:break-all;background:#1b2229;"
            + "padding:8px 10px;border-radius:8px}"
            + ".hint{color:#93a4b0;font-size:.9rem}"
            + "table{width:100%;border-collapse:collapse;margin-top:12px}"
            + "th,td{text-align:left;padding:9px 8px;border-bottom:1px solid #26313a}"
            + "th{color:#93a4b0;font-weight:600;font-size:.85rem;text-transform:uppercase}"
            + "a{color:#7cc4ff;text-decoration:none}"
            + "a:hover{text-decoration:underline}"
            + ".dir a{font-weight:600}"
            + ".size{color:#93a4b0;text-align:right;white-space:nowrap;width:7em}"
            + ".login{max-width:360px;margin-top:18vh}"
            + "label{display:block;margin:18px 0 6px;color:#93a4b0}"
            + "input{width:100%;box-sizing:border-box;padding:11px;border-radius:8px;"
            + "border:1px solid #33414c;background:#1b2229;color:inherit;font-size:1.1rem}"
            + "button{margin-top:12px;width:100%;padding:11px;border:0;border-radius:8px;"
            + "background:#2f81f7;color:#fff;font-size:1rem;font-weight:600}"
            + "</style>";

    private HttpPages() {}

    /** Parsed from feature/httpserv/FileHttpServer.java:667-678. */
    public static String loginPage() {
        return "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>MP Manager HTTP File Server</title>" + PAGE_STYLE
                + "</head><body><main class=\"login\"><h1>MP Manager</h1>"
                + "<p>Enter the PIN shown in the app to browse the shared folder.</p>"
                + "<form method=\"get\" action=\"/\"><label for=\"pin\">PIN</label>"
                + "<input id=\"pin\" name=\"pin\" type=\"password\" inputmode=\"numeric\" "
                + "pattern=\"[0-9]*\" autocomplete=\"off\" autofocus>"
                + "<button type=\"submit\">Open</button></form>"
                + "</main></body></html>";
    }
}