package com.deepanjanxyz.notepad.core.ipc;

import com.deepanjanxyz.notepad.core.ipc.ICoreCallback;

interface ICoreBridge {
    const int PROTOCOL_VERSION = 3;
    const int ERROR_INVALID_REQUEST = 1;
    const int ERROR_NETWORK = 2;
    const int ERROR_INSTALL = 3;
    const int ERROR_UNSUPPORTED = 4;

    int getProtocolVersion();

    String connect(int protocolVersion, ICoreCallback callback);

    void disconnect(String sessionId);

    void performNetworkRequest(
        String sessionId,
        String requestId,
        String method,
        String url,
        String headersJson,
        in byte[] body
    );

    void installRelease(
        String sessionId,
        String requestId,
        String apkUrl,
        String versionLabel
    );

    String getCapabilities();

    void invoke(
        String sessionId,
        String capability,
        String requestId,
        String payloadJson
    );
}
