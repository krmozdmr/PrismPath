package com.prismpath.html;

import com.google.gwt.core.client.JavaScriptObject;
import com.prismpath.net.NetClient;

/**
 * WebSocket des Browsers. Der Browser hat nur einen Thread, daher landen die
 * Callbacks ohnehin auf dem Render-Thread.
 */
final class GwtNetClient implements NetClient {

    private JavaScriptObject socket;
    private Listener listener;
    private boolean closed;

    @Override
    public void connect(String url, Listener listener) {
        this.listener = listener;
        socket = open(url);
        if (socket == null) {
            finish("Server nicht erreichbar");
        }
    }

    @Override
    public void send(String text) {
        if (!closed && socket != null) {
            sendNative(socket, text);
        }
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            if (socket != null) {
                closeNative(socket);
            }
        }
    }

    // Aufrufe aus JavaScript

    private void opened() {
        if (!closed) {
            listener.onOpen();
        }
    }

    private void received(String text) {
        if (!closed) {
            listener.onMessage(text);
        }
    }

    private void finish(String reason) {
        if (!closed) {
            closed = true;
            listener.onClose(reason);
        }
    }

    private native JavaScriptObject open(String url) /*-{
        var self = this;
        var ws;
        try {
            ws = new $wnd.WebSocket(url);
        } catch (e) {
            return null;
        }
        var opened = false;
        ws.onopen = $entry(function () {
            opened = true;
            self.@com.prismpath.html.GwtNetClient::opened()();
        });
        ws.onmessage = $entry(function (event) {
            if (typeof event.data === "string") {
                self.@com.prismpath.html.GwtNetClient::received(Ljava/lang/String;)(event.data);
            }
        });
        ws.onclose = $entry(function (event) {
            var reason = !opened ? "Server nicht erreichbar"
                : event.code === 1008 ? "Vom Server getrennt" : "Verbindung beendet";
            self.@com.prismpath.html.GwtNetClient::finish(Ljava/lang/String;)(reason);
        });
        return ws;
    }-*/;

    private static native void sendNative(JavaScriptObject ws, String text) /*-{
        if (ws.readyState === 1) {
            ws.send(text);
        }
    }-*/;

    private static native void closeNative(JavaScriptObject ws) /*-{
        try {
            ws.close(1000, "bye");
        } catch (e) {
        }
    }-*/;

    /**
     * Adresse des Servers, von dem die Seite kommt: {@code wss://host/ws}
     * bei https, sonst {@code ws://host/ws}.
     */
    static native String sameOriginUrl() /*-{
        var loc = $wnd.location;
        return (loc.protocol === "https:" ? "wss://" : "ws://") + loc.host + "/ws";
    }-*/;
}
